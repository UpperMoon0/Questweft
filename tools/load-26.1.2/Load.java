package dev.nstut.questweft;

import de.marhali.json5.Json5Object;
import dev.ftb.mods.ftbquests.quest.*;
import dev.ftb.mods.ftbquests.quest.task.TaskTypes;
import dev.nstut.questweft.api.Metrics;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.*;
import net.neoforged.bus.api.*;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.registries.RegisterEvent;

import java.nio.file.*;
import java.util.*;

@EventBusSubscriber(modid = "questweft")
public final class Load {
    private static final Identifier NAME = Identifier.parse("questweft:load");
    private static final Identifier ONLINE = Identifier.parse("questweft_refined_storage:online");
    private static final int ACTIVE = 260;
    private static final List<String> rows = new ArrayList<>();
    private static long started;
    private static String pending;

    @SubscribeEvent public static void functions(RegisterEvent event) {
        event.register(Registries.TEST_FUNCTION, NAME, () -> Load::run);
    }

    @SubscribeEvent public static void tests(RegisterGameTestsEvent event) {
        var env = event.registerEnvironment(NAME);
        event.registerTest(NAME, new FunctionGameTestInstance(ResourceKey.create(Registries.TEST_FUNCTION, NAME),
                new TestData<>(env, Identifier.parse("minecraft:empty"), 380, 0, true)));
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void pre(ServerTickEvent.Pre event) {
        started = System.nanoTime();
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void post(ServerTickEvent.Post event) {
        if (pending == null) return;
        rows.add(pending + "," + (System.nanoTime() - started));
        pending = null;
    }

    private static final Map<String, java.lang.reflect.Field> fields = new HashMap<>();
    private static int size(Bindings state, String name) {
        try {
            var field = fields.get(name);
            if (field == null) {
                field = Bindings.class.getDeclaredField(name);
                field.setAccessible(true);
                fields.put(name, field);
            }
            return ((Map<?, ?>) field.get(state)).size();
        } catch (ReflectiveOperationException failure) {
            throw new AssertionError(failure);
        }
    }

    private static long heap() {
        Runtime rt = Runtime.getRuntime();
        return rt.totalMemory() - rt.freeMemory();
    }

    public static void run(GameTestHelper test) {
        int active = Integer.getInteger("questweft.teams", -1);
        var level = test.getLevel();
        var server = level.getServer();
        test.assertTrue(active >= 0 && active <= 2 && server instanceof GameTestServer, "Disposable server required");
        var file = ServerQuestFile.getInstance();
        var quest = new Quest(51001, new Chapter(51002, file, new ChapterGroup(51003, file)));
        var teams = new TeamData[2];
        var state = Bindings.of(server);
        var furnaces = new FurnaceBlockEntity[2];
        var controllers = new BlockEntity[2];
        var devices = new BlockEntity[2];
        for (int i = 0; i < 2; i++) {
            teams[i] = file.getOrCreateTeamData(new UUID(0x71D026, i + 1));
            var pos = BlockPos.ZERO.east(i * 3);
            test.setBlock(pos, Blocks.FURNACE);
            test.setBlock(pos.south(), BuiltInRegistries.BLOCK.getValue(Identifier.parse("refinedstorage:creative_controller")));
            test.setBlock(pos.south().above(), BuiltInRegistries.BLOCK.getValue(Identifier.parse("refinedstorage:autocrafter")));
            furnaces[i] = (FurnaceBlockEntity) level.getBlockEntity(test.absolutePos(pos));
            controllers[i] = level.getBlockEntity(test.absolutePos(pos.south()));
            devices[i] = level.getBlockEntity(test.absolutePos(pos.south().above()));
        }
        var start = test.absolutePos(BlockPos.ZERO);
        var end = test.absolutePos(BlockPos.ZERO.offset(3, 1, 1));
        String corners = start.getX()+" "+start.getY()+" "+start.getZ()+" "+end.getX()+" "+end.getY()+" "+end.getZ();
        var tasks = new MeasurementTask[16];
        for (int i = 0; i < tasks.length; i++) {
            boolean grid = i % 2 == 0;
            var key = grid ? ONLINE : Identifier.parse("questweft:infrastructure");
            var task = (MeasurementTask) TaskTypes.TYPES.get(key).create(51100 + i, quest);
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
            tasks[i] = task;
        }
        var production = TaskTypes.TYPES.get(Identifier.parse("questweft:item_production")).create(51004, quest);
        var order = new Json5Object();
        order.addProperty("count", 64);
        order.addProperty("input", "minecraft:raw_iron");
        order.addProperty("output", "minecraft:iron_ingot");
        production.readData(order, level.registryAccess());
        production.onCreated();
        rows.add("index,tick,work_ns,save_ns,heap_bytes,subscriptions,previous,readings,searches,owners,bindings,output_a,output_b,credit_a,credit_b,grid_a,grid_b,furnace_a,furnace_b,tick_ns");
        System.out.println("LOAD26 area=" + corners + " teams=" + active + " seed=" + level.getSeed());
        test.onEachTick(new Runnable() {
            int index = -40;
            @Override public void run() {
                int n = index++;
                if (n == -10 || n == ACTIVE + 5) System.gc();
                if (n < -5) return;
                if (n == 0) {
                    for (int i = 0; i < 2; i++) {
                        Object network = Metrics.identity(ONLINE, controllers[i]);
                        test.assertTrue(network != null && network == Metrics.identity(ONLINE, devices[i])
                                && network != Metrics.identity(ONLINE, controllers[1-i]), "Wrong grid");
                        if (i < active) {
                            var id = teams[i].getTeamId();
                            test.assertTrue(state.bind(id, furnaces[i]) && state.add(id, controllers[i])
                                    && state.add(id, devices[i]), "Link failed");
                        }
                        furnaces[i].setItem(0, new ItemStack(Items.RAW_IRON));
                        furnaces[i].setItem(1, new ItemStack(Items.COAL));
                    }
                }
                if (n == ACTIVE) {
                    for (int i = 0; i < 2; i++) {
                        state.bind(teams[i].getTeamId(), null);
                        for (var entity : List.of(devices[i], controllers[i], furnaces[i]))
                            level.removeBlock(entity.getBlockPos(), false);
                    }
                    return;
                }
                if (n > ACTIVE && n < ACTIVE + 10) return;
                if (n == ACTIVE + 20) {
                    test.assertTrue(rows.size() == ACTIVE + 16, "Missing ticks " + rows.size());
                    try { Files.write(Path.of("load.csv"), rows); }
                    catch (java.io.IOException ex) { throw new java.io.UncheckedIOException(ex); }
                    System.out.println("LOAD26 passed teams=" + active);
                    test.succeed();
                    return;
                }
                if (n > ACTIVE + 20) return;
                long work = 0, save = 0;
                int running = n >= 0 && n < ACTIVE ? active : 0;
                if (n >= 0 && n < ACTIVE) {
                    long before = System.nanoTime();
                    for (int i = 0; i < running; i++)
                        for (var task : tasks) task.measure(teams[i], server);
                    work = System.nanoTime() - before;
                    if (n == 230) {
                        before = System.nanoTime();
                        file.saveNow();
                        server.saveEverything(true, true, true);
                        save = System.nanoTime() - before;
                    }
                    for (int i = 0; i < 2; i++) {
                        var output = furnaces[i].getItem(2);
                        long count = output.getCount();
                        test.assertTrue(count == 0 || count == 1 && output.is(Items.IRON_INGOT), "Bad output");
                        test.assertTrue(n < 220 || count == 1, "Furnace stalled");
                        test.assertTrue(teams[i].getProgress(production) == (i < running ? count : 0), "Production drift");
                        long expected = i < running ? Math.max(1, (n + 1) / 20 * 20) : 0;
                        for (var task : tasks)
                            test.assertTrue(teams[i].getProgress(task) == expected,
                                    "Tick " + n + " expected " + expected + " got " + teams[i].getProgress(task));
                    }
                }
                test.assertTrue(server.getPlayerList().getPlayerCount() == 0, "Headless test only");
                pending = n + "," + server.getTickCount() + "," + work + "," + save + "," + heap()
                        + "," + size(state, "current") + "," + size(state, "previous") + "," + size(state, "readings")
                        + "," + size(state, "searches") + "," + size(state, "owners") + "," + size(state, "bindings")
                        + "," + (n < ACTIVE ? furnaces[0].getItem(2).getCount() : -1)
                        + "," + (n < ACTIVE ? furnaces[1].getItem(2).getCount() : -1)
                        + "," + teams[0].getProgress(production) + "," + teams[1].getProgress(production)
                        + "," + teams[0].getProgress(tasks[0]) + "," + teams[1].getProgress(tasks[0])
                        + "," + teams[0].getProgress(tasks[1]) + "," + teams[1].getProgress(tasks[1]);
            }
        });
    }
}
