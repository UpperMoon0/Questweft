package dev.nstut.questweft;

import dev.ftb.mods.ftbquests.quest.*;
import dev.nstut.questweft.api.ResourceEvents;
import dev.nstut.questweft.api.Processing;
import dev.ftb.mods.ftbquests.quest.task.TaskTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.*;
import de.marhali.json5.Json5Object;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.registries.RegisterEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.minecraft.resources.ResourceKey;
import net.minecraft.core.registries.Registries;

import java.util.UUID;

@EventBusSubscriber(modid = "questweft")
public class QuestweftGameTest {
    // Test-only stock adapter. An alias advertises its real barrel as the physical owner.
    private static final java.util.Map<BarrelBlockEntity, BarrelBlockEntity> ALIASES = new java.util.IdentityHashMap<>();
    static {
        dev.nstut.questweft.api.StockIdentity.register(BarrelBlockEntity.class,
                (endpoint, view) -> ALIASES.getOrDefault(endpoint, endpoint));
    }

    private static final Identifier SMELT = Identifier.parse("questweft:furnace_production");
    private static final Identifier NAME = Identifier.parse("questweft:monitor_barrel");

    @SubscribeEvent
    public static void functions(RegisterEvent event) {
        event.register(Registries.TEST_FUNCTION, SMELT, () -> QuestweftGameTest::furnaceProduction);
        event.register(Registries.TEST_FUNCTION, NAME, () -> QuestweftGameTest::monitorBarrel);
    }

    @SubscribeEvent
    public static void tests(RegisterGameTestsEvent event) {
        var environment = event.registerEnvironment(NAME);
        event.registerTest(SMELT, new FunctionGameTestInstance(ResourceKey.create(Registries.TEST_FUNCTION, SMELT),
                new TestData<>(environment, Identifier.parse("minecraft:empty"), 320, 0, true)));
        event.registerTest(NAME, new FunctionGameTestInstance(ResourceKey.create(Registries.TEST_FUNCTION, NAME),
                new TestData<>(environment, Identifier.parse("minecraft:empty"), 60, 0, true)));
    }

