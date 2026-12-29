package dev.nstut.questweft;

import dev.ftb.mods.ftbquests.quest.*;
import dev.ftb.mods.ftbquests.quest.task.Task;
import dev.ftb.mods.ftbquests.quest.task.TaskTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraftforge.gametest.*;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.wrapper.InvWrapper;

import java.net.InetAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.UUID;

/** Test-only FTB quest book for a loopback client in a disposable flat GameTest world. */
@GameTestHolder("questweft")
@PrefixGameTestTemplate(false)
public final class DiagnosticsGameTest {
    private static final class ProxyBarrel extends BarrelBlockEntity {
        final BarrelBlockEntity backing;
        final LazyOptional<IItemHandler> view;
        int reads, resolutions;

        ProxyBarrel(BlockPos pos, BarrelBlockEntity backing) {
            super(pos, Blocks.BARREL.defaultBlockState());
            this.backing = backing;
            view = LazyOptional.of(() -> new InvWrapper(backing) {
                @Override public int getSlots() { reads++; return super.getSlots(); }
                @Override public ItemStack getStackInSlot(int slot) { reads++; return super.getStackInSlot(slot); }
            });
        }

        @Override public <T> LazyOptional<T> getCapability(Capability<T> cap, net.minecraft.core.Direction side) {
            return cap == ForgeCapabilities.ITEM_HANDLER ? view.cast() : super.getCapability(cap, side);
        }

        void checkpoint(String stage, boolean allowed) {
            System.out.println("DIAG_PROXY " + stage + " resolutions=" + resolutions + " inventoryCalls=" + reads);
            if (resolutions == 0 || allowed != (reads > 0)) throw new AssertionError("Unexpected inventory access");
            resolutions = reads = 0;
        }
    }

    static final long STOCK = 0x201601, GRID = STOCK + 1, MATRIX = STOCK + 2;
    static final String[] EXPECT = {
            "Complete the earlier", "Missing target", "Current 0 items", "Current 5 items",
            "Access blocked", "Current 5 items", "Target unloaded", "Current 36 items",
            "Current 2 items", "Current 36 items", "Network unavailable", "Current 1",
            "Structure unavailable", "Current 1"
    };

    private static Task task(Chapter chapter, long id, String kind, String title, int goal) throws java.io.IOException {
        var quest = new Quest(id + 100, chapter);
        quest.setRawTitle(title);
        quest.setX(id - STOCK);
        quest.onCreated();
        var task = TaskTypes.TYPES.get(ResourceLocation.parse(kind)).createTask(id, quest);
        var tag = new CompoundTag();
        tag.putLong("threshold", goal);
        tag.putLong("count", goal);
        tag.putInt("duration", 1200);
        tag.putInt("grace", 100);
        if (id == STOCK) {
            String draft = System.getenv("QUESTWEFT_DRAFT");
            if (draft == null) tag.putString("filter", "minecraft:bread");
            else {
                tag = net.minecraft.nbt.NbtIo.readCompressed(Path.of(draft, "stock.nbt").toFile());
                if (tag.getLong("threshold") != goal || tag.getInt("duration") != 1200 || tag.getInt("grace") != 100
                        || !"minecraft:bread".equals(tag.getString("filter"))
                        || !"MINIMUM".equals(tag.getString("comparison")))
                    throw new AssertionError("Unexpected editor draft: " + tag);
                System.out.println("DIAG_DRAFT " + tag);
            }
        }
        task.readData(tag);
        task.onCreated();
        return task;
    }

    private static void block(ServerLevel level, BlockPos at, String id) {
        var block = BuiltInRegistries.BLOCK.getOptional(ResourceLocation.parse(id)).orElseThrow();
        level.setBlockAndUpdate(at, block.defaultBlockState());
    }

