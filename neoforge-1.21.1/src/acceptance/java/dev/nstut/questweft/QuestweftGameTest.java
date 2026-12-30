package dev.nstut.questweft;

import dev.ftb.mods.ftbquests.quest.*;
import dev.nstut.questweft.api.ResourceEvents;
import dev.nstut.questweft.api.Processing;
import dev.ftb.mods.ftbquests.quest.task.TaskTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.neoforged.neoforge.gametest.*;

import java.util.UUID;

@GameTestHolder("questweft")
@PrefixGameTestTemplate(false)
public class QuestweftGameTest {
    // Test-only stock adapter. An alias advertises its real barrel as the physical owner.
    private static final java.util.Map<BarrelBlockEntity, BarrelBlockEntity> ALIASES = new java.util.IdentityHashMap<>();
    static {
        dev.nstut.questweft.api.StockIdentity.register(BarrelBlockEntity.class,
                (endpoint, view) -> ALIASES.getOrDefault(endpoint, endpoint));
    }

    private static void checkHostSave(GameTestHelper test) {
        try {
            var root = java.nio.file.Files.createTempDirectory("weft-host-save");
            var id = UUID.randomUUID();
            var player = new CompoundTag();
            player.putInt("XpTotal", 7);
            var data = new CompoundTag();
            data.put("Player", player);
            var level = new CompoundTag();
            level.put("Data", data);
            var local = root.resolve("level.dat");
            net.minecraft.nbt.NbtIo.writeCompressed(level, local);
            var remote = java.nio.file.Files.createDirectory(root.resolve("playerdata")).resolve(id + ".dat");
            player.putInt("XpTotal", 14);
            net.minecraft.nbt.NbtIo.writeCompressed(player, remote);
            test.assertTrue(HandIns.readPlayer(root, id, true).getInt("XpTotal") == 7, "Host used playerdata");
            test.assertTrue(HandIns.readPlayer(root, id, false).getInt("XpTotal") == 14, "Guest used level.dat");
            data.remove("Player");
            net.minecraft.nbt.NbtIo.writeCompressed(level, local);
            test.assertTrue(HandIns.readPlayer(root, id, true).isEmpty(), "Missing host proof fell back to guest");
            for (var path : java.util.List.of(remote, remote.getParent(), local, root)) java.nio.file.Files.delete(path);
            System.out.println("Questweft host 7 XP, guest 14 XP, missing host proof rejected");
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }

    @GameTest(template = "empty")
    public static void monitorBarrel(GameTestHelper test) {
        var level = test.getLevel();
        var pos = new BlockPos(1, 1, 1);
        test.setBlock(pos, Blocks.BARREL);
        var barrel = (BarrelBlockEntity) level.getBlockEntity(test.absolutePos(pos));
        var file = ServerQuestFile.INSTANCE;
        var quest = new Quest(10001, new Chapter(10002, file, new ChapterGroup(10003, file)));
        if (!net.neoforged.fml.ModList.get().isLoaded("questweft_refined_storage")) {
            String providerId = "questweft_refined_storage:disk_percent";
            var unavailable = dev.ftb.mods.ftbquests.quest.task.TaskType.createTask(10099, quest, providerId);
            test.assertTrue(unavailable instanceof UnavailableTask && unavailable.hideProgressNumbers()
                    && unavailable.autoSubmitOnPlayerTick() == 0, "Missing adapter must be inert");
            var original = new CompoundTag();
            original.putString("type", providerId);
            original.putString("custom", "opaque@filter");
            unavailable.readData(original, level.registryAccess());
            var rewritten = new CompoundTag();
            rewritten.putString("type", "questweft:unavailable");
            unavailable.writeData(rewritten, level.registryAccess());
            test.assertTrue(original.equals(rewritten), "Lost unknown adapter settings");
            test.assertTrue(UnavailableTask.fallback("other:missing") == null, "Intercepted foreign namespace");
        }
        if (Boolean.getBoolean("questweft.packTest")) {
            for (var id : java.util.List.of("questweft_create:milling", "questweft_mekanism:factory_processing",
                    "questweft_ae2:online", "questweft_refined_storage:online")) {
                var key = ResourceLocation.parse(id);
                var registered = TaskTypes.TYPES.get(key);
                test.assertTrue(registered != null, "Missing task " + key);
                var integrationTask = registered.createTask(10005, quest);
                test.assertTrue(integrationTask.getType() == registered, "Task type mismatch " + key);
            }
        }
        var type = TaskTypes.TYPES.get(ResourceLocation.parse("questweft:items"));
        var task = (MeasurementTask) type.createTask(10004, quest);
        CompoundTag config = new CompoundTag();
        config.putLong("threshold", 64);
        config.putString("filter", "minecraft:bread@north");
        task.readData(config, level.registryAccess());
        var data = new TeamData(UUID.randomUUID(), file);
        var other = new TeamData(UUID.randomUUID(), file);
        var bindings = Bindings.of(level.getServer());
        checkHostSave(test);
        var paused = new Observation.Reply(task.id, data.getTeamId(), Observation.Status.VALUE, 0, 39,
                Grace.pause(100, 60, true, 0, 39, 0, 0));
        test.assertTrue(paused.remaining(100) == 61 && paused.graceLeft(60) == 59, "Stale grace timer");
        if (Boolean.getBoolean("questweft.packTest")) {
            var disk = (MeasurementTask) TaskTypes.TYPES.get(ResourceLocation.parse("questweft_refined_storage:disk_percent"))
                    .createTask(10006, quest);
            var limits = new CompoundTag();
            limits.putString("comparison", "MAXIMUM");
            limits.putLong("threshold", 75);
            disk.readData(limits, level.registryAccess());
            test.assertTrue(!disk.showLowHint(90) && !disk.showLowHint(0), "Low stock hint for disk maximum");
            test.assertTrue(task.showLowHint(0) && !task.showLowHint(-1), "Zero and unknown mixed");
            System.out.println("Questweft maximum disk 90/75 no low hint, zero vs unknown, grace 61/59 passed");
        }
        test.assertTrue(bindings.unavailable(data.getTeamId(), task.selection, dev.nstut.questweft.api.Metrics.Failure.UNKNOWN) == Observation.Status.LINK,
                "Missing target diagnostic");
        var far = barrel.getBlockPos().offset(65536, 0, 65536);
        var chunks = level.getChunkSource();
        test.assertTrue(chunks.getChunkNow(far.getX() >> 4, far.getZ() >> 4) == null, "Expected distant chunk absent");
        var unloaded = new BarrelBlockEntity(far, Blocks.BARREL.defaultBlockState());
        unloaded.setLevel(level);
        test.assertTrue(bindings.bind(data.getTeamId(), unloaded), "Unable to prepare distant link");
        test.assertTrue(bindings.unavailable(data.getTeamId(), task.selection, dev.nstut.questweft.api.Metrics.Failure.UNKNOWN)
                == Observation.Status.UNLOADED, "Missing unloaded diagnostic");
        test.assertTrue(bindings.highlight(data.getTeamId(), 1, level, far) == null, "Unloaded highlight");
        test.assertTrue(chunks.getChunkNow(far.getX() >> 4, far.getZ() >> 4) == null, "Diagnostic loaded distant chunk");
        test.assertTrue(bindings.bind(data.getTeamId(), barrel), "Initial binding failed");
        test.assertTrue(barrel.getBlockPos().equals(bindings.highlight(data.getTeamId(), 1, level, barrel.getBlockPos()))
                && bindings.highlight(other.getTeamId(), 1, level, barrel.getBlockPos()) == null
                && bindings.highlight(data.getTeamId(), 2, level, barrel.getBlockPos()) == null
                && bindings.highlight(data.getTeamId(), 1, level, barrel.getBlockPos().east(40)) == null,
                "Highlight ownership, index or distance check failed");
        var mismatch = new Selection();
        mismatch.dimension = "minecraft:the_nether";
        test.assertTrue(bindings.add(data.getTeamId(), unloaded), "Secondary target missing");
        for (var scope : java.util.List.of(Selection.Scope.SINGLE, Selection.Scope.RADIUS)) {
            mismatch.scope = scope;
            test.assertTrue(bindings.targetStatus(data.getTeamId(), mismatch) == Observation.Status.DIMENSION,
                    "Primary dimension mismatch ignored for " + scope);
        }
        bindings.bind(data.getTeamId(), barrel);
        barrel.getPersistentData().putUUID("questweft:team", other.getTeamId());
        test.assertTrue(bindings.unavailable(data.getTeamId(), task.selection, dev.nstut.questweft.api.Metrics.Failure.UNKNOWN)
                == Observation.Status.DENIED, "Placement conflict was not denied");
        barrel.getPersistentData().remove("questweft:team");
        System.out.println("Questweft absent chunk stayed unloaded and conflicting ownership denied");
        test.assertTrue(bindings.unavailable(data.getTeamId(), task.selection, dev.nstut.questweft.api.Metrics.Failure.UNKNOWN) == Observation.Status.UNKNOWN,
                "Stale link diagnostic");
        test.assertTrue(!bindings.bind(other.getTeamId(), barrel), "Duplicate binding accepted");
        barrel.setItem(0, new ItemStack(Items.BREAD, 32));
        barrel.setItem(1, new ItemStack(Items.STONE, 64));
        task.measure(data, level.getServer());
        task.measure(data, level.getServer());
        task.measure(other, level.getServer());
        test.assertTrue(data.getProgress(task) == 32, "Incorrect filtered inventory or repeated credit");
        test.assertTrue(other.getProgress(task) == 0, "Progress escaped team");
        var instant = (MeasurementTask) type.createTask(91393, quest);
        var terms = new net.minecraft.nbt.CompoundTag();
        terms.putInt("sampling", 7);
        instant.readData(terms, level.registryAccess());
        var savedTerms = new net.minecraft.nbt.CompoundTag();
        instant.writeData(savedTerms, level.registryAccess());
        var copyInstant = (MeasurementTask) type.createTask(91394, quest);
        copyInstant.readData(savedTerms, level.registryAccess());
        test.assertTrue(copyInstant.autoSubmitOnPlayerTick() == 7, "Lost saved cadence");
        var wire = new net.minecraft.network.RegistryFriendlyByteBuf(io.netty.buffer.Unpooled.buffer(), level.registryAccess());
        try {
            instant.writeNetData(wire);
            wire.writeInt(42);
            copyInstant.readNetData(wire);
            test.assertTrue(copyInstant.autoSubmitOnPlayerTick() == 7 && wire.readInt() == 42, "Cadence frame");
        } finally { wire.release(); }
        terms.putInt("duration", 60);
        instant.readData(terms, level.registryAccess());
        test.assertTrue(instant.autoSubmitOnPlayerTick() == 1, "Timed task skipped a sample");
        instant.readData(new net.minecraft.nbt.CompoundTag(), level.registryAccess());
        test.assertTrue(instant.autoSubmitOnPlayerTick() == 20, "Legacy default lost");
        System.out.println("Questweft cadence saved=7 synced=7 timed=1 legacy=20");
        var aliasPos = pos.east();
        test.setBlock(aliasPos, Blocks.BARREL);
        var alias = (BarrelBlockEntity) level.getBlockEntity(test.absolutePos(aliasPos));
        alias.setItem(0, new ItemStack(Items.BREAD, 32));
        ALIASES.put(alias, barrel);
        try {
            var aliases = (MeasurementTask) type.createTask(10008, quest);
            config.putString("scope", "LINKED");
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
            if (!TaskTypes.TYPES.containsKey(ResourceLocation.parse("questweft:external_targets"))) {
                var unavailable = UnavailableTask.fallback("questweft:external_targets").createTask(91397, quest);
                var definition = new CompoundTag();
                definition.putString("type", "questweft:external_targets");
                definition.putString("scope", "LINKED");
                unavailable.readData(definition, level.registryAccess());
                var encoded = new CompoundTag();
                unavailable.writeData(encoded, level.registryAccess());
                test.assertTrue(unavailable instanceof UnavailableTask && encoded.toString().contains("LINKED")
                        && encoded.toString().contains("questweft:external_targets"), "Missing storage adapter erased goal");
            }
            var syntaxKey = ResourceLocation.parse("questweft:test_runtime_text");
            if (!TaskTypes.TYPES.containsKey(syntaxKey)) {
                dev.nstut.questweft.api.Metrics.registerCondition(syntaxKey.toString(), "minecraft:item/bread",
                        endpoint -> endpoint, (entity, raw) -> true,
                        new dev.nstut.questweft.api.EditorRules.Rule(dev.nstut.questweft.api.EditorRules.Kind.TEXT,
                                false, false, "bad_text", id -> false));
                dev.nstut.questweft.api.EditorRules.textSyntax(syntaxKey.toString(), "ore@1"::equals);
            }
            var syntaxTask = (MeasurementTask) TaskTypes.TYPES.get(syntaxKey).createTask(91396, quest);
            var draft = new net.minecraft.nbt.CompoundTag();
            draft.putString("filter", "ore@2");
            syntaxTask.readData(draft, level.registryAccess());
            syntaxTask.measure(data, level.getServer());
            test.assertTrue(data.getProgress(syntaxTask) == 0, "Imported text bypassed provider rule");
            draft.putString("filter", "ore@1");
            syntaxTask.readData(draft, level.registryAccess());
            syntaxTask.measure(data, level.getServer());
            test.assertTrue(data.getProgress(syntaxTask) == 1, "Valid text rejected");
            var physicalKey = ResourceLocation.parse("questweft:test_physical_identity");
            if (!TaskTypes.TYPES.containsKey(physicalKey))
                dev.nstut.questweft.api.Metrics.register(physicalKey.toString(), "minecraft:item/bread",
                        (endpoint, ignored) -> 32, endpoint -> {
                            if (!(endpoint instanceof BarrelBlockEntity b)) return null;
                            var canonical = ALIASES.getOrDefault(b, b);
                            return dev.nstut.questweft.api.Metrics.allowedBacking(endpoint, canonical) ? canonical : null;
                        });
            var physicalTask = (MeasurementTask) TaskTypes.TYPES.get(physicalKey).createTask(91395, quest);
            physicalTask.readData(config, level.registryAccess());
            physicalTask.measure(data, level.getServer());
            test.assertTrue(data.getProgress(physicalTask) == 32, "Authorized identity skipped or doubled");
            var mounted = new MeasurementTask(91391, quest, ResourceLocation.parse("questweft:external_targets"), mounts);
            mounted.readData(config, level.registryAccess());
            mounted.measure(data, level.getServer());
            test.assertTrue(data.getProgress(mounted) == 32, "Repeated external mount doubled stock");
            var invalid = new MeasurementTask(91392, quest, ResourceLocation.parse("questweft:external_targets"),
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
        test.runAfterDelay(3, () -> {
            test.assertTrue(!bindings.hasSamples(data.getTeamId()), "Idle task retained after polling stopped");
            barrel.clearContent();
            task.measure(data, level.getServer());
            test.assertTrue(data.getProgress(task) == 0, "Stale inventory");
        });
        // Register the entire timeline up front. GameTest iterates its scheduled callbacks in place.
        var streak = (MeasurementTask) type.createTask(10009, quest);
        var goal = new CompoundTag();
        goal.putLong("threshold", 1);
        goal.putInt("duration", 100);
        goal.putInt("grace", 60);
        streak.readData(goal, level.registryAccess());
        for (int i = 1; i <= 41; i++) {
            int step = i;
            test.runAfterDelay(3 + step, () -> {
                if (step == 1 || step == 41) barrel.setItem(0, new ItemStack(Items.BREAD));
                if (step == 40) barrel.clearContent();
                streak.measure(data, level.getServer());
                if (step == 40) test.assertTrue(data.getProgress(streak) == 20, "Expected throttled FTB value");
                if (step == 41) {
                    test.assertTrue(data.getProgress(streak) == 40, "Grace lost or credited a missing tick");
                    System.out.println("Questweft 39 good samples, one measured miss, resumed at 40");
                    bindings.bind(data.getTeamId(), null);
                    test.succeed();
                }
            });
        }
    }

    @GameTest(template = "empty")
    public static void sequentialProcessing(GameTestHelper test) {
        var level = test.getLevel();
        var pos = new BlockPos(1, 1, 1);
        test.setBlock(pos, Blocks.BARREL);
        var machine = level.getBlockEntity(test.absolutePos(pos));
        var file = ServerQuestFile.INSTANCE;
        var quest = new Quest(31001, new Chapter(31002, file, new ChapterGroup(31003, file)));
        CompoundTag config = new CompoundTag();
        config.putBoolean("require_sequential_tasks", true);
        quest.readData(config, level.registryAccess());
        var key = ResourceLocation.parse("questweft:test_operation");
        if (!TaskTypes.TYPES.containsKey(key)) {
            dev.nstut.questweft.api.Processing.register(key.toString(), "minecraft:item/bread");
        }
        var first = TaskTypes.TYPES.get(key).createTask(31004, quest);
        var secondKey = ResourceLocation.parse("questweft:item_production");
        var second = TaskTypes.TYPES.get(secondKey).createTask(31005, quest);
        first.onCreated();
        second.onCreated();
        var contractQuest = new Quest(31006, quest.getChapter());
        contractQuest.onCreated();
        var contract = TaskTypes.TYPES.get(key).createTask(31007, contractQuest);
        CompoundTag settings = new CompoundTag();
        settings.putLong("count", 2);
        settings.putInt("batches", 2);
        settings.putInt("window", 20);
        settings.putString("output", "minecraft:bread");
        contract.readData(settings, level.registryAccess());
        CompoundTag saved = new CompoundTag();
        contract.writeData(saved, level.registryAccess());
        contract.readData(saved, level.registryAccess());
        test.assertTrue(contract.getMaxProgress() == 4 && saved.getInt("window") == 20, "Contract settings lost");
        contract.onCreated();
        var compound = (CompoundTask) TaskTypes.TYPES.get(ResourceLocation.parse("questweft:compound"))
                .createTask(31008, contractQuest);
        CompoundTag members = new CompoundTag();
        members.putString("members", "791c 791d");
        compound.readData(members, level.registryAccess());
        compound.onCreated();
        var data = file.getOrCreateTeamData(UUID.randomUUID());
        var state = Bindings.of(level.getServer());
        test.assertTrue(state.bind(data.getTeamId(), machine), "Binding failed");
        try {
            Object operation = new Object();
            var input = new ItemStack(Items.WHEAT);
            var output = new ItemStack(Items.BREAD);
            ProcessingTask.record(machine, key, operation, null, input, output);
            test.assertTrue(data.isCompleted(first) && !data.isCompleted(second), "One event advanced both tasks");
            ProcessingTask.record(machine, key, operation, null, input, output);
            ResourceEvents.produced(machine, operation, null, input, output);
            test.assertTrue(data.getProgress(second) == 0, "Same operation advanced a dependent task under a second event type");
            compound.evaluate(data);
            test.assertTrue(data.getProgress(compound) == 1, "Incorrect AND partial progress");
            ProcessingTask.record(machine, key, new Object(), null, input, output);
            Processing.record(machine, secondKey.toString(), new Object(), null, input, output);
            test.assertTrue(data.getProgress(second) == 0, "Generic event forged production");
            ResourceEvents.produced(machine, new Object(), null, input, output);
            test.assertTrue(data.isCompleted(second), "Independent second completion ignored");
            System.out.println("Questweft cross-type sequence guard passed");
            compound.evaluate(data);
            test.assertTrue(data.isCompleted(compound), "Compound did not complete");
            test.assertTrue(data.getProgress(contract) == 2, "Incorrect rolling event count");
            state.bind(data.getTeamId(), null);
            var detached = ((ProcessingTask) contract).observation(data, level.getServer(), 1);
            test.assertTrue(detached.status() == Observation.Status.LINK && detached.value() == 2,
                    "Missing target erased genuine rolling output");
            test.assertTrue(state.bind(data.getTeamId(), machine), "Rebind failed");
            var repaired = ((ProcessingTask) contract).observation(data, level.getServer(), 2);
            test.assertTrue(repaired.status() == Observation.Status.VALUE && repaired.value() == 2,
                    "Repaired target retained stale diagnosis");
            System.out.println("Questweft unlinked and restored target preserved rolling output of two");
            var restored = new TeamData(data.getTeamId(), file);
            // Exercise the actual world save separately from the FTB team snapshot.
            long now = level.getServer().overworld().getGameTime();
            String order = "questweft/test/rolling";
            long prior = state.windows.update(order, now, Window.LIMIT, 3, 1, false);
            var marker = level.getServer().getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT)
                    .resolve("questweft-rolling-test-v1");
            long written;
            try {
                written = java.nio.file.Files.exists(marker) ? Long.parseLong(java.nio.file.Files.readString(marker)) : -1;
            } catch (java.io.IOException failure) {
                throw new java.io.UncheckedIOException(failure);
            }
            if (written >= 0 && written <= now && now - written < Window.LIMIT) {
                test.assertTrue(prior == 1, "Previous world save lost rolling history");
                test.assertTrue(state.windows.update(order, now, Window.LIMIT, 3, 1, true) == 2,
                        "Rolling order did not resume");
                System.out.println("Questweft cross-process rolling history restored");
            } else {
                test.assertTrue(prior == 0, "Unexpected rolling credit after expiry or rollback");
            }
            test.assertTrue(state.windows.update(order, now, Window.LIMIT, 3, 0, true) == 1,
                    "Rolling order reset failed");
            try {
                java.nio.file.Files.writeString(marker, Long.toString(now));
            } catch (java.io.IOException failure) {
                throw new java.io.UncheckedIOException(failure);
            }
            var path = java.nio.file.Path.of(".", "questweft-team-fixture-v1.snbt");
            if (java.nio.file.Files.exists(path)) {
                restored.deserializeNBT(dev.ftb.mods.ftblibrary.snbt.SNBT.read(path));
                test.assertTrue(restored.getProgress(contract) == 2 && restored.isCompleted(compound),
                        "Previous process snapshot lost progress");
                System.out.println("Questweft cross-process team snapshot restored");
            }
            test.assertTrue(dev.ftb.mods.ftblibrary.snbt.SNBT.write(path, data.serializeNBT()), "Team snapshot write failed");
            restored.deserializeNBT(dev.ftb.mods.ftblibrary.snbt.SNBT.read(path));
            var packet = new net.minecraft.network.RegistryFriendlyByteBuf(io.netty.buffer.Unpooled.buffer(), level.registryAccess());
            try {
                contract.writeNetData(packet);
                var copy = TaskTypes.TYPES.get(key).createTask(31009, contractQuest);
                copy.readNetData(packet);
                var copied = new CompoundTag();
                copy.writeData(copied, level.registryAccess());
                test.assertTrue(copy.getMaxProgress() == 4 && copied.getInt("window") == 20
                        && "minecraft:bread".equals(copied.getString("output")) && !packet.isReadable(),
                        "Network task settings did not round trip");
            } finally {
                packet.release();
            }
            test.assertTrue(restored.getProgress(contract) == 2 && restored.isCompleted(compound), "Team save lost progress");
            data.setProgress(contract, 0);
            ProcessingTask.record(machine, key, new Object(), null, input, output);
            test.assertTrue(data.getProgress(contract) == 1, "Old events survived reset");
            ProcessingTask.record(machine, key, new Object(), null, input, new ItemStack(Items.STONE));
            test.assertTrue(data.getProgress(contract) == 1, "Wrong output credited");
            for (int i = 0; i < 3; i++) ProcessingTask.record(machine, key, new Object(), null, input, output);
            test.assertTrue(data.isCompleted(contract), "Contract did not complete");
            test.assertTrue(restored.getProgress(contract) == 2, "Snapshot mutated with live team");
        } finally {
            state.bind(data.getTeamId(), null);
            compound.deleteSelf();
            contract.deleteSelf();
            contractQuest.deleteSelf();
            second.deleteSelf();
            first.deleteSelf();
        }
        test.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 320)
    public static void furnaceProduction(GameTestHelper test) {
        var level = test.getLevel();
        var pos = new BlockPos(1, 1, 1);
        test.setBlock(pos, Blocks.FURNACE);
        var furnace = (net.minecraft.world.level.block.entity.FurnaceBlockEntity)
                level.getBlockEntity(test.absolutePos(pos));
        var file = ServerQuestFile.INSTANCE;
        var quest = new Quest(51001, new Chapter(51002, file, new ChapterGroup(51003, file)));
        var data = file.getOrCreateTeamData(UUID.randomUUID());
        var state = Bindings.of(level.getServer());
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
            var key = ResourceLocation.parse("questweft:" + kind);
            var task = (ProcessingTask) TaskTypes.TYPES.get(key).createTask(51004 + tasks.size(), quest);
            CompoundTag config = new CompoundTag();
            config.putLong("count", 9000);
            if (kind.equals("item_throughput") || kind.equals("chain_production")) config.putString("scope", "LINKED");
            if (kind.equals("item_production")) {
                config.putString("input", "minecraft:raw_iron");
                config.putString("output", "minecraft:iron_ingot");
            }
            if (kind.equals("fluid_production")) config.putString("output", "minecraft:water");
            if (kind.equals("item_production")) {
                config.putInt("window", 600);
                config.putInt("sustain", 200);
                task.readData(config, level.registryAccess());
                test.assertTrue(task.formatMaxProgress().equals("0:10") && task.formatProgress(null, 1).equals("0:00")
                        && task.formatProgress(null, 201).equals("0:10"), "Sustained time must exclude the initial marker");
                config.putInt("sustain", 33);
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
                var config = new CompoundTag();
                config.putString("dependency_requirement", requirement);
                next.readData(config, level.registryAccess());
            }
            next.addDependency(prep);
            next.onCreated();
            independent.onCreated();
            String deliveryId = "questweft:test_delivery";
            String jobId = "questweft:test_job";
            var deliveryKey = ResourceLocation.parse(deliveryId);
            var jobKey = ResourceLocation.parse(jobId);
            if (!TaskTypes.TYPES.containsKey(deliveryKey)) Processing.registerOutput(deliveryId, "minecraft:item/bread", false);
            if (!TaskTypes.TYPES.containsKey(jobKey)) Processing.registerOutput(jobId, "minecraft:item/bread", false, true);
            var delivery = TaskTypes.TYPES.get(deliveryKey).createTask(base + 3, prep);
            var gatedJob = TaskTypes.TYPES.get(jobKey).createTask(base + 4, next);
            var openJob = TaskTypes.TYPES.get(jobKey).createTask(base + 5, independent);
            if (started) {
                var partial = new CompoundTag();
                partial.putLong("count", 500L);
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
            var type = ResourceLocation.parse(id);
            if (!TaskTypes.TYPES.containsKey(type)) Processing.registerOutput(id, "minecraft:item/bucket", mode != 0, mode == 2);
            var metric = (ProcessingTask) TaskTypes.TYPES.get(type).createTask(51910 + mode, quest);
            var filter = new CompoundTag();
            filter.putString("output", mode == 0 ? "minecraft:bread" : "minecraft:water");
            filter.putLong("count", 1000L);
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
        var production = TaskTypes.TYPES.get(ResourceLocation.parse("questweft:item_production"));
        for (String result : java.util.List.of("", "minecraft:apple", "minecraft:stick")) {
            var batch = (ProcessingTask) production.createTask(51920 + tasks.size(), quest);
            var config = new CompoundTag();
            config.putLong("count", 1000);
            config.putString("output", result);
            config.putString("input", "minecraft:oak_log");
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
        var sawKey = ResourceLocation.parse(saw);
        if (!TaskTypes.TYPES.containsKey(sawKey)) Processing.register(saw, "minecraft:item/stick");
        var operationGoal = (ProcessingTask) TaskTypes.TYPES.get(sawKey).createTask(91808, quest);
        var conditions = new CompoundTag();
        conditions.putLong("count", 50L);
        conditions.putInt("window", 200);
        conditions.putString("input", "minecraft:oak_log");
        conditions.putString("output", "minecraft:apple");
        operationGoal.readData(conditions, level.registryAccess());
        operationGoal.onCreated();
        tasks.add(operationGoal);
        for (int repeat = 0; repeat < 2; repeat++)
            Processing.recordRecipeBatch(furnace, saw, recipeToken, null, consumed, actual);
        test.assertTrue(data.getProgress(operationGoal) == 1, "Secondary operation double counted");
        Processing.recordRecipeBatch(furnace, saw, new Object(), null, consumed, actual);
        test.assertTrue(data.getProgress(operationGoal) == 2, "Second operation dropped");
        conditions.putString("output", "minecraft:stick");
        operationGoal.readData(conditions, level.registryAccess());
        Processing.recordRecipeBatch(furnace, saw, new Object(), null, consumed, actual);
        test.assertTrue(data.getProgress(operationGoal) == 1, "Old window carried into edited filter");
        data.setProgress(operationGoal, 0);
        Processing.recordRecipeBatch(furnace, saw, new Object(), null, consumed, actual);
        test.assertTrue(data.getProgress(operationGoal) == 1, "Reset retained window events");
        System.out.println("Questweft saw secondary operations=2 edited=1 reset=1");
        Processing.recordRecipeBatch(furnace, saw, new Object(), null, java.util.List.of(), actual);
        test.assertTrue(data.getProgress(operationGoal) == 1, "Fluid-only input satisfied an item filter");
        conditions.putString("input", "");
        operationGoal.readData(conditions, level.registryAccess());
        data.setProgress(operationGoal, 0);
        Processing.recordRecipeBatch(furnace, saw, new Object(), null, java.util.List.of(), actual);
        test.assertTrue(data.getProgress(operationGoal) == 1, "Lost secondary result of fluid-only input");
        String orderId = "questweft:test_surrender";
        var orderKey = ResourceLocation.parse(orderId);
        if (!TaskTypes.TYPES.containsKey(orderKey)) Processing.registerSurrender(orderId, "minecraft:item/bread");
        var order = TaskTypes.TYPES.get(orderKey).createTask(51101, quest);
        var rival = TaskTypes.TYPES.get(orderKey).createTask(51102, quest);
        var payment = new CompoundTag();
        payment.putLong("count", 5L);
        payment.putString("output", "minecraft:bread");
        order.readData(payment, level.registryAccess());
        rival.readData(payment, level.registryAccess());
        order.onCreated();
        rival.onCreated();
        tasks.add((ProcessingTask) order);
        tasks.add((ProcessingTask) rival);
        var bread = new ItemStack(Items.BREAD, 3);
        java.util.function.BooleanSupplier reject = () -> { throw new AssertionError("Unsafe consumption"); };
        test.assertTrue(!Processing.surrender(furnace, orderId, new Object(), bread, reject), "Ambiguous order");
        payment.putString("output", "minecraft:stone");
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
        if (dev.nstut.questweft.api.EditorRules.forMetric(ResourceLocation.parse(textKey)).optional()) {
            dev.nstut.questweft.api.EditorRules.register(textKey, dev.nstut.questweft.api.EditorRules.Kind.TEXT,
                    false, false, "invalid", id -> false);
            dev.nstut.questweft.api.EditorRules.textSyntax(textKey, value -> value.equals("ore@1"));
        }
        var syntax = dev.nstut.questweft.api.EditorRules.forMetric(ResourceLocation.parse(textKey));
        test.assertTrue(syntax.problem("ore@1").isEmpty() && !syntax.problem("").isEmpty()
                && !syntax.problem("ore@2").isEmpty()
                && dev.nstut.questweft.api.EditorRules.forMetric(ResourceLocation.parse("another:custom")).problem("opaque@3").isEmpty(),
                "Text syntax leaked between providers");
        String customKey = "questweft:component_fixture";
        var componentRule = dev.nstut.questweft.api.EditorRules.forMetric(ResourceLocation.parse(customKey));
        if (componentRule.kind() == dev.nstut.questweft.api.EditorRules.Kind.TEXT) {
            dev.nstut.questweft.api.EditorRules.register(customKey,
                    dev.nstut.questweft.api.EditorRules.Kind.ITEM, false, false, "bad", id -> id.getPath().equals("bread"));
            dev.nstut.questweft.api.EditorRules.itemComponents(customKey, raw -> raw.endsWith("[name=@sample]"));
            componentRule = dev.nstut.questweft.api.EditorRules.forMetric(ResourceLocation.parse(customKey));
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
        var lit = (MeasurementTask) TaskTypes.TYPES.get(ResourceLocation.parse("questweft:furnace_lit")).createTask(51950, quest);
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
            } finally {
                state.bind(data.getTeamId(), null);
                for (var task : tasks) task.deleteSelf();

            }
            test.succeed();
        });
    }

    @GameTest(template = "empty", timeoutTicks = 320)
    public static void sharedFactory(GameTestHelper test) {
        var level = test.getLevel();
        var base = test.absolutePos(BlockPos.ZERO);
        var file = ServerQuestFile.INSTANCE;
        var quest = new Quest(53001, new Chapter(53002, file, new ChapterGroup(53003, file)));
        var data = file.getOrCreateTeamData(UUID.randomUUID());
        var state = Bindings.of(level.getServer());
        var placed = new java.util.ArrayList<BlockPos>();
        var subscribers = new java.util.ArrayList<MeasurementTask>();
        int[] reads = {0};
        Runnable cleanup = () -> {
            state.bind(data.getTeamId(), null);
            for (var task : subscribers) task.deleteSelf();
            for (var pos : placed) level.removeBlock(pos, false);
        };
        try {
            for (int i = 0; i < 256; i++) {
                var pos = new BlockPos((base.getX() & ~15) + i % 16, 112, (base.getZ() & ~15) + i / 16);
                test.assertTrue(level.hasChunkAt(pos) && level.isEmptyBlock(pos), "Expected empty loaded factory space");
                level.setBlockAndUpdate(pos, Blocks.BARREL.defaultBlockState());
                placed.add(pos);
                var barrel = (BarrelBlockEntity) level.getBlockEntity(pos);
                barrel.setItem(0, new ItemStack(Items.BREAD, 2));
                test.assertTrue(state.add(data.getTeamId(), barrel), "Factory link " + i);
            }
            var config = new CompoundTag();
            config.putString("scope", "LINKED");
            config.putLong("threshold", 600);
            for (int i = 0; i < 32; i++) {
                var task = new MeasurementTask(53004 + i, quest, ResourceLocation.parse("questweft:items"), (be, filter) -> {
                    reads[0]++;
                    return ((BarrelBlockEntity) be).getItem(0).getCount();
                });
                task.readData(config, level.registryAccess());
                task.onCreated();
                subscribers.add(task);
            }
            test.onEachTick(new Runnable() {
                int round;
                long total, worst;
                @Override public void run() {
                    if (round >= 100) return;
                    boolean passed = false;
                    try {
                        int extra = round % 2;
                        var first = (BarrelBlockEntity) level.getBlockEntity(placed.get(0));
                        first.setItem(0, new ItemStack(Items.BREAD, 2 + extra));
                        long start = System.nanoTime();
                        for (var task : subscribers) {
                            task.measure(data, level.getServer());
                            task.measure(data, level.getServer());
                            test.assertTrue(data.getProgress(task) == 512 + extra, "Incorrect aggregate " + data.getProgress(task));
                        }
                        long elapsed = System.nanoTime() - start;
                        if (round == 99) {
                            var check = subscribers.getLast();
                            check.selection.aggregation = Selection.Aggregate.HIGHEST;
                            check.measure(data, level.getServer());
                            test.assertTrue(data.getProgress(check) == 3, "Mixed sum and maximum snapshots");
                            level.removeBlock(placed.getFirst(), false);
                            var afterRemoval = new MeasurementTask(53040, quest, ResourceLocation.parse("questweft:items"),
                                    (be, filter) -> { throw new AssertionError("Repeated probe"); });
                            afterRemoval.readData(config, level.registryAccess());
                            afterRemoval.onCreated();
                            subscribers.add(afterRemoval);
                            afterRemoval.measure(data, level.getServer());
                            test.assertTrue(data.getProgress(afterRemoval) == 0, "Partial linked stock after removal");
                            test.assertTrue(state.release(level.dimension(), placed.getFirst()), "Missing link");
                            afterRemoval.measure(data, level.getServer());
                            test.assertTrue(data.getProgress(afterRemoval) == 510, "Explicit unlink did not refresh totals");
                            System.out.println("Questweft linked removal and explicit unlink passed");
                        }
                        total += elapsed;
                        worst = Math.max(worst, elapsed);
                        test.assertTrue(reads[0] == 256 * ++round, "Incorrect probe count " + reads[0]);
                        passed = true;
                    } finally {
                        if (!passed || round == 100) cleanup.run();
                    }
                    if (round == 100) {
                        System.out.println("Questweft factory 256 barrels, 32 tasks twice per tick for 100 ticks, "
                                + reads[0] + " reads, mean ns " + total / round + ", max ns " + worst);
                        test.succeed();
                    }
                }
            });
        } catch (RuntimeException | Error error) {
            cleanup.run();
            throw error;
        }
    }
}