    public static void monitorBarrel(GameTestHelper test) {
        var level = test.getLevel();
        var pos = BlockPos.ZERO;
        test.setBlock(pos, Blocks.BARREL);
        var barrel = (BarrelBlockEntity) level.getBlockEntity(test.absolutePos(pos));
        var file = ServerQuestFile.getInstance();
        var quest = new Quest(10001, new Chapter(10002, file, new ChapterGroup(10003, file)));
        var type = TaskTypes.TYPES.get(Identifier.parse("questweft:items"));
        var task = (MeasurementTask) type.create(10004, quest);
        Json5Object config = new Json5Object();
        config.addProperty("threshold", 64);
        config.addProperty("filter", "minecraft:bread");
        task.readData(config, level.registryAccess());
        var data = new TeamData(UUID.randomUUID(), true);
        var other = new TeamData(UUID.randomUUID(), true);
        var bindings = Bindings.of(level.getServer());
        test.assertTrue(bindings.bind(data.getTeamId(), barrel), "Initial binding failed");
        test.assertTrue(!bindings.bind(other.getTeamId(), barrel), "Duplicate binding accepted");
        barrel.setItem(0, new ItemStack(Items.BREAD, 32));
        barrel.setItem(1, new ItemStack(Items.STONE, 64));
        task.measure(data, level.getServer());
        task.measure(data, level.getServer());
        task.measure(other, level.getServer());
        test.assertTrue(data.getProgress(task) == 32, "Incorrect filtered inventory or repeated credit");
        test.assertTrue(other.getProgress(task) == 0, "Progress escaped team");
        var packet = new net.minecraft.network.FriendlyByteBuf(io.netty.buffer.Unpooled.buffer());
        try {
            TeamData.STREAM_CODEC.encode(packet, data);
            TeamData.STREAM_CODEC.encode(packet, other);
            var first = TeamData.STREAM_CODEC.decode(packet);
            var second = TeamData.STREAM_CODEC.decode(packet);
            test.assertTrue(first.getTeamId().equals(data.getTeamId()) && second.getTeamId().equals(other.getTeamId())
                    && first.getProgress(task) == 32 && second.getProgress(task) == 0 && !packet.isReadable(),
                    "Team sync mixed progress");
        } finally {
            packet.release();
        }
        var target = java.nio.file.Path.of(".", "questweft-team-fixture-v1.json5");
        try {
            if (java.nio.file.Files.exists(target)) {
                var restored = new TeamData(data.getTeamId(), true);
                restored.deserializeJson(dev.ftb.mods.ftblibrary.json5.Json5Util.load(target));
                test.assertTrue(restored.getProgress(task) == 32, "Lost team progress across runs");
                System.out.println("Questweft cross-process JSON5 team snapshot restored");
            }
            dev.ftb.mods.ftblibrary.json5.Json5Util.save(target, data.toJson());
            var fields = new Json5Object();
            task.writeData(fields, level.registryAccess());
            var configPath = java.nio.file.Path.of(".", "questweft-editor-fixture.json5");
            dev.ftb.mods.ftblibrary.json5.Json5Util.save(configPath, fields);
            var reloaded = type.create(10005, quest);
            reloaded.readData(dev.ftb.mods.ftblibrary.json5.Json5Util.load(configPath), level.registryAccess());
            test.assertTrue(reloaded.getMaxProgress() == 64, "JSON5 objective threshold lost");
        } catch (java.io.IOException failure) {
            throw new java.io.UncheckedIOException(failure);
        }
        var aliasPos = pos.east();
        test.setBlock(aliasPos, Blocks.BARREL);
        var alias = (BarrelBlockEntity) level.getBlockEntity(test.absolutePos(aliasPos));
        alias.setItem(0, new ItemStack(Items.BREAD, 32));
        ALIASES.put(alias, barrel);
        try {
            var aliases = (MeasurementTask) type.create(10008, quest);
            config.addProperty("scope", "LINKED");
            aliases.readData(config, level.registryAccess());
            test.assertTrue(bindings.add(data.getTeamId(), alias), "Link alias");
            aliases.measure(data, level.getServer());
            test.assertTrue(data.getProgress(aliases) == 32, "Alias doubled the same stock");
            test.assertTrue(bindings.release(level.dimension(), alias.getBlockPos()), "Unlink alias");
            test.assertTrue(bindings.bind(other.getTeamId(), alias), "Link rival alias");
            aliases.measure(other, level.getServer());
            test.assertTrue(other.getProgress(aliases) == 0, "Alias exposed another team's inventory");
            System.out.println("Questweft alias deduplication and rival ownership passed");
        } finally {
            ALIASES.remove(alias);
            bindings.release(level.dimension(), alias.getBlockPos());
            level.removeBlock(alias.getBlockPos(), false);
        }
        test.runAfterDelay(2, () -> {
            barrel.clearContent();
            task.measure(data, level.getServer());
            test.assertTrue(data.getProgress(task) == 0, "Stale inventory");
            bindings.bind(data.getTeamId(), null);
            test.succeed();
            com.mojang.logging.LogUtils.getLogger().info("Questweft barrel acceptance passed");
        });
    }

