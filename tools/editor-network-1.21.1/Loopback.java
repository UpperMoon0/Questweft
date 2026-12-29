package dev.nstut.questweft;

import dev.ftb.mods.ftbquests.quest.*;
import dev.ftb.mods.ftbquests.quest.task.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.neoforged.neoforge.gametest.*;
import java.net.InetAddress;
import java.nio.file.*;
import java.util.*;

@GameTestHolder("questweft")
@PrefixGameTestTemplate(false)
public final class Loopback {
    static final boolean RESTART = Boolean.getBoolean("questweft.observe");
    static final long ID = 0x71C001;
    static final Path ROOT = Path.of(System.getProperty("questweft.loopbackDir"));
    static final List<String> METRICS = List.of("questweft:items", "questweft:infrastructure",
            "questweft_ae2:online", "questweft_refined_storage:online", "questweft_create:rpm",
            "questweft_mekanism:machine_active", "questweft_refined_storage:disk_percent");
    static Path preview(String metric) { return ROOT.resolve("previews").resolve(metric.replace(':', '-')); }
    static MeasurementTask find(Chapter chapter, String metric) {
        var type = TaskTypes.TYPES.get(ResourceLocation.parse(metric));
        return (MeasurementTask) chapter.getQuests().stream().flatMap(q -> q.getTasks().stream())
                .filter(t -> t.getType() == type).findFirst().orElseThrow();
    }
    private static void target(ServerLevel level, BlockPos pos, UUID team, String metric, boolean above) {
        switch (metric) {
            case "questweft:items", "questweft:infrastructure" -> {
                boolean stock = metric.endsWith(":items");
                level.setBlockAndUpdate(pos, (stock || above ? Blocks.BARREL : Blocks.CHEST).defaultBlockState());
                if (stock) ((BarrelBlockEntity) level.getBlockEntity(pos)).setItem(0, new ItemStack(Items.BREAD, above ? 34 : 32));
            }
            case "questweft_ae2:online", "questweft_refined_storage:online" -> {
                boolean ae = metric.startsWith("questweft_ae2:");
                level.setBlockAndUpdate(pos.west(), (above ? BuiltInRegistries.BLOCK.getOptional(ResourceLocation.parse(
                        ae ? "ae2:creative_energy_cell" : "refinedstorage:creative_controller")).orElseThrow() : Blocks.AIR).defaultBlockState());
                level.setBlockAndUpdate(pos, BuiltInRegistries.BLOCK.getOptional(ResourceLocation.parse(
                        ae ? "ae2:drive" : "refinedstorage:disk_drive")).orElseThrow().defaultBlockState());
            }
            default -> {
                EditorTargets.select(level, pos, team, metric, above);
                return;
            }
        }
        if (!Bindings.of(level.getServer()).bind(team, level.getBlockEntity(pos))) throw new AssertionError("Failed link");
    }

    @GameTest(template = "empty", timeoutTicks = 15000)
    public static void author(GameTestHelper test) throws Exception {
        var level = test.getLevel();
        var server = level.getServer();
        if (!(server instanceof GameTestServer)) throw new IllegalStateException("Disposable GameTest required");
        var file = ServerQuestFile.INSTANCE;
        if (!RESTART) new Chapter(ID, file, file.getDefaultChapterGroup()).onCreated();
        var chapter = file.getChapter(ID);
        test.assertTrue(chapter != null && chapter.getQuests().size() == (RESTART ? METRICS.size() : 0), "Saved quest count");
        var players = server.getPlayerList();
        players.setViewDistance(3);
        players.setSimulationDistance(3);
        server.getConnection().startTcpServerListener(InetAddress.getByName("127.0.0.1"), 25697);
        System.out.println("EDIT_READY restart=" + RESTART + " quests=" + chapter.getQuests().size());
        test.onEachTick(new Runnable() {
            int phase = -1;
            int ticks;
            public void run() {
                java.util.concurrent.locks.LockSupport.parkNanos(45000000L);
                String name = RESTART ? "WeftReader" : "WeftAuthor";
                var player = players.getPlayerByName(name);
                if (player == null) return;
                var team = file.getTeamData(player).orElseThrow();
                try {
                    if (!RESTART) {
                        if (phase == -1) {
                            players.getOps().add(new net.minecraft.server.players.ServerOpListEntry(player.getGameProfile(), 2, false));
                            team.setPlayerEditMode(player, true);
                            test.assertTrue(dev.ftb.mods.ftbquests.integration.PermissionsHelper.canPlayerEdit(player), "No edit permission");
                            dev.architectury.networking.NetworkManager.sendToPlayer(player,
                                    dev.ftb.mods.ftbquests.net.SyncEditorPermissionMessage.forPlayer(player));
                            Files.createFile(ROOT.resolve("operator"));
                            phase++;
                        }
                        if (!Files.exists(ROOT.resolve("synced"))) return;
                        test.assertTrue(chapter.getQuests().size() == METRICS.size(), "Server missing objectives");
                        var positions = new HashSet<String>();
                        for (var quest : chapter.getQuests()) {
                            String position = quest.getX() + "," + quest.getY();
                            test.assertTrue(positions.add(position), "Duplicate position");
                            System.out.println("EDIT_POSITION " + position + " " + quest.getTasks().iterator().next().getType().getTypeId());
                        }
                        file.markDirty();
                        file.saveNow();
                        System.out.println("EDIT_PASS saved=" + chapter.getQuests().size());
                        test.succeed();
                        return;
                    }
                    test.assertTrue(!player.hasPermissions(2), "Expected a non-operator");
                    if (!Files.exists(ROOT.resolve("synced"))) return;
                    if (phase < 0 || Files.exists(ROOT.resolve("seen-" + phase))) {
                        if (++phase == METRICS.size() * 2) {
                            System.out.println("EDIT_PASS all thresholds");
                            test.succeed();
                            return;
                        }
                        var metric = METRICS.get(phase / 2);
                        target(level, test.absolutePos(new BlockPos(3, 2 + 4 * (phase / 2), 3)), team.getTeamId(), metric, phase % 2 == 1);
                        ticks = 0;
                        System.out.println("EDIT_LINK " + phase + " " + metric);
                    }
                    var task = find(chapter, METRICS.get(phase / 2));
                    task.measure(team, server);
                    long progress = team.getProgress(task);
                    if (++ticks > 400) throw new AssertionError("Phase " + phase + " progress " + progress);
                    if (ticks > 30 && (phase % 2 == 0 ? progress == 0 : progress >= 20)
                            && !Files.exists(ROOT.resolve("active-" + phase))) Files.createFile(ROOT.resolve("active-" + phase));
                } catch (java.io.IOException e) { throw new java.io.UncheckedIOException(e); }
            }
        });
    }
}
