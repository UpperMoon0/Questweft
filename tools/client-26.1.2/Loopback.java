package dev.nstut.questweft;

import de.marhali.json5.Json5Object;
import dev.ftb.mods.ftbquests.quest.*;
import dev.ftb.mods.ftbquests.quest.task.TaskTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.FurnaceBlockEntity;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.registries.RegisterEvent;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

@EventBusSubscriber(modid = "questweft")
public final class Loopback {
    static final Path ROOT = Path.of(System.getProperty("questweft.loopbackDir"));
    static final Identifier TEST = Identifier.parse("questweft:volume");
    static final String MODE = System.getProperty("questweft.mode");
    static final boolean ABSENT = MODE.equals("absent");
    static final String[] STATES = {"missing","zero","private","recovered","remote","unloaded","loaded","network",
            "offline","repaired","blocked","unblocked","slow","smelt","other-team","other-stock","rejoin","restored","grace","expired","resumed","stale","fresh"};
    static final long FIRST = 0x726010;
    static long task(int i) {
        return FIRST + (i >= 7 && i <= 9 ? 1 : i == 10 || i == 11 ? 2 : i == 12 || i == 13 ? 3 : 0);
    }

    @SubscribeEvent public static void functions(RegisterEvent event) {
        event.register(Registries.TEST_FUNCTION, TEST, () -> Loopback::volume);
    }

    @SubscribeEvent public static void tests(RegisterGameTestsEvent event) {
        var env = event.registerEnvironment(TEST);
        event.registerTest(TEST, new FunctionGameTestInstance(ResourceKey.create(Registries.TEST_FUNCTION, TEST),
                new TestData<>(env, Identifier.parse("minecraft:empty"), 20000, 0, true)));
    }

    static void volume(GameTestHelper test) {
        var run = new Loopback();
        run.level = test.getLevel();
        var server = run.level.getServer();
        test.assertTrue(server instanceof GameTestServer, "Disposable GameTest required");
        run.pos = test.absolutePos(new BlockPos(2, 4, 2));
        run.state = Bindings.of(server);
        try { if (ABSENT || MODE.equals("diag")) run.tasks(); else Author.setup(run.level); } catch (RuntimeException e) { e.printStackTrace(); throw e; }
        server.getPlayerList().setViewDistance(3);
        server.getPlayerList().setSimulationDistance(3);
        server.setUsesAuthentication(false);
        try {
            server.getConnection().startTcpServerListener(InetAddress.getByName("127.0.0.1"), 25699);
        } catch (IOException ex) { throw new UncheckedIOException(ex); } catch (RuntimeException e) { e.printStackTrace(); throw e; }
        System.out.println("CLIENT26_READY");
        test.onEachTick(() -> {
            java.util.concurrent.locks.LockSupport.parkNanos(45000000L);
            try { if (ABSENT || MODE.equals("diag")) run.tick(test); else run.author.tick(test, run); }
            catch (IOException ex) { throw new UncheckedIOException(ex); } catch (RuntimeException e) { e.printStackTrace(); throw e; }
        });
    }

    ServerLevel level;
    BlockPos pos;
    Bindings state;
    UUID first;
    int phase = ABSENT ? 11 : 0, ticks;
    final Author author = new Author();
    net.minecraft.world.level.block.entity.BlockEntity alias;
    void tasks() {
        dev.nstut.questweft.api.StockIdentity.register(net.minecraft.world.level.block.entity.BarrelBlockEntity.class,
                (block, view) -> alias != null && block.getBlockPos().equals(pos) ? alias : view);
        var file = ServerQuestFile.getInstance();
        var chapter = new Chapter(0x726001, file, file.getDefaultChapterGroup());
        chapter.onCreated();
        var quests = new Quest[5];
        for (int i = 0; i < 5; i++) {
            if (ABSENT && i != 3) continue;
            var quest = quests[i] = new Quest(FIRST + 100 + i, chapter);
            quest.setPosition(2 * i, 0);
            quest.onCreated();
            String type = i == 1 ? "questweft_refined_storage:online" : i == 3 ? "questweft:item_production" : "questweft:items";
            var task = TaskTypes.TYPES.get(Identifier.parse(type)).create(FIRST + i, quest);
            var config = new Json5Object();
            if (i == 3) {
                config.addProperty("count", 2);
                config.addProperty("input", "minecraft:raw_iron");
                config.addProperty("output", "minecraft:iron_ingot");
                config.addProperty("window", 600);
                config.addProperty("sustain", 200);
            } else {
                if (i != 1) config.addProperty("filter", "minecraft:bread");
                config.addProperty("threshold", i == 1 ? 1 : 4);
                config.addProperty("duration", 6000);
                config.addProperty("grace", 200);
            }
            task.readData(config, level.registryAccess());
            task.onCreated();
        }
        if (!ABSENT) quests[2].addDependency(quests[4]);
        file.markDirty();
    }