    public static void furnaceProduction(GameTestHelper test) {
        var level = test.getLevel();
        var pos = BlockPos.ZERO;
        test.setBlock(pos, Blocks.FURNACE);
        var furnace = (net.minecraft.world.level.block.entity.FurnaceBlockEntity)
                level.getBlockEntity(test.absolutePos(pos));
        var file = ServerQuestFile.getInstance();
        var quest = new Quest(51001, new Chapter(51002, file, new ChapterGroup(51003, file)));
        var data = file.getOrCreateTeamData(UUID.randomUUID());
        var state = Bindings.of(level.getServer());
        // A prior failed assertion can leave the test anchor owned in the saved fixture world.
        state.release(level.dimension(), furnace.getBlockPos());
        test.assertTrue(state.bind(data.getTeamId(), furnace), "Furnace binding failed");
        var outlet = pos.east();
        test.setBlock(outlet.below(), Blocks.BARREL);
        test.setBlock(outlet, Blocks.HOPPER);
        var hopper = (net.minecraft.world.level.block.entity.HopperBlockEntity) level.getBlockEntity(test.absolutePos(outlet));
        var receiver = (net.minecraft.world.level.block.entity.BarrelBlockEntity) level.getBlockEntity(test.absolutePos(outlet.below()));
        state.release(level.dimension(), hopper.getBlockPos());
        test.assertTrue(state.add(data.getTeamId(), hopper), "Hopper link failed");
        for (int i = 0; i < receiver.getContainerSize(); i++) receiver.setItem(i, new ItemStack(Items.COBBLESTONE, 64));
        hopper.setItem(0, new ItemStack(Items.BREAD, 3));
        var tasks = new java.util.ArrayList<ProcessingTask>();
        for (String kind : java.util.List.of("item_production", "energy_generation", "energy_consumption",
                "item_throughput", "item_delivery", "fluid_production", "efficiency")) {
            var key = Identifier.parse("questweft:" + kind);
            var task = (ProcessingTask) TaskTypes.TYPES.get(key).create(51004 + tasks.size(), quest);
            Json5Object config = new Json5Object();
            config.addProperty("count", 9000);
            if (kind.equals("item_throughput")) config.addProperty("scope", "LINKED");
            if (kind.equals("item_production")) {
                config.addProperty("input", "minecraft:raw_iron");
                config.addProperty("output", "minecraft:iron_ingot");
            }
            if (kind.equals("fluid_production")) config.addProperty("output", "minecraft:water");
            task.readData(config, level.registryAccess());
            task.onCreated();
            tasks.add(task);
        }
        String orderId = "questweft:test_surrender";
        var orderKey = Identifier.parse(orderId);
        if (!TaskTypes.TYPES.containsKey(orderKey)) Processing.registerSurrender(orderId, "minecraft:item/bread");
        var order = TaskTypes.TYPES.get(orderKey).create(51101, quest);
        var rival = TaskTypes.TYPES.get(orderKey).create(51102, quest);
        var payment = new Json5Object();
        payment.addProperty("count", 5L);
        payment.addProperty("output", "minecraft:bread");
        order.readData(payment, level.registryAccess());
        rival.readData(payment, level.registryAccess());
        order.onCreated();
        rival.onCreated();
        tasks.add((ProcessingTask) order);
        tasks.add((ProcessingTask) rival);
        var bread = new ItemStack(Items.BREAD, 3);
        java.util.function.BooleanSupplier reject = () -> { throw new AssertionError("Unsafe consumption"); };
        test.assertTrue(!Processing.surrender(furnace, orderId, new Object(), bread, reject), "Ambiguous order");
        payment.addProperty("output", "minecraft:stone");
        rival.readData(payment, level.registryAccess());
        Processing.record(furnace, orderId, new Object(), null, ItemStack.EMPTY, bread);
        test.assertTrue(!Processing.surrender(furnace, orderId, new Object(), bread, () -> false)
                && data.getProgress(order) == 0, "Failed debit or ordinary event counted");
        test.assertTrue(!Processing.surrender(hopper, orderId, new Object(), bread, reject), "Non-primary source");
        // An external provider can fail after taking items. Never retry the same receipt
        // or issue credit for a callback that failed to confirm the debit.
        var interrupted = new Object();
        var escrow = new ItemStack(Items.BREAD, 1);
        var fault = new IllegalStateException("Injected interruption after removal");
        try {
            Processing.surrender(furnace, orderId, interrupted, escrow, () -> {
                escrow.shrink(1);
                throw fault;
            });
            throw new AssertionError("Expected interrupted debit");
        } catch (IllegalStateException failure) {
            if (failure != fault) throw failure;
        }
        test.assertTrue(escrow.isEmpty() && data.getProgress(order) == 0, "Unconfirmed payment credited");
        test.assertTrue(!Processing.surrender(furnace, orderId, interrupted, bread, reject), "Interrupted receipt replayed");
        System.out.println("Questweft interrupted debit refused credit and replay");
        var priorDelivery = new Object();
        ResourceEvents.delivered(furnace, priorDelivery, bread);
        test.assertTrue(data.getProgress(tasks.get(4)) == 3, "Missing normal delivery");
        test.assertTrue(!Processing.surrender(furnace, orderId, priorDelivery, bread, reject), "Delivery reused for payment");
        var debit = new Object();
        test.assertTrue(Processing.surrender(furnace, orderId, debit, bread, () -> {
            test.assertTrue(!Processing.surrender(furnace, orderId, new Object(), bread, reject), "Reentrancy");
            ResourceEvents.delivered(furnace, new Object(), bread);
            test.assertTrue(data.getProgress(tasks.get(4)) == 3, "Nested callback advanced delivery");
            bread.shrink(3);
            return true;
        }) && bread.isEmpty() && data.getProgress(order) == 3, "Payment was lost");
        var two = new ItemStack(Items.BREAD, 2);
        ResourceEvents.delivered(furnace, debit, two);
        test.assertTrue(data.getProgress(tasks.get(4)) == 3, "Payment reused for delivery");
        test.assertTrue(!Processing.surrender(furnace, orderId, debit, two, reject), "Double spend");
        test.assertTrue(!Processing.surrender(furnace, orderId, new Object(), new ItemStack(Items.BREAD, 3), reject), "Excess payment");
        test.assertTrue(Processing.surrender(furnace, orderId, new Object(), two, () -> {
            two.shrink(2);
            return true;
        }) && data.isCompleted(order) && data.getProgress(rival) == 0, "Exact order failed");
        System.out.println("Questweft exclusive debit checks passed");
        for (var indexed : tasks) test.assertTrue(file.getTask(indexed.id) == indexed, "Resource task missing from FTB index");
        Object token = new Object();
        ResourceEvents.generated(furnace, token, 123);
        ResourceEvents.generated(furnace, token, 123);
        ResourceEvents.consumed(furnace, new Object(), 50);
        ResourceEvents.transferred(furnace, new Object(), new ItemStack(Items.IRON_INGOT, 7));
        ResourceEvents.fluidProduced(furnace, new Object(), null, "minecraft:lava", 1000);
        ResourceEvents.fluidProduced(furnace, new Object(), null, "minecraft:water", 500);
        ResourceEvents.converted(furnace, new Object(), 4, 5);
        ResourceEvents.converted(furnace, new Object(), 1, 2);
        furnace.setItem(2, new ItemStack(Items.IRON_INGOT, 7));
        furnace.setItem(0, new ItemStack(Items.RAW_IRON));
        furnace.setItem(1, new ItemStack(Items.COAL));
        long[] expected = {0, 123, 50, 7, 3, 500, 8000};
        for (int i = 0; i < expected.length; i++) {
            test.assertTrue(data.getProgress(tasks.get(i)) == expected[i],
                    "Incorrect evidence for " + tasks.get(i).key + " got " + data.getProgress(tasks.get(i)));
        }
        test.runAfterDelay(12, () -> {
            test.assertTrue(hopper.getItem(0).getCount() == 3 && data.getProgress(tasks.get(3)) == 7, "Blocked push counted");
            receiver.clearContent();
        });
        test.runAfterDelay(100, () -> {
            test.assertTrue(hopper.isEmpty() && receiver.getItem(0).getCount() == 3
                    && data.getProgress(tasks.get(3)) == 10, "First transfer failed");
            hopper.setItem(0, receiver.removeItem(0, 3));
        });
        test.runAfterDelay(220, () -> {
            try {
                test.assertTrue(hopper.isEmpty() && receiver.getItem(0).getCount() == 3, "Hopper did not transfer bread");
                test.assertTrue(data.getProgress(tasks.get(3)) == 13 && data.getProgress(tasks.get(4)) == 3,
                        "Recirculated bread must count as six transfers with no new delivery");
                System.out.println("Questweft recirculation passed");
                System.out.println("Questweft blocked and successful hopper pushes passed");
                test.assertTrue(furnace.getItem(2).getCount() == 8, "Furnace did not smelt");
                test.assertTrue(data.getProgress(tasks.get(0)) == 1, "Expected only the smelted ingot");
                com.mojang.logging.LogUtils.getLogger().info("Questweft furnace acceptance passed");
            } finally {
                state.bind(data.getTeamId(), null);
                for (var task : tasks) task.deleteSelf();

            }
            test.succeed();
        });
    }
}