    private static void matrix(ServerLevel level, BlockPos base) {
        for (int x = 0; x <= 3; x++) for (int y = 0; y <= 2; y++) for (int z = 0; z <= 2; z++) {
            if (x == 1 && y == 2 && z == 1) continue;
            String type = y != 1 || z != 1 ? "induction_casing" : x == 1 ? "basic_induction_cell"
                    : x == 2 ? "basic_induction_provider" : "induction_port";
            block(level, base.offset(x, y, z), "mekanism:" + type);
        }
    }

    static Path marker(int step) {
        return Path.of(System.getProperty("questweft.loopbackDir"), "shown-" + step);
    }

    @GameTest(template = "empty", timeoutTicks = 18000)
    public static void diagnostics(GameTestHelper test) throws Exception {
        var level = test.getLevel();
        var server = level.getServer();
        if (!(server instanceof GameTestServer)) throw new IllegalStateException("Disposable GameTest only");
        var file = ServerQuestFile.INSTANCE;
        var chapter = new Chapter(STOCK + 500, file, file.getDefaultChapterGroup());
        chapter.setRawTitle("Factory");
        chapter.onCreated();
        var prerequisite = task(chapter, STOCK - 1, "questweft:item_production", "First batch", 1);
        var stock = task(chapter, STOCK, "questweft:items", "Bakery stock", 33);
        stock.getQuest().addDependency(prerequisite.getQuest());
        if (Boolean.getBoolean("questweft.diagnosticPack")) {
            task(chapter, GRID, "questweft_refined_storage:online", "Storage network", 1);
            task(chapter, MATRIX, "questweft_mekanism:matrix_formed", "Induction matrix", 1);
        }
        file.refreshIDMap();
        var bindings = Bindings.of(server);
        var players = server.getPlayerList();
        players.setViewDistance(3);
        players.setSimulationDistance(3);
        server.getConnection().startTcpServerListener(InetAddress.getByName("127.0.0.1"), 25674);
        System.out.println("DIAG_READY");
        test.onEachTick(new Runnable() {
            int phase = -1;
            TeamData team, rival;
            long beforeMiss;
            BlockPos pos, remote;
            BarrelBlockEntity barrel, backing;

            private void setBread(int count) {
                (backing == null ? barrel : backing).setItem(0, new ItemStack(Items.BREAD, count));
            }

            @Override public void run() {
                java.util.concurrent.locks.LockSupport.parkNanos(45_000_000L);
                var player = players.getPlayerByName("WeftA");
                if (player == null) return;
                if (phase == 8 || phase == 9) {
                    test.assertTrue(team.getProgress(stock) >= beforeMiss, "Progress reset during grace or repair");
                }
                if (phase >= 0 && !Files.exists(marker(phase))) return;
                if (phase == 9 && team.getProgress(stock) == beforeMiss) return; // FTB publishes every 20 ticks.
                if (phase == 9) System.out.println("DIAG_RESUMED before=" + beforeMiss + " after=" + team.getProgress(stock));
                if (++phase == EXPECT.length || (phase == 10 && !Boolean.getBoolean("questweft.diagnosticPack"))) {
                    test.assertTrue(rival.getProgress(stock) == 0, "Rival progress");
                    bindings.bind(team.getTeamId(), null);
                    System.out.println("DIAG_PASS");
                    test.succeed();
                    return;
                }
                switch (phase) {
                    case 0 -> {
                        test.assertTrue(!player.hasPermissions(2) && player.getUUID().equals(offline("WeftA")), "Expected offline non-op");
                        team = file.getOrCreateTeamData(player);
                        rival = file.getOrCreateTeamData(offline("WeftB"));
                        test.assertTrue(!team.getTeamId().equals(rival.getTeamId()), "Expected two teams");
                        pos = player.blockPosition().above(8);
                        level.setBlockAndUpdate(pos, Blocks.BARREL.defaultBlockState());
                        barrel = (BarrelBlockEntity) level.getBlockEntity(pos);
                        if (Boolean.getBoolean("questweft.diagnosticProxy")) {
                            level.setBlockAndUpdate(pos.west(), Blocks.BARREL.defaultBlockState());
                            backing = (BarrelBlockEntity) level.getBlockEntity(pos.west());
                            bindings.placements.transfer(backing, team.getTeamId());
                            level.removeBlockEntity(pos);
                            barrel = new ProxyBarrel(pos, backing);
                            level.setBlockEntity(barrel);
                            dev.nstut.questweft.api.StockIdentity.register(ProxyBarrel.class, (endpoint, view) -> {
                                endpoint.resolutions++;
                                return endpoint.backing;
                            });
                        }
                        System.out.println("DIAG_LOGIN uuid=" + player.getUUID() + " team=" + team.getTeamId() + " rival=" + rival.getTeamId());
                    }
                    case 1 -> team.setProgress(prerequisite, prerequisite.getMaxProgress());
                    case 2 -> test.assertTrue(bindings.bind(team.getTeamId(), barrel), "Bind");
                    case 3 -> setBread(5);
                    case 4 -> {
                        if (backing != null) {
                            ((ProxyBarrel) barrel).checkpoint("allowed", true);
                            bindings.placements.transfer(backing, rival.getTeamId());
                            setBread(47);
                            test.assertTrue(bindings.targetStatus(team.getTeamId(), ((MeasurementTask) stock).selection)
                                    == Observation.Status.VALUE, "Proxy itself must stay authorized");
                            System.out.println("DIAG_PROXY authorized endpoint, rival backing above threshold");
                        } else bindings.placements.transfer(barrel, rival.getTeamId());
                    }
                    case 5 -> {
                        test.assertTrue(team.getProgress(stock) == 0, "Foreign stock advanced the task");
                        if (backing != null) {
                            ((ProxyBarrel) barrel).checkpoint("denied", false);
                            bindings.placements.transfer(backing, team.getTeamId());
                            setBread(5);
                            System.out.println("DIAG_PROXY no credit, restored backing ownership");
                        } else bindings.placements.transfer(barrel, team.getTeamId());
                    }
                    case 6 -> {
                        if (backing != null) ((ProxyBarrel) barrel).checkpoint("repaired", true);
                        remote = pos.east(8192);
                        level.getChunkAt(remote);
                        level.setBlockAndUpdate(remote, Blocks.BARREL.defaultBlockState());
                        test.assertTrue(bindings.bind(team.getTeamId(), level.getBlockEntity(remote)), "Remote");
                    }
                    case 7 -> {
                        test.assertTrue(level.getChunkSource().getChunkNow(remote.getX() >> 4, remote.getZ() >> 4) == null, "Reloaded chunk");
                        test.assertTrue(bindings.bind(team.getTeamId(), barrel), "Repair");
                        setBread(36);
                    }
                    case 8 -> {
                        beforeMiss = team.getProgress(stock);
                        test.assertTrue(beforeMiss > 0, "No earned stock streak before miss");
                        setBread(2);
                    }
                    case 9 -> setBread(36);
                    case 10 -> {
                        block(level, pos.east(2), "refinedstorage:crafter");
                        test.assertTrue(bindings.bind(team.getTeamId(), level.getBlockEntity(pos.east(2))), "Crafter");
                    }
                    case 11 -> block(level, pos.east(3), "refinedstorage:creative_controller");
                    case 12 -> {
                        matrix(level, pos.south(3));
                        test.assertTrue(bindings.bind(team.getTeamId(), level.getBlockEntity(pos.south(4).above())), "Matrix");
                    }
                    case 13 -> block(level, pos.south(4).east().above(2), "mekanism:induction_casing");
                }
                test.assertTrue(rival.getProgress(stock) == 0, "Rival progress");
                System.out.println("DIAG_SERVER step=" + phase + " progress=" + team.getProgress(stock));
            }
        });
    }

    private static UUID offline(String name) {
        return UUID.nameUUIDFromBytes(("OfflinePlayer:" + name).getBytes(StandardCharsets.UTF_8));
    }
}
