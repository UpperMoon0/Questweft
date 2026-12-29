package dev.nstut.questweft;

import de.marhali.json5.Json5Object;
import dev.ftb.mods.ftbquests.quest.*;
import dev.ftb.mods.ftbquests.quest.task.Task;
import dev.ftb.mods.ftbquests.quest.task.TaskTypes;
import dev.nstut.questweft.api.Metrics;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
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
    static final Identifier ONLINE = Identifier.parse("questweft_refined_storage:online");
    static final String[] MODES = {"off", "tracked", "hover", "hover", "tracked", "off"};
    static final int WARM = 40, LENGTH = 260, CLEAR = 40;

    @SubscribeEvent public static void functions(RegisterEvent event) {
        event.register(Registries.TEST_FUNCTION, TEST, () -> Loopback::volume);
    }

    @SubscribeEvent public static void tests(RegisterGameTestsEvent event) {
        var env = event.registerEnvironment(TEST);
        event.registerTest(TEST, new FunctionGameTestInstance(ResourceKey.create(Registries.TEST_FUNCTION, TEST),
                new TestData<>(env, Identifier.parse("minecraft:empty"), 20000, 0, true)));
    }

    final List<Task> scans = new ArrayList<>();
    ServerPlayer player;
    TeamData team;
    PacketMeter meter;
    PacketMeter.Snapshot start;
    ServerLevel level;
    BlockPos furnace, controller, device;
    Task production;
    Bindings state;
    int trial, time = -1;

    static void volume(GameTestHelper test) {
        var run = new Loopback();
        run.level = test.getLevel();
        var server = run.level.getServer();
        test.assertTrue(server instanceof GameTestServer, "Disposable GameTest required");
        run.furnace = test.absolutePos(new BlockPos(2, 4, 2));
        run.controller = run.furnace.south();
        run.device = run.controller.above();
        run.state = Bindings.of(server);
        run.tasks();
        server.getPlayerList().setViewDistance(3);
        server.getPlayerList().setSimulationDistance(3);
        server.setUsesAuthentication(false);
        try {
            server.getConnection().startTcpServerListener(InetAddress.getByName("127.0.0.1"), 25699);
        } catch (IOException ex) { throw new UncheckedIOException(ex); }
        System.out.println("METER_READY");
        test.onEachTick(() -> {
            java.util.concurrent.locks.LockSupport.parkNanos(45000000L);
            try { run.tick(test); }
            catch (IOException ex) { throw new UncheckedIOException(ex); }
        });
    }

    void tasks() {
        var file = ServerQuestFile.getInstance();
        var chapter = new Chapter(0x752001, file, file.getDefaultChapterGroup());
        chapter.onCreated();
        var quest = new Quest(0x752002, chapter);
        quest.onCreated();
        String corners = furnace.toShortString().replace(",", "") + " " + device.toShortString().replace(",", "");
        for (int i = 0; i < 16; i++) {
            boolean grid = i % 2 == 0;
            var key = grid ? ONLINE : Identifier.parse("questweft:infrastructure");
            var task = TaskTypes.TYPES.get(key).create(0x752100 + i, quest);
            var config = new Json5Object();
            config.addProperty("threshold", 1);
            config.addProperty("comparison", "EXACT");
            config.addProperty("duration", 1000);
            config.addProperty("scope", "AREA");
            config.addProperty("dimension", level.dimension().identifier().toString());
            config.addProperty("corners", corners);
            config.addProperty("aggregation", "SUM");
            if (!grid) config.addProperty("filter", "minecraft:furnace");
            task.readData(config, level.registryAccess());
            task.onCreated();
            scans.add(task);
        }
        production = TaskTypes.TYPES.get(Identifier.parse("questweft:item_production")).create(0x752003, quest);
        var order = new Json5Object();
        order.addProperty("count", 64);
        order.addProperty("input", "minecraft:raw_iron");
        order.addProperty("output", "minecraft:iron_ingot");
        production.readData(order, level.registryAccess());
        production.onCreated();
        file.markDirty();
    }

    void tick(GameTestHelper test) throws IOException {
        var server = level.getServer();
        if (time < 0) {
            if (!Files.exists(ROOT.resolve("WeftA.ready"))) return;
            player = server.getPlayerList().getPlayerByName("WeftA");
            test.assertTrue(player != null && player.getUUID().equals(UUID.nameUUIDFromBytes(
                    "OfflinePlayer:WeftA".getBytes(StandardCharsets.UTF_8))), "Wrong offline identity");
            team = ServerQuestFile.getInstance().getTeamData(player).orElseThrow();
            team.setLocked(true);
            meter = PacketMeter.install(player);
            time = 0;
        }
        test.assertTrue(!player.hasDisconnected() && server.getPlayerList().getPlayerCount() == 1, "Expected WeftA only");
        String mode = MODES[trial];
        boolean active = !mode.equals("off");
        UUID id = team.getTeamId();
        if (time == 0) {
            System.out.println("METER_START " + trial + " " + mode);
            level.setBlockAndUpdate(furnace, Blocks.FURNACE.defaultBlockState());
            level.setBlockAndUpdate(controller, BuiltInRegistries.BLOCK.getValue(
                    Identifier.parse("refinedstorage:creative_controller")).defaultBlockState());
            level.setBlockAndUpdate(device, BuiltInRegistries.BLOCK.getValue(
                    Identifier.parse("refinedstorage:autocrafter")).defaultBlockState());
        }
        if (time == WARM) {
            var grid = level.getBlockEntity(controller);
            var consumer = level.getBlockEntity(device);
            var network = Metrics.identity(ONLINE, grid);
            test.assertTrue(network != null && network == Metrics.identity(ONLINE, consumer), "Disconnected network");
            var oven = (FurnaceBlockEntity) level.getBlockEntity(furnace);
            if (active) {
                test.assertTrue(state.bind(id, oven) && state.add(id, grid) && state.add(id, consumer), "Link failed");
                team.setLocked(false);
            }
            start = meter.snapshot();
            oven.setItem(0, new ItemStack(Items.RAW_IRON));
            oven.setItem(1, new ItemStack(Items.COAL));
            if (mode.equals("hover")) Files.createFile(ROOT.resolve("hover"));
        }
        if (time >= WARM && time < WARM + LENGTH) {
            if (time % 20 == 0) player.setItemInHand(InteractionHand.MAIN_HAND,
                    new ItemStack(time % 40 == 0 ? Items.COBBLESTONE : Items.RAW_IRON));
            if (active) for (var task : scans) task.submitTask(team, player, ItemStack.EMPTY);
        }
        if (time == WARM + LENGTH) {
            var delta = meter.snapshot().minus(start);
            var output = ((FurnaceBlockEntity) level.getBlockEntity(furnace)).getItem(2);
            long credit = team.getProgress(production);
            System.out.printf("METER_ROW %d %s WeftA %d %d %s%n", trial, mode, output.getCount(), credit, delta);
            System.out.printf("METER_PROGRESS %d %s grid=%d furnace=%d%n", trial, mode,
                    team.getProgress(scans.get(0)), team.getProgress(scans.get(1)));
            test.assertTrue(output.is(Items.IRON_INGOT) && output.getCount() == 1 && credit == (active ? 1 : 0),
                    "Physical output mismatch");
            for (var task : scans) test.assertTrue(team.getProgress(task) == (active ? LENGTH : 0), "AREA progress drift");
            test.assertTrue(delta.inbound().packets() > 0 && delta.outbound().packets() > 0, "Missing TCP traffic");
            test.assertTrue((delta.questweftInbound().packets() > 0) == mode.equals("hover")
                    && (delta.questweftOutbound().packets() > 0) == mode.equals("hover"), "Unexpected observation packets");
            Files.deleteIfExists(ROOT.resolve("hover"));
            if (active) {
                team.setProgress(production, 0);
                for (var task : scans) team.setProgress(task, 0);
                team.setLocked(true);
                state.bind(id, null);
            }
            for (var pos : List.of(device, controller, furnace)) level.setBlock(pos, Blocks.AIR.defaultBlockState(), 35);
        }
        if (++time == WARM + LENGTH + CLEAR) {
            time = 0;
            if (++trial == MODES.length) {
                System.out.println("METER_PASS");
                test.succeed();
            }
        }
    }
}
