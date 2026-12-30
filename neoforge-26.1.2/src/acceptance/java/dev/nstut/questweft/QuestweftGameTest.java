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
        if (!net.neoforged.fml.ModList.get().isLoaded("questweft_refined_storage")) {
            String providerId = "questweft_refined_storage:disk_percent";
            var unavailable = dev.ftb.mods.ftbquests.quest.task.TaskType.getOrThrow(providerId).create(10099, quest);
            test.assertTrue(unavailable instanceof UnavailableTask && unavailable.hideProgressNumbers()
                    && unavailable.autoSubmitOnPlayerTick() == 0, "Missing adapter must be inert");
            var original = new Json5Object();
            original.addProperty("type", providerId);
            original.addProperty("custom", "opaque@filter");
            unavailable.readData(original, level.registryAccess());
            var rewritten = new Json5Object();
            rewritten.addProperty("type", "questweft:unavailable");
            unavailable.writeData(rewritten, level.registryAccess());
            test.assertTrue(original.equals(rewritten), "Lost unknown adapter settings");
            test.assertTrue(UnavailableTask.fallback("other:missing") == null, "Intercepted foreign namespace");
        }
        var type = TaskTypes.TYPES.get(Identifier.parse("questweft:items"));
        var rule = dev.nstut.questweft.api.EditorRules.forMetric(Identifier.parse("questweft:items"));
        test.assertTrue(rule.problem("absent_provider:bread").equals("questweft.editor.missing_resource"),
                "Missing item did not identify an unavailable provider or target");
        test.assertTrue(rule.problem("minecraft:air").equals("questweft.editor.item"),
                "Registered air incorrectly reported as a missing resource");
        test.assertTrue(rule.problem("bread").isEmpty(), "Valid shorthand item rejected");
        var task = (MeasurementTask) type.create(10004, quest);
        Json5Object config = new Json5Object();
        config.addProperty("threshold", 64);
        config.addProperty("filter", "minecraft:bread");
        task.readData(config, level.registryAccess());
        var data = new TeamData(UUID.randomUUID(), true);
        var other = new TeamData(UUID.randomUUID(), true);
        var bindings = Bindings.of(level.getServer());
        test.assertTrue(bindings.bind(data.getTeamId(), barrel), "Initial binding failed");
        test.assertTrue(barrel.getBlockPos().equals(bindings.highlight(data.getTeamId(), 1, level, barrel.getBlockPos()))
                && bindings.highlight(other.getTeamId(), 1, level, barrel.getBlockPos()) == null
                && bindings.highlight(data.getTeamId(), 2, level, barrel.getBlockPos()) == null
                && bindings.highlight(data.getTeamId(), 1, level, barrel.getBlockPos().east(40)) == null,
                "Highlight ownership, index or distance check failed");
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
        var instant = (MeasurementTask) type.create(91393, quest);
        var terms = new de.marhali.json5.Json5Object();
        terms.addProperty("sampling", 7);
        instant.readData(terms, level.registryAccess());
        var savedTerms = new de.marhali.json5.Json5Object();
        instant.writeData(savedTerms, level.registryAccess());
        var copyInstant = (MeasurementTask) type.create(91394, quest);
        copyInstant.readData(savedTerms, level.registryAccess());
        test.assertTrue(copyInstant.autoSubmitOnPlayerTick() == 7, "Lost saved cadence");
        var wire = new net.minecraft.network.RegistryFriendlyByteBuf(io.netty.buffer.Unpooled.buffer(), level.registryAccess());
        try {
            instant.writeNetData(wire);
            wire.writeInt(42);
            copyInstant.readNetData(wire);
            test.assertTrue(copyInstant.autoSubmitOnPlayerTick() == 7 && wire.readInt() == 42, "Cadence frame");
        } finally { wire.release(); }
        terms.addProperty("duration", 60);
        instant.readData(terms, level.registryAccess());
        test.assertTrue(instant.autoSubmitOnPlayerTick() == 1, "Timed task skipped a sample");
        instant.readData(new de.marhali.json5.Json5Object(), level.registryAccess());
        test.assertTrue(instant.autoSubmitOnPlayerTick() == 20, "Legacy default lost");
        System.out.println("Questweft cadence saved=7 synced=7 timed=1 legacy=20");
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
            // Use a distinct, non-proxy store. Both linked barrels expose this live hopper.
            test.setBlock(pos.south(), Blocks.HOPPER);
            var store = (net.minecraft.world.level.block.entity.HopperBlockEntity) level.getBlockEntity(test.absolutePos(pos.south()));
            store.setItem(0, new ItemStack(Items.BREAD, 32));
            test.assertTrue(bindings.add(data.getTeamId(), store), "Link physical store");
            dev.nstut.questweft.api.Metrics.MultiProbe mounts = (endpoint, filter, seen) -> {
                if (endpoint == store) return -1;
                var scan = new dev.nstut.questweft.api.ExternalStock(endpoint, seen);
                for (int i = 0; i < 2; i++)
                    scan.mount(level, store.getBlockPos(), net.minecraft.core.Direction.UP, false, () -> store.getItem(0).getCount());
                return scan.stock(() -> 64);
            };
            test.assertTrue(mounts.read(alias, "") == -3, "Unscoped backing escaped");
            if (!TaskTypes.TYPES.containsKey(Identifier.parse("questweft:external_targets"))) {
                var unavailable = UnavailableTask.fallback("questweft:external_targets").create(91397, quest);
                var definition = new Json5Object();
                definition.addProperty("type", "questweft:external_targets");
                definition.addProperty("scope", "LINKED");
                unavailable.readData(definition, level.registryAccess());
                var encoded = new Json5Object();
                unavailable.writeData(encoded, level.registryAccess());
                test.assertTrue(unavailable instanceof UnavailableTask && encoded.toString().contains("LINKED")
                        && encoded.toString().contains("questweft:external_targets"), "Missing storage adapter erased goal");
            }
            var syntaxKey = Identifier.parse("questweft:test_runtime_text");
            if (!TaskTypes.TYPES.containsKey(syntaxKey)) {
                dev.nstut.questweft.api.Metrics.registerCondition(syntaxKey.toString(), "minecraft:item/bread",
                        endpoint -> endpoint, (entity, raw) -> true,
                        new dev.nstut.questweft.api.EditorRules.Rule(dev.nstut.questweft.api.EditorRules.Kind.TEXT,
                                false, false, "bad_text", id -> false));
                dev.nstut.questweft.api.EditorRules.textSyntax(syntaxKey.toString(), "ore@1"::equals);
            }
            var syntaxTask = (MeasurementTask) TaskTypes.TYPES.get(syntaxKey).create(91396, quest);
            var draft = new de.marhali.json5.Json5Object();
            draft.addProperty("filter", "ore@2");
            syntaxTask.readData(draft, level.registryAccess());
            syntaxTask.measure(data, level.getServer());
            test.assertTrue(data.getProgress(syntaxTask) == 0, "Imported text bypassed provider rule");
            draft.addProperty("filter", "ore@1");
            syntaxTask.readData(draft, level.registryAccess());
            syntaxTask.measure(data, level.getServer());
            test.assertTrue(data.getProgress(syntaxTask) == 1, "Valid text rejected");
            var physicalKey = Identifier.parse("questweft:test_physical_identity");
            if (!TaskTypes.TYPES.containsKey(physicalKey))
                dev.nstut.questweft.api.Metrics.register(physicalKey.toString(), "minecraft:item/bread",
                        (endpoint, ignored) -> 32, endpoint -> {
                            if (!(endpoint instanceof BarrelBlockEntity b)) return null;
                            var canonical = ALIASES.getOrDefault(b, b);
                            return dev.nstut.questweft.api.Metrics.allowedBacking(endpoint, canonical) ? canonical : null;
                        });
            var physicalTask = (MeasurementTask) TaskTypes.TYPES.get(physicalKey).create(91395, quest);
            physicalTask.readData(config, level.registryAccess());
            physicalTask.measure(data, level.getServer());
            test.assertTrue(data.getProgress(physicalTask) == 32, "Authorized identity skipped or doubled");
            var mounted = new MeasurementTask(91391, quest, Identifier.parse("questweft:external_targets"), mounts);
            mounted.readData(config, level.registryAccess());
            mounted.measure(data, level.getServer());
            test.assertTrue(data.getProgress(mounted) == 32, "Repeated external mount doubled stock");
            var invalid = new MeasurementTask(91392, quest, Identifier.parse("questweft:external_targets"),
                    (dev.nstut.questweft.api.Metrics.MultiProbe) (endpoint, filter, seen) -> endpoint == barrel ? 32 : -3);
            invalid.readData(config, level.registryAccess());
            invalid.measure(data, level.getServer());
            test.assertTrue(data.getProgress(invalid) == 0, "Partial external sum escaped");
            test.assertTrue(bindings.release(level.dimension(), alias.getBlockPos()), "Unlink alias");
            test.assertTrue(bindings.bind(other.getTeamId(), alias), "Link rival alias");
            test.assertTrue(bindings.targetStatus(other.getTeamId(), aliases.selection) == Observation.Status.VALUE,
                    "The proxy itself should be authorized");
            test.assertTrue(bindings.backingStatus(other.getTeamId(), barrel) == Observation.Status.DENIED,
                    "Foreign backing must report denied without resolving its location for the viewer");
            test.assertTrue(bindings.backingStatus(data.getTeamId(), barrel) == Observation.Status.VALUE,
                    "Owner lost access to backing");
            mounted.measure(other, level.getServer());
            test.assertTrue(other.getProgress(mounted) == 0, "Foreign external mount escaped");
            bindings.release(level.dimension(), store.getBlockPos());
            level.removeBlock(store.getBlockPos(), false);
            System.out.println("Questweft physical mounts owner=32 rival=0 stale=0 unscoped=denied");
            aliases.measure(other, level.getServer());
            test.assertTrue(other.getProgress(aliases) == 0, "Alias exposed another team's inventory");
            System.out.println("Questweft alias deduplication and rival ownership passed, authorized proxy with denied backing");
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
                "item_throughput", "item_delivery", "fluid_production", "efficiency", "chain_production")) {
            var key = Identifier.parse("questweft:" + kind);
            var task = (ProcessingTask) TaskTypes.TYPES.get(key).create(51004 + tasks.size(), quest);
            Json5Object config = new Json5Object();
            config.addProperty("count", 9000);
            if (kind.equals("item_throughput") || kind.equals("chain_production")) config.addProperty("scope", "LINKED");
            if (kind.equals("item_production")) {
                config.addProperty("input", "minecraft:raw_iron");
                config.addProperty("output", "minecraft:iron_ingot");
            }
            if (kind.equals("fluid_production")) config.addProperty("output", "minecraft:water");
            if (kind.equals("item_production")) {
                config.addProperty("window", 600);
                config.addProperty("sustain", 200);
                task.readData(config, level.registryAccess());
                test.assertTrue(task.formatMaxProgress().equals("0:10") && task.formatProgress(null, 1).equals("0:00")
                        && task.formatProgress(null, 201).equals("0:10"), "Sustained time must exclude the initial marker");
                config.addProperty("sustain", 33);
                task.readData(config, level.registryAccess());
                test.assertTrue(task.formatMaxProgress().equals("33t") && task.formatProgress(null, 16).equals("15t"),
                        "Subsecond precision must use ticks on both sides");
                config.remove("sustain");
                config.remove("window");
            }
            task.readData(config, level.registryAccess());
            task.onCreated();
            tasks.add(task);
        }
        // Two metrics emitted from one commit may fund open tasks only.
        int base = 51790;
        for (String requirement : java.util.List.of("completed", "one_started", "all_started")) {
            base += 10;
            boolean started = !requirement.equals("completed");
            var prep = new Quest(base + 0, quest.getChapter());
            var next = new Quest(base + 1, quest.getChapter());
            var independent = new Quest(base + 2, quest.getChapter());
            prep.onCreated();
            if (started) {
                var config = new Json5Object();
                config.addProperty("x", 1.0);
                config.addProperty("y", 1.0);
                config.addProperty("dependency_requirement", requirement);
                next.readData(config, level.registryAccess());
            }
            next.addDependency(prep);
            next.onCreated();
            independent.onCreated();
            String deliveryId = "questweft:test_delivery";
            String jobId = "questweft:test_job";
            var deliveryKey = Identifier.parse(deliveryId);
            var jobKey = Identifier.parse(jobId);
            if (!TaskTypes.TYPES.containsKey(deliveryKey)) Processing.registerOutput(deliveryId, "minecraft:item/bread", false);
            if (!TaskTypes.TYPES.containsKey(jobKey)) Processing.registerOutput(jobId, "minecraft:item/bread", false, true);
            var delivery = TaskTypes.TYPES.get(deliveryKey).create(base + 3, prep);
            var gatedJob = TaskTypes.TYPES.get(jobKey).create(base + 4, next);
            var openJob = TaskTypes.TYPES.get(jobKey).create(base + 5, independent);
            if (started) {
                var partial = new Json5Object();
                partial.addProperty("count", 500L);
                delivery.readData(partial, level.registryAccess());
            }
            delivery.onCreated();
            gatedJob.onCreated();
            openJob.onCreated();
            try {
                var result = new ItemStack(Items.BREAD);
                var same = new Object();
                test.assertTrue(!data.canStartTasks(next), "Dependency must start locked");
                Processing.record(furnace, deliveryId, same, null, ItemStack.EMPTY, result);
                Processing.record(furnace, jobId, same, null, ItemStack.EMPTY, result);
                test.assertTrue(data.getProgress(delivery) == 0 && data.getProgress(openJob) == 0,
                        "Generic operation credited typed quantities");
                Processing.recordQuantity(furnace, deliveryId, same, result, started ? 200 : 1);
                Processing.recordQuantity(furnace, jobId, same, result, 1);
                test.assertTrue(data.isCompleted(delivery) != started && data.getProgress(delivery) == (started ? 200 : 1) && data.isCompleted(openJob)
                        && data.canStartTasks(next) && data.getProgress(gatedJob) == 0, "Commit leaked through a dependency");
                Processing.recordQuantity(furnace, jobId, new Object(), result, 1);
                test.assertTrue(data.isCompleted(gatedJob), "Second operation did not complete the dependent job");
                System.out.println("Questweft delivery + job requirement=" + requirement + " first=" + data.getProgress(delivery) + " open=1 gated=0 second gated=1");
            } finally {
                delivery.deleteSelf();
                openJob.deleteSelf();
                gatedJob.deleteSelf();
                next.deleteSelf();
                independent.deleteSelf();
                prep.deleteSelf();
            }
        }
        // Same filter, different units. Never credit 250 jobs from a 250 mB transfer.
        for (int mode = 0; mode < 3; mode++) {
            String id = "questweft:test_output_" + mode;
            var type = Identifier.parse(id);
            if (!TaskTypes.TYPES.containsKey(type)) Processing.registerOutput(id, "minecraft:item/bucket", mode != 0, mode == 2);
            var metric = (ProcessingTask) TaskTypes.TYPES.get(type).create(51910 + mode, quest);
            var filter = new Json5Object();
            filter.addProperty("output", mode == 0 ? "minecraft:bread" : "minecraft:water");
            filter.addProperty("count", 1000L);
            metric.readData(filter, level.registryAccess());
            metric.onCreated();
            tasks.add(metric);
            var commit = new Object();
            Processing.recordFluid(furnace, id, new Object(), "minecraft:lava", 1);
            Processing.recordQuantity(furnace, id, new Object(), new ItemStack(Items.COAL), 1);
            for (int i = 0; i < 2; i++) {
                Processing.recordFluid(furnace, id, commit, "minecraft:water", 250);
                Processing.recordQuantity(furnace, id, commit, new ItemStack(Items.BREAD), 90);
                if (mode == 2) Processing.recordFluid(furnace, id, commit, "minecraft:water", 1);
            }
            var multi = new Object();
            for (int repeat = 0; repeat < 2; repeat++)
                Processing.recordBatch(furnace, id, multi, java.util.List.of(new ItemStack(Items.BREAD, 2),
                        new ItemStack(Items.COAL), ItemStack.EMPTY, new ItemStack(Items.BREAD, 4)));
            test.assertTrue(data.getProgress(metric) == (mode == 0 ? 96 : mode == 1 ? 250 : 1),
                    "Output registration, filter or deduplication failed for " + id);
        }
        var production = TaskTypes.TYPES.get(Identifier.parse("questweft:item_production"));
        for (String result : java.util.List.of("", "minecraft:apple", "minecraft:stick")) {
            var batch = (ProcessingTask) production.create(51920 + tasks.size(), quest);
            var config = new Json5Object();
            config.addProperty("count", 1000);
            config.addProperty("output", result);
            config.addProperty("input", "minecraft:oak_log");
            batch.readData(config, level.registryAccess());
            batch.onCreated();
            tasks.add(batch);
        }
        var batchToken = new Object();
        for (int repeat = 0; repeat < 2; repeat++)
            ResourceEvents.producedBatch(furnace, batchToken, null, new ItemStack(Items.OAK_LOG),
                    java.util.List.of(new ItemStack(Items.STICK, 2), ItemStack.EMPTY,
                            new ItemStack(Items.APPLE), new ItemStack(Items.STICK, 4)));
        test.assertTrue(data.getProgress(tasks.get(tasks.size() - 3)) == 7
                && data.getProgress(tasks.get(tasks.size() - 2)) == 1
                && data.getProgress(tasks.getLast()) == 6, "Secondary or repeated output miscounted");
        var recipeToken = new Object();
        var consumed = java.util.List.of(new ItemStack(Items.COAL), new ItemStack(Items.OAK_LOG, 2));
        var actual = java.util.List.of(new ItemStack(Items.STICK, 2), new ItemStack(Items.APPLE));
        Processing.recordRecipeBatch(furnace, "questweft:item_production", recipeToken, null, consumed, actual);
        ResourceEvents.producedRecipeBatch(furnace, recipeToken, null, java.util.List.of(ItemStack.EMPTY), actual);
        for (int repeat = 0; repeat < 2; repeat++)
            ResourceEvents.producedRecipeBatch(furnace, recipeToken, null, consumed, actual);
        test.assertTrue(data.getProgress(tasks.get(tasks.size() - 3)) == 10
                && data.getProgress(tasks.get(tasks.size() - 2)) == 2
                && data.getProgress(tasks.getLast()) == 8, "Multi-input result mismatch");
        System.out.println("Questweft secondary input batch total=3 apple=1 stick=2 duplicate=0");
        String saw = "questweft:test_saw";
        var sawKey = Identifier.parse(saw);
        if (!TaskTypes.TYPES.containsKey(sawKey)) Processing.register(saw, "minecraft:item/stick");
        var operationGoal = (ProcessingTask) TaskTypes.TYPES.get(sawKey).create(91808, quest);
        var conditions = new Json5Object();
        conditions.addProperty("count", 50L);
        conditions.addProperty("window", 200);
        conditions.addProperty("input", "minecraft:oak_log");
        conditions.addProperty("output", "minecraft:apple");
        operationGoal.readData(conditions, level.registryAccess());
        operationGoal.onCreated();
        tasks.add(operationGoal);
        for (int repeat = 0; repeat < 2; repeat++)
            Processing.recordRecipeBatch(furnace, saw, recipeToken, null, consumed, actual);
        test.assertTrue(data.getProgress(operationGoal) == 1, "Secondary operation double counted");
        Processing.recordRecipeBatch(furnace, saw, new Object(), null, consumed, actual);
        test.assertTrue(data.getProgress(operationGoal) == 2, "Second operation dropped");
        conditions.addProperty("output", "minecraft:stick");
        operationGoal.readData(conditions, level.registryAccess());
        Processing.recordRecipeBatch(furnace, saw, new Object(), null, consumed, actual);
        test.assertTrue(data.getProgress(operationGoal) == 1, "Old window carried into edited filter");
        data.setProgress(operationGoal, 0);
        Processing.recordRecipeBatch(furnace, saw, new Object(), null, consumed, actual);
        test.assertTrue(data.getProgress(operationGoal) == 1, "Reset retained window events");
        System.out.println("Questweft saw secondary operations=2 edited=1 reset=1");
        Processing.recordRecipeBatch(furnace, saw, new Object(), null, java.util.List.of(), actual);
        test.assertTrue(data.getProgress(operationGoal) == 1, "Fluid-only input satisfied an item filter");
        conditions.addProperty("input", "");
        operationGoal.readData(conditions, level.registryAccess());
        data.setProgress(operationGoal, 0);
        Processing.recordRecipeBatch(furnace, saw, new Object(), null, java.util.List.of(), actual);
        test.assertTrue(data.getProgress(operationGoal) == 1, "Lost secondary result of fluid-only input");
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
        var interrupted = UUID.randomUUID();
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
        // A deserialized UUID has fresh Java identity and bypasses the tick-local token guard.
        test.assertTrue(!Processing.surrender(furnace, orderId, UUID.fromString(interrupted.toString()),
                new ItemStack(Items.BREAD), reject), "Reconstructed operation replayed");
        try {
            var journal = HandIns.journal(level.getServer());
            var request = new HandInJournal.Request(interrupted, null, data.getTeamId(), 51001, 51101,
                    "minecraft:bread", 1, 0);
            var pending = new HandInJournal.Entry(request, HandInJournal.Stage.PENDING);
            test.assertTrue(pending.equals(journal.read(interrupted)), "Uncertain external debit lost");
            test.assertTrue(!journal.resolve(interrupted, false, true), "Unauthorized resolution");
            escrow.grow(1); // Test operator restores the withheld bread before voiding.
            test.assertTrue(escrow.getCount() == 1 && journal.resolve(interrupted, true, false)
                    && !journal.resolve(interrupted, true, true) && data.getProgress(order) == 0,
                    "Resolution changed quest progress or settled twice");
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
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
        try {
            var server = level.getServer();
            for (var malformed : java.util.List.of("{}", "{name:'incomplete',lock:false}")) {
                var broken = UUID.randomUUID();
                var bad = server.getWorldPath(ServerQuestFile.FTBQUESTS_DATA).resolve(broken + ".json5");
                java.nio.file.Files.createDirectories(bad.getParent());
                java.nio.file.Files.writeString(bad, malformed, java.nio.file.StandardOpenOption.CREATE_NEW);
                try {
                    HandIns.savedTeam(server, broken);
                    throw new AssertionError("Invalid JSON5 team accepted");
                } catch (java.io.IOException expected) {
                    test.assertTrue(expected.getCause() != null, "Lost invalid team diagnosis");
                } finally {
                    java.nio.file.Files.delete(bad);
                }
            }
            System.out.println("Questweft incomplete team JSON5 rejected");
            var payer = new net.neoforged.neoforge.common.util.FakePlayer(level,
                    new com.mojang.authlib.GameProfile(UUID.nameUUIDFromBytes(
                            "OfflinePlayer:Weft26".getBytes(java.nio.charset.StandardCharsets.UTF_8)), "Weft26"));
            payer.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
            payer.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(Items.BREAD, 8));
            var goal = new Quest(51110, quest.getChapter());
            goal.onCreated();
            var personal = (ProcessingTask) TaskTypes.TYPES.get(Identifier.parse("questweft:personal_hand_in")).create(51111, goal);
            var terms = new Json5Object();
            terms.addProperty("count", 3L);
            terms.addProperty("output", "minecraft:bread");
            terms.addProperty("personal_xp", 7);
            personal.readData(terms, level.registryAccess());
            personal.onCreated();
            var reward = new dev.ftb.mods.ftbquests.quest.reward.XPReward(51112, goal, 7);
            var tag = new Json5Object();
            tag.addProperty("team_reward", true);
            tag.addProperty("auto", "disabled");
            tag.addProperty("xp", 7);
            reward.readData(tag, level.registryAccess());
            reward.onCreated();
            var op = UUID.randomUUID();
            test.assertTrue(personal.payPersonal(data, server, payer, 3, op), "Personal payment failed");
            test.assertTrue(HandIns.journal(server).read(op).stage() == HandInJournal.Stage.SETTLED,
                    "Unverified JSON5 payment");
            test.assertTrue(HandIns.resume(server, payer, data, op) && payer.getMainHandItem().getCount() == 5
                    && payer.totalExperience == 7 && HandIns.savedTeam(server, data.getTeamId()).getProgress(personal) == 3,
                    "Personal payment replay");
            test.assertTrue(reward.isTeamReward(), "Expected shared reward");
            data.claimReward(payer, reward, false);
            data.claimReward(payer, reward, false);
            var snapshot = HandIns.playerSnapshot(server, payer);
            var claimId = UUID.fromString(snapshot.getCompoundOrEmpty("NeoForgeData")
                    .getStringOr("questweft:last_shared_xp", ""));
            var settled = HandIns.journal(server).read(claimId);
            test.assertTrue(settled != null && settled.request().task() == reward.id
                    && settled.stage() == HandInJournal.Stage.SETTLED, "Missing shared claim proof");
            test.assertTrue(payer.totalExperience == 14 && snapshot.getIntOr("XpTotal", -1) == 14
                    && HandIns.savedTeam(server, data.getTeamId()).isRewardClaimed(payer.getUUID(), reward)
                    && HandIns.journal(server).open().stream().noneMatch(e -> e.request().task() == reward.id),
                    "Shared payout did not settle exactly once");
            System.out.println("Questweft personal and shared payment verified 5 bread, 3 units, 14 saved XP and one flag");
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
        for (var indexed : tasks) test.assertTrue(file.getTask(indexed.id) == indexed, "Resource task missing from FTB index");
        Object token = new Object();
        ResourceEvents.generated(furnace, token, 123);
        ResourceEvents.generated(furnace, token, 123);
        ResourceEvents.consumed(furnace, new Object(), 50);
        ResourceEvents.transferred(furnace, new Object(), new ItemStack(Items.IRON_INGOT, 7));
        ResourceEvents.fluidProduced(furnace, new Object(), null, "minecraft:lava", 1000);
        var fluidToken = new Object();
        for (String invalid : java.util.List.of("", "bad fluid", "missing:unknown", "minecraft:empty"))
            ResourceEvents.fluidProduced(furnace, fluidToken, null, invalid, 800);
        ResourceEvents.fluidProduced(furnace, fluidToken, null, "water", 500);
        ResourceEvents.fluidProduced(furnace, fluidToken, null, "minecraft:water", 500);
        test.assertTrue(data.getProgress(tasks.get(5)) == 500, "Bad fluid reserved operation or duplicate accepted");
        var ore = new ItemStack(Items.RAW_IRON);
        var batchIron = new ItemStack(Items.IRON_INGOT, 2);
        var finalItems = new ItemStack(Items.IRON_NUGGET, 18);
        Processing.record(hopper, "questweft:chain_production", new Object(), null, ItemStack.EMPTY, finalItems);
        test.assertTrue(data.getProgress(tasks.get(7)) == 0, "Public single-machine callback forged chain proof");
        String textKey = "questweft:text_fixture";
        if (dev.nstut.questweft.api.EditorRules.forMetric(Identifier.parse(textKey)).optional()) {
            dev.nstut.questweft.api.EditorRules.register(textKey, dev.nstut.questweft.api.EditorRules.Kind.TEXT,
                    false, false, "invalid", id -> false);
            dev.nstut.questweft.api.EditorRules.textSyntax(textKey, value -> value.equals("ore@1"));
        }
        var syntax = dev.nstut.questweft.api.EditorRules.forMetric(Identifier.parse(textKey));
        test.assertTrue(syntax.problem("ore@1").isEmpty() && !syntax.problem("").isEmpty()
                && !syntax.problem("ore@2").isEmpty()
                && dev.nstut.questweft.api.EditorRules.forMetric(Identifier.parse("another:custom")).problem("opaque@3").isEmpty(),
                "Text syntax leaked between providers");
        String customKey = "questweft:component_fixture";
        var componentRule = dev.nstut.questweft.api.EditorRules.forMetric(Identifier.parse(customKey));
        if (componentRule.kind() == dev.nstut.questweft.api.EditorRules.Kind.TEXT) {
            dev.nstut.questweft.api.EditorRules.register(customKey,
                    dev.nstut.questweft.api.EditorRules.Kind.ITEM, false, false, "bad", id -> id.getPath().equals("bread"));
            dev.nstut.questweft.api.EditorRules.itemComponents(customKey, raw -> raw.endsWith("[name=@sample]"));
            componentRule = dev.nstut.questweft.api.EditorRules.forMetric(Identifier.parse(customKey));
        }
        test.assertTrue(componentRule.problem("bread").isEmpty()
                && componentRule.problem("minecraft:bread[name=@sample]").isEmpty()
                && !componentRule.problem("minecraft:bread[").isEmpty()
                && !componentRule.problem("minecraft:apple[name=@sample]").isEmpty()
                && !componentRule.problem("missing:bread[name=@sample]").isEmpty()
                && !componentRule.problem("minecraft:bread@north").isEmpty()
                && Picker.withSide("bread[name=@sample]", "minecraft:apple").equals("minecraft:apple"),
                "Component filters lost provider or registry validation");
        var filterTest = dev.nstut.questweft.api.StackFilter.parse("minecraft:bread[minecraft:custom_data={tier:3}]");
        var marked = new ItemStack(Items.BREAD);
        test.assertTrue(filterTest != null && !filterTest.matches(marked), "Missing component matched");
        var custom = new net.minecraft.nbt.CompoundTag();
        custom.putInt("tier", 3);
        marked.set(net.minecraft.core.component.DataComponents.CUSTOM_DATA,
                net.minecraft.world.item.component.CustomData.of(custom));
        test.assertTrue(filterTest.matches(marked) && dev.nstut.questweft.api.StackFilter.parse("bread").matches(marked)
                && dev.nstut.questweft.api.StackFilter.parse("bread[missing:field=2]") == null
                && dev.nstut.questweft.api.StackFilter.parse("bread[minecraft:custom_data={tier:4}]") != null
                && !dev.nstut.questweft.api.StackFilter.parse("bread[minecraft:custom_data={tier:4}]").matches(marked),
                "Component filter accepted invalid or wrong data");
        System.out.println("Questweft component subset, missing field, shorthand and wrong value checks passed");
        var chainToken = new Object();
        var handle = dev.nstut.questweft.api.CommittedChain.begin(furnace, chainToken, ore, batchIron);
        test.assertTrue(handle != null && dev.nstut.questweft.api.CommittedChain.begin(furnace, chainToken, ore, batchIron) == null,
                "Repeated chain start");
        test.assertTrue(!handle.finish(hopper, new ItemStack(Items.IRON_INGOT), finalItems)
                && !handle.finish(hopper, batchIron, finalItems), "Partial intermediate or reused handle");
        for (var wrong : java.util.List.of(furnace, receiver)) {
            var invalid = dev.nstut.questweft.api.CommittedChain.begin(furnace, new Object(), ore, batchIron);
            test.assertTrue(!invalid.finish(wrong, batchIron, finalItems), "Self or unlinked chain");
        }
        var valid = dev.nstut.questweft.api.CommittedChain.begin(furnace, new Object(), ore, batchIron);
        test.assertTrue(valid.finish(hopper, batchIron, finalItems) && !valid.finish(hopper, batchIron, finalItems)
                && data.getProgress(tasks.get(7)) == 18, "Chain provenance, quantity or replay");
        System.out.println("Questweft linked chain passed 18, partial/self/unlinked/replay rejected");
        ResourceEvents.converted(furnace, new Object(), 4, 5);
        ResourceEvents.converted(furnace, new Object(), 1, 2);
        furnace.setItem(2, new ItemStack(Items.IRON_INGOT, 7));
        var lit = (MeasurementTask) TaskTypes.TYPES.get(Identifier.parse("questweft:furnace_lit")).create(51950, quest);
        lit.onCreated();
        test.assertTrue(lit.autoSubmitOnPlayerTick() == 5, "Provider sampling interval");
        lit.measure(data, level.getServer());
        test.assertTrue(data.getProgress(lit) == 0, "Cold furnace");
        furnace.setItem(0, new ItemStack(Items.RAW_IRON));
        furnace.setItem(1, new ItemStack(Items.COAL));
        long[] expected = {0, 123, 50, 7, 3, 500, 8000};
        for (int i = 0; i < expected.length; i++) {
            test.assertTrue(data.getProgress(tasks.get(i)) == expected[i],
                    "Incorrect evidence for " + tasks.get(i).key + " got " + data.getProgress(tasks.get(i)));
        }
        test.runAfterDelay(12, () -> {
            lit.measure(data, level.getServer());
            test.assertTrue(data.getProgress(lit) == 1, "Burning furnace");
            lit.deleteSelf();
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