    void place(BlockPos p, String name) {
        level.setBlockAndUpdate(p, BuiltInRegistries.BLOCK.getValue(Identifier.parse(name)).defaultBlockState());
    }
    void link(UUID id, BlockPos p) {
        if (!state.bind(id, level.getBlockEntity(p))) throw new AssertionError("Link " + p);
    }
    void stock(UUID id, BlockPos p, int n) {
        level.setBlockAndUpdate(p, Blocks.BARREL.defaultBlockState());
        var box = (net.minecraft.world.level.block.entity.BarrelBlockEntity) level.getBlockEntity(p);
        box.setItem(0, new ItemStack(Items.BREAD, n));
        link(id, p);
    }
    void tick(GameTestHelper test) throws IOException {
        var players = level.getServer().getPlayerList();
        var file = ServerQuestFile.getInstance();
        if (phase == STATES.length) return;
        String name = phase == 14 || phase == 15 ? "WeftB" : "WeftA";
        var player = players.getPlayerByName(name);
        if (player == null || !Files.exists(ROOT.resolve("ready-" + (phase < 14 ? 0 : phase < 16 ? 1 : 2)))) return;
        var team = file.getTeamData(player).orElseThrow();
        UUID id = team.getTeamId();
        var remote = pos.east(320);
        var drive = pos.south(2);
        if (ticks++ == 0) {
            test.assertTrue(player.getUUID().equals(UUID.nameUUIDFromBytes(("OfflinePlayer:" + name).getBytes(StandardCharsets.UTF_8)))
                    && !players.isOp(new net.minecraft.server.players.NameAndId(player.getGameProfile())), "Expected offline non-op");
            if (first == null) first = id;
            test.assertTrue(first.equals(id) == name.equals("WeftA"), "Team mismatch");
            System.out.println("DIAG_BEGIN " + phase + " " + STATES[phase] + " " + player.getUUID() + " team=" + id);
            switch (phase) {
                case 0, 14 -> state.bind(id, null);
                case 1 -> stock(id, pos, 0);
                case 2 -> {
                    var other = pos.east(2);
                    stock(id, other, 59);
                    alias = level.getBlockEntity(other);
                    stock(id, pos, 59);
                    state.placements.transfer(alias, UUID.nameUUIDFromBytes("OfflinePlayer:WeftB".getBytes(StandardCharsets.UTF_8)));
                }
                case 3 -> {
                    alias = null;
                    stock(id, pos, 8);
                }
                case 4, 6 -> {
                    level.setChunkForced(remote.getX() >> 4, remote.getZ() >> 4, true);
                    stock(id, remote, 9);
                }
                case 5 -> level.setChunkForced(remote.getX() >> 4, remote.getZ() >> 4, false);
                case 7 -> {
                    level.setChunkForced(remote.getX() >> 4, remote.getZ() >> 4, false);
                    place(drive.west(), "refinedstorage:creative_controller");
                    place(drive, "refinedstorage:disk_drive");
                    link(id, drive);
                }
                case 8 -> place(drive.west(), "minecraft:air");
                case 9 -> place(drive.west(), "refinedstorage:creative_controller");
                case 10 -> stock(id, pos, 8);
                case 11 -> {
                    if (ABSENT) test.assertTrue(file.getChapter(0x721001).getQuests().stream()
                            .flatMap(q -> q.getTasks().stream()).filter(UnavailableTask.class::isInstance).count() == 2,
                            "Expected two unavailable tasks");
                    else team.setProgress(file.getTask(FIRST + 4), 6000);
                }
                case 12 -> {
                    var oven = pos.above(2);
                    level.setBlockAndUpdate(oven, Blocks.FURNACE.defaultBlockState());
                    link(id, oven);
                    var f = (FurnaceBlockEntity) level.getBlockEntity(oven);
                    f.setItem(0, new ItemStack(Items.RAW_IRON));
                    f.setItem(1, new ItemStack(Items.COAL));
                }
                case 15 -> stock(id, pos.north(), 3);
                case 17 -> stock(id, pos, 12);
                case 21 -> player.setGameMode(net.minecraft.world.level.GameType.SPECTATOR);
                case 22 -> {
                    stock(id, pos, 13);
                    player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
                }
                case 18, 20 -> ((net.minecraft.world.level.block.entity.BarrelBlockEntity) level.getBlockEntity(pos))
                        .setItem(0, new ItemStack(Items.BREAD, phase == 18 ? 2 : 7));
            }
        }
        if (phase == 5 && level.getChunkSource().getChunkNow(remote.getX() >> 4, remote.getZ() >> 4) == null)
            if (!Files.exists(ROOT.resolve("unloaded"))) Files.createFile(ROOT.resolve("unloaded"));
        if (phase == 16 && ticks == 1) stock(id, pos, 8);
        if (ticks > 900) throw new AssertionError("No capture " + phase);
        if (!Files.exists(ROOT.resolve("seen-" + phase))) return;
        if (phase == 18 || phase == 19 || phase == 20) {
            long n = team.getProgress(file.getTask(FIRST));
            System.out.println("DIAG_GRACE " + STATES[phase] + " " + n);
            test.assertTrue(phase == 19 ? n == 0 : n > 0, "Grace progression mismatch");
        }
        if (phase == 5) test.assertTrue(level.getChunkSource().getChunkNow(remote.getX() >> 4, remote.getZ() >> 4) == null,
                "Observation forced a chunk load");
        if (phase == 13) test.assertTrue(((FurnaceBlockEntity)level.getBlockEntity(pos.above(2))).getItem(2).is(Items.IRON_INGOT),
                "Physical output missing");
        ticks = 0;
        if (++phase == (ABSENT ? 14 : STATES.length)) {
            System.out.println("CLIENT26_PASS");
            test.succeed();
        } else if (phase == 14 || phase == 16) System.out.println("CLIENT26_SWITCH " + (phase == 14 ? 0 : 1));
    }
}
