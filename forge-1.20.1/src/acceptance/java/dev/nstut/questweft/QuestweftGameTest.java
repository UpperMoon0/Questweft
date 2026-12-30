package dev.nstut.questweft;

import dev.ftb.mods.ftbquests.quest.*;
import dev.nstut.questweft.api.ResourceEvents;
import dev.nstut.questweft.api.Processing;
import dev.nstut.questweft.api.EditorRules;
import dev.ftb.mods.ftbquests.quest.task.TaskTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraftforge.gametest.*;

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
            net.minecraft.nbt.NbtIo.writeCompressed(level, local.toFile());
            var remote = java.nio.file.Files.createDirectory(root.resolve("playerdata")).resolve(id + ".dat");
            player.putInt("XpTotal", 14);
            net.minecraft.nbt.NbtIo.writeCompressed(player, remote.toFile());
            test.assertTrue(HandIns.readPlayer(root, id, true).getInt("XpTotal") == 7, "Host used playerdata");
            test.assertTrue(HandIns.readPlayer(root, id, false).getInt("XpTotal") == 14, "Guest used level.dat");
            data.remove("Player");
            net.minecraft.nbt.NbtIo.writeCompressed(level, local.toFile());
            test.assertTrue(HandIns.readPlayer(root, id, true).isEmpty(), "Missing host proof fell back to guest");
            for (var path : java.util.List.of(remote, remote.getParent(), local, root)) java.nio.file.Files.delete(path);
            System.out.println("Questweft host 7 XP, guest 14 XP, missing host proof rejected");
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }

    @GameTest(template = "empty")
    public static void monitorBarrel(GameTestHelper test) {
        if (net.minecraftforge.fml.ModList.get().isLoaded("ftbchunks")) ClaimTransitions.run(test);
        var level = test.getLevel();
        var pos = new BlockPos(1, 1, 1);
        test.setBlock(pos, Blocks.BARREL);
        var barrel = (BarrelBlockEntity) level.getBlockEntity(test.absolutePos(pos));
        var file = ServerQuestFile.INSTANCE;
        var quest = new Quest(10001, new Chapter(10002, file, new ChapterGroup(10003, file)));
        var type = TaskTypes.TYPES.get(ResourceLocation.parse("questweft:items"));
        var task = (MeasurementTask) type.createTask(10004, quest);
        CompoundTag config = new CompoundTag();
        config.putLong("threshold", 64);
        config.putString("filter", "minecraft:bread@north");
        task.readData(config);
        var data = new TeamData(UUID.randomUUID(), file);
        var other = new TeamData(UUID.randomUUID(), file);
        var bindings = Bindings.of(level.getServer());
        var stockKey = ResourceLocation.parse("questweft:items");
        var stockRule = EditorRules.forMetric(stockKey);
        test.assertTrue(stockRule.problem("minecraft:bread@north").isEmpty()
                && stockRule.problem("minecraft:bread@sideways").equals("questweft.editor.face")
                && stockRule.problem("minecraft:air").equals("questweft.editor.item")
                && stockRule.problem("absent_mod:no_item").equals("questweft.editor.missing_resource"),
                "Invalid stock editor targets accepted or valid target rejected");
        test.assertTrue(EditorRules.forMetric(ResourceLocation.parse("questweft:energy"))
                .problem("minecraft:bread").equals("questweft.editor.empty"), "Energy accepted an item");
        test.assertTrue(EditorRules.forMetric(ResourceLocation.parse("questweft:fluid"))
                .problem("minecraft:water@up").isEmpty(), "Valid fluid rejected");
        checkHostSave(test);
        var paused = new Observation.Reply(task.id, data.getTeamId(), Observation.Status.VALUE, 0, 39,
                Grace.pause(100, 60, true, 0, 39, 0, 0));
        test.assertTrue(paused.remaining(100) == 61 && paused.graceLeft(60) == 59, "Stale grace timer");
        if (Boolean.getBoolean("questweft.packTest")) {
            var disk = (MeasurementTask) TaskTypes.TYPES.get(ResourceLocation.parse("questweft_refined_storage:disk_percent"))
                    .createTask(10010, quest);
            var limits = new CompoundTag();
            limits.putString("comparison", "MAXIMUM");
            limits.putLong("threshold", 75);
            disk.readData(limits);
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
        test.assertTrue(chunks.getChunkNow(far.getX() >> 4, far.getZ() >> 4) == null, "Diagnostic loaded distant chunk");
        test.assertTrue(bindings.bind(data.getTeamId(), barrel), "Initial binding failed");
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
        if (net.minecraftforge.fml.ModList.get().isLoaded("weftworkshop")) {
            var key = ResourceLocation.parse("weftworkshop:occupied");
            var extension = (MeasurementTask) TaskTypes.TYPES.get(key).createTask(10099, quest);
            var terms = new CompoundTag();
            terms.putLong("threshold", 2);
            extension.readData(terms);
            extension.measure(data, level.getServer());
            extension.measure(other, level.getServer());
            test.assertTrue(data.getProgress(extension) == 1 && other.getProgress(extension) == 0
                    && dev.nstut.questweft.api.Metrics.presentation(key).interval() == 10,
                    "Independent provider failed");
            System.out.println("Questweft independent workshop jar occupied barrel owner 1 rival 0 interval 10");
        }
        var sync = new net.minecraft.network.FriendlyByteBuf(io.netty.buffer.Unpooled.buffer());
        try {
            data.write(sync, true);
            other.write(sync, false);
            var mine = new TeamData(data.getTeamId(), file);
            var theirs = new TeamData(other.getTeamId(), file);
            mine.read(sync, true);
            theirs.read(sync, false);
            test.assertTrue(mine.getProgress(task) == 32 && theirs.getProgress(task) == 0 && !sync.isReadable(),
                    "Team synchronization mixed progress");
        } finally {
            sync.release();
        }
        var secondPos = pos.above();
        test.setBlock(secondPos, Blocks.BARREL);
        var second = (BarrelBlockEntity) level.getBlockEntity(test.absolutePos(secondPos));
        second.setItem(0, new ItemStack(Items.BREAD, 4));
        test.assertTrue(bindings.add(data.getTeamId(), second), "Second binding");
        var linked = (MeasurementTask) type.createTask(10006, quest);
        var after = (MeasurementTask) type.createTask(10007, quest);
        config.putString("scope", "LINKED");
        linked.readData(config);
        after.readData(config);
        linked.measure(data, level.getServer());
        test.assertTrue(data.getProgress(linked) == 36, "Missing linked stock");
        // Two monitors each expose a private unit and the same four shared units.
        var shared = ResourceLocation.parse("fixture:shared_parts");
        if (!TaskTypes.TYPES.containsKey(shared)) {
            dev.nstut.questweft.api.Metrics.register(shared.toString(), "minecraft:item/bread",
                    (dev.nstut.questweft.api.Metrics.MultiProbe) (entity, filter, parts) ->
                            (parts.add(entity.getBlockPos()) ? 1 : 0) + (parts.add("common") ? 4 : 0));
            EditorRules.itemFilter(shared.toString(), true, "invalid", "minecraft:bread{note:'a@b'}"::equals);
        }
        var rule = EditorRules.forMetric(shared);
        test.assertTrue(rule.kind() == EditorRules.Kind.ITEM && rule.problem("minecraft:bread{note:'a@b'}").isEmpty()
                && rule.problem("minecraft:bread@north").equals("questweft.editor.unsided")
                && rule.problem("minecraft:stone").equals("invalid"), "Provider filter parser");
        for (var method : java.util.List.of("SUM", "HIGHEST", "LOWEST")) {
            var target = (MeasurementTask) TaskTypes.TYPES.get(shared).createTask(10150 + Selection.Aggregate.valueOf(method).ordinal(), quest);
            var terms = new CompoundTag();
            terms.putLong("threshold", 10);
            terms.putString("scope", "LINKED");
            terms.putString("aggregation", method);
            target.readData(terms);
            target.measure(data, level.getServer());
            target.measure(other, level.getServer());
            test.assertTrue(data.getProgress(target) == (method.equals("SUM") ? 6 : 5) && other.getProgress(target) == 0,
                    "Shared physical parts in " + method);
        }
        System.out.println("Questweft linked shared parts sum 6 high 5 low 5 rival 0 and item filter syntax passed");
        level.removeBlock(second.getBlockPos(), false);
        after.measure(data, level.getServer());
        test.assertTrue(data.getProgress(after) == 0, "Partial linked stock after removal");
        test.assertTrue(bindings.release(level.dimension(), second.getBlockPos()), "Missing link");
        after.measure(data, level.getServer());
        test.assertTrue(data.getProgress(after) == 32, "Explicit unlink did not refresh totals");
        System.out.println("Questweft linked removal and explicit unlink passed");
        var aliasPos = pos.east();
        test.setBlock(aliasPos, Blocks.BARREL);
        var alias = (BarrelBlockEntity) level.getBlockEntity(test.absolutePos(aliasPos));
        alias.setItem(0, new ItemStack(Items.BREAD, 32));
        ALIASES.put(alias, barrel);
        try {
            var aliases = (MeasurementTask) type.createTask(10008, quest);
            config.putString("scope", "LINKED");
            aliases.readData(config);
            test.assertTrue(bindings.add(data.getTeamId(), alias), "Link alias");
            aliases.measure(data, level.getServer());
            test.assertTrue(data.getProgress(aliases) == 32, "Alias doubled the same stock");
            test.assertTrue(bindings.release(level.dimension(), alias.getBlockPos()), "Unlink alias");
            test.assertTrue(bindings.bind(other.getTeamId(), alias), "Link rival alias");
            aliases.measure(other, level.getServer());
            test.assertTrue(other.getProgress(aliases) == 0, "Alias exposed another team's inventory");
            test.assertTrue(bindings.targetStatus(other.getTeamId(), aliases.selection) == Observation.Status.VALUE,
                    "The rival owns the proxy itself");
            test.assertTrue(bindings.backingStatus(other.getTeamId(), barrel) == Observation.Status.DENIED,
                    "The rival must not inspect the physical inventory");
            test.assertTrue(bindings.backingStatus(data.getTeamId(), barrel) == Observation.Status.VALUE,
                    "The physical owner lost access");
            System.out.println("Questweft alias deduplication, authorized proxy and denied backing passed");
        } finally {
            ALIASES.remove(alias);
            bindings.release(level.dimension(), alias.getBlockPos());
            level.removeBlock(alias.getBlockPos(), false);
        }
        // Unlinking the alias invalidates subscriptions. Start one and leave its binding untouched.
        task.measure(data, level.getServer());
        test.assertTrue(bindings.hasSamples(data.getTeamId()), "No active subscription before idle test");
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
        streak.readData(goal);
        var edits = new MeasurementTask[4];
        for (int index = 0; index < edits.length; index++) {
            edits[index] = (MeasurementTask) type.createTask(10160 + index, quest);
            edits[index].readData(goal);
        }
        for (int i = 1; i <= 41; i++) {
            int step = i;
            test.runAfterDelay(3 + step, () -> {
                if (step == 1 || step == 41) barrel.setItem(0, new ItemStack(Items.BREAD));
                if (step <= 21) {
                    if (step == 21) {
                        var scope = goal.copy();
                        scope.putString("scope", "LINKED");
                        edits[0].readData(scope);
                        var filter = goal.copy();
                        filter.putString("filter", "minecraft:bread");
                        edits[1].readData(filter);
                        var threshold = goal.copy();
                        threshold.putLong("threshold", 2);
                        edits[2].readData(threshold);
                        data.setProgress(edits[3], 0);
                    }
                    for (int j = 0; j < edits.length; j++) {
                        edits[j].measure(data, level.getServer());
                        if (step == 20) test.assertTrue(data.getProgress(edits[j]) == 20, "Missing pre-edit streak " + j);
                        if (step == 21) test.assertTrue(data.getProgress(edits[j]) == (j == 2 ? 0 : 1), "Migrated stale streak " + j);
                    }
                    if (step == 21) System.out.println("Questweft 20 tick streaks after scope, filter, threshold and reset 1/1/0/1");
                }
                if (step == 40) barrel.clearContent();
                streak.measure(data, level.getServer());
                if (step == 40) test.assertTrue(data.getProgress(streak) == 20, "Expected throttled FTB value");
                if (step == 41) {
                    test.assertTrue(data.getProgress(streak) == 40, "Grace lost or credited a missing tick");
                    System.out.println("Questweft 39 good samples, one measured miss, resumed at 40");
                    barrel.clearContent();
                    barrel.setLootTable(ResourceLocation.parse("minecraft:chests/simple_dungeon"), 42L);
                }
            });
        }
        test.runAfterDelay(46, () -> {
            task.measure(data, level.getServer());
            test.assertTrue(barrel.lootTable != null, "Inventory probe generated loot");
            test.assertTrue(data.getProgress(task) == 0, "Pending loot credited");
            bindings.bind(data.getTeamId(), null);
            test.succeed();
        });
    }

    @GameTest(template = "empty")
    public static void reclaimPlacement(GameTestHelper test) {
        var level = test.getLevel();
        var pos = new BlockPos(1, 1, 1);
        test.setBlock(pos, Blocks.BARREL);
        var machine = level.getBlockEntity(test.absolutePos(pos));
        var state = Bindings.of(level.getServer());
        var owner = UUID.randomUUID();
        var previous = UUID.randomUUID();
        var current = UUID.randomUUID();
        machine.getPersistentData().putUUID("questweft:placer", owner);
        state.placements.transfer(machine, previous);
        test.assertTrue(state.bind(previous, machine), "Initial binding failed");
        test.assertTrue(state.toggle(current, machine, UUID.randomUUID()).equals("questweft.denied"),
                "Another player stole a placed barrel");
        test.assertTrue(state.toggle(current, machine, owner).equals("questweft.linked"),
                "Original placer could not transfer the barrel after changing teams");
        test.assertTrue(current.equals(Placements.team(machine)), "Wrong team after transfer");
        test.assertTrue(!state.add(previous, machine), "Transferred machine can be bound twice");
        state.bind(current, null);
        test.succeed();
    }

    private static void bakery(GameTestHelper test, net.minecraft.world.level.block.entity.BlockEntity source) {
        if (!java.nio.file.Files.exists(java.nio.file.Path.of("config/ftbquests/quests/chapters/weft_bakery.snbt"))) return;
        var file = ServerQuestFile.INSTANCE;
        long base = 0x5A20010000000000L;
        test.assertTrue(file.getChapter(base) != null && file.getChapter(base).getQuests().size() == 4, "Bakery import failed");
        var buildings = (MeasurementTask) file.getTask(base + 0x21);
        var stock = (MeasurementTask) file.getTask(base + 0x22);
        var both = (CompoundTask) file.getTask(base + 0x23);
        var order = file.getTask(base + 0x24);
        var server = test.getLevel().getServer();
        var bindings = Bindings.of(server);
        var team = file.getOrCreateTeamData(UUID.randomUUID());
        var pos = new BlockPos(2, 1, 1);
        test.setBlock(pos, Blocks.BARREL);
        var second = (BarrelBlockEntity) test.getLevel().getBlockEntity(test.absolutePos(pos));
        test.assertTrue(bindings.bind(team.getTeamId(), source) && bindings.add(team.getTeamId(), second), "Bakery links");
        ((BarrelBlockEntity) source).setItem(0, new ItemStack(Items.BREAD, 3));
        second.setItem(0, new ItemStack(Items.BREAD, 5));
        buildings.measure(team, server);
        stock.measure(team, server);
        both.evaluate(team);
        test.assertTrue(team.isCompleted(buildings) && team.isCompleted(stock) && team.isCompleted(both), "Bakery milestones");
        var apples = new ItemStack(Items.APPLE, 4);
        var token = UUID.randomUUID();
        for (int i = 0; i < 2; i++) {
            boolean accepted = Processing.surrender(source, "questweft:hand_in", token, new ItemStack(Items.APPLE, 4), () -> {
                if (apples.getCount() != 4) throw new AssertionError("Second debit");
                apples.shrink(4);
                return true;
            });
            test.assertTrue(accepted == (i == 0), "Bakery payment replay");
        }
        test.assertTrue(apples.isEmpty() && team.isCompleted(order) && team.getProgress(order) == 4, "Bakery payment");
        bindings.bind(team.getTeamId(), null);
        ((BarrelBlockEntity) source).clearContent();
        second.clearContent();
        System.out.println("Questweft imported bakery, 2 linked barrels, 3+5 bread, compound, 4 apples paid once");
    }

    private static void crossEvidence(GameTestHelper test, Chapter chapter, TeamData team,
                                      net.minecraft.world.level.block.entity.BlockEntity machine, boolean started) {
        long base = started ? 31900 : 31920;
        var file = ServerQuestFile.INSTANCE;
        var first = new Quest(base, chapter);
        var dependent = new Quest(base + 1, chapter);
        var open = new Quest(base + 2, chapter);
        first.onCreated();
        if (started) {
            var config = new CompoundTag();
            config.putString("dependency_requirement", "one_started");
            dependent.readData(config);
        }
        dependent.addDependency(first);
        dependent.onCreated();
        open.onCreated();
        var input = TaskTypes.TYPES.get(ResourceLocation.parse("questweft:ingredient_consumed"));
        var production = TaskTypes.TYPES.get(ResourceLocation.parse("questweft:item_production"));
        var prerequisite = input.createTask(base + 3, first);
        var gated = production.createTask(base + 4, dependent);
        var sibling = production.createTask(base + 5, open);
        var config = new CompoundTag();
        config.putLong("count", started ? 8 : 1);
        String filter = started ? "minecraft:carrot" : "minecraft:potato";
        config.putString("input", filter);
        prerequisite.readData(config);
        prerequisite.onCreated();
        config.putLong("count", 1000);
        gated.readData(config);
        gated.onCreated();
        sibling.readData(config);
        sibling.onCreated();
        file.refreshIDMap();
        test.assertTrue(!team.canStartTasks(dependent), "Prerequisite unexpectedly open");
        var ingredient = new ItemStack(started ? Items.CARROT : Items.POTATO);
        for (int i = 1; i <= 2; i++) {
            var operation = new Object();
            var stick = new ItemStack(Items.STICK, 2);
            ResourceEvents.ingredientConsumed(machine, operation, null, ingredient, stick);
            test.assertTrue(team.canStartTasks(dependent), "FTB did not unlock dependent");
            for (int repeat = 0; repeat < 2; repeat++)
                ResourceEvents.producedBatch(machine, operation, null, ingredient,
                        java.util.List.of(stick, new ItemStack(Items.APPLE), new ItemStack(Items.STICK, 4)));
            test.assertTrue(team.getProgress(sibling) == 7L * i && team.getProgress(gated) == 7L * (i - 1),
                    "One operation leaked evidence across dependency or suppressed open sibling");
        }
        System.out.println("Questweft " + (started ? "one_started" : "all_completed")
                + " dependent 0 then 7, already open 7 then 14, repeated batch ignored");
    }

    private static void quantityProviders(GameTestHelper test, Chapter chapter, TeamData data,
                                          net.minecraft.world.level.block.entity.BlockEntity source) {
        var file = ServerQuestFile.INSTANCE;
        String item = "fixture:accepted_items", fluid = "fixture:accepted_water";
        if (!TaskTypes.TYPES.containsKey(ResourceLocation.parse(item))) {
            Processing.registerUnits(item, "minecraft:item/bread");
            Processing.registerFluid(fluid, "minecraft:item/water_bucket");
        }
        var quest = new Quest(31800, chapter);
        quest.onCreated();
        var units = TaskTypes.TYPES.get(ResourceLocation.parse(item)).createTask(31801, quest);
        var volume = TaskTypes.TYPES.get(ResourceLocation.parse(fluid)).createTask(31802, quest);
        var tag = new CompoundTag();
        tag.putLong("count", 1000);
        tag.putString("output", "minecraft:bread");
        units.readData(tag);
        units.onCreated();
        tag.putString("output", "minecraft:water");
        volume.readData(tag);
        volume.onCreated();
        String jobs = "fixture:completed_jobs", delivered = "fixture:quantity";
        if (!TaskTypes.TYPES.containsKey(ResourceLocation.parse(jobs))) {
            Processing.registerFluidJobs(jobs, "minecraft:item/water_bucket");
            Processing.registerOutput(delivered, "minecraft:item/bread", false);
        }
        var finished = TaskTypes.TYPES.get(ResourceLocation.parse(jobs)).createTask(31803, quest);
        tag.putString("recipe", "fixture:pattern");
        finished.readData(tag);
        finished.onCreated();
        var deliveredItems = TaskTypes.TYPES.get(ResourceLocation.parse(delivered)).createTask(31804, quest);
        tag.remove("recipe");
        tag.putString("output", "minecraft:bread");
        deliveredItems.readData(tag);
        deliveredItems.onCreated();
        file.refreshIDMap();
        var bread = new ItemStack(Items.BREAD, 7);
        var pattern = ResourceLocation.parse("fixture:pattern");
        Processing.recordFluid(source, jobs, new Object(), pattern, "minecraft:water", 125);
        Processing.recordFluid(source, jobs, new Object(), null, "minecraft:water", 1);
        Processing.recordFluid(source, jobs, new Object(), pattern, "minecraft:water", 1);
        Processing.recordQuantity(source, delivered, new Object(), bread, 81);
        test.assertTrue(data.getProgress(finished) == 1 && data.getProgress(deliveredItems) == 81, "Job and units mixed");
        System.out.println("Questweft accepted one matching pattern job and 81 units independently");
        var event = new Object();
        for (String id : java.util.List.of(item, fluid, jobs, delivered))
            Processing.record(source, id, event, pattern, ItemStack.EMPTY, bread);
        test.assertTrue(data.getProgress(deliveredItems) == 81 && data.getProgress(finished) == 1,
                "Generic call bypassed typed output or fluid job");
        Processing.recordUnits(source, fluid, new Object(), null, ItemStack.EMPTY, bread);
        Processing.recordFluid(source, fluid, new Object(), null, "minecraft:lava", 250);
        Processing.recordFluid(source, fluid, new Object(), null, "missing:water", 250);
        Processing.recordFluid(source, fluid, new Object(), null, "minecraft:water", 0);
        test.assertTrue(data.getProgress(units) == 0 && data.getProgress(volume) == 0, "Wrong event type or filter");
        for (int repeat = 0; repeat < 2; repeat++) {
            Processing.recordUnits(source, item, event, null, ItemStack.EMPTY, bread);
            Processing.recordFluid(source, fluid, event, null, "minecraft:water", 125);
        }
        test.assertTrue(data.getProgress(units) == 7 && data.getProgress(volume) == 125, "Duplicate or lost quantity");
        String chemical = "fixture:chemical", basin = "fixture:recipe";
        if (!TaskTypes.TYPES.containsKey(ResourceLocation.parse(chemical))) {
            Processing.registerChemical(chemical, "minecraft:item/quartz");
            EditorRules.noRecipe(chemical, false);
            EditorRules.chemicalOutput(chemical, "fixture:gas"::equals);
            Processing.register(basin, "minecraft:item/bowl");
            EditorRules.recipeOnly(basin);
        }
        var gas = TaskTypes.TYPES.get(ResourceLocation.parse(chemical)).createTask(31806, quest);
        var cycle = TaskTypes.TYPES.get(ResourceLocation.parse(basin)).createTask(31807, quest);
        var terms = new CompoundTag();
        terms.putLong("count", 1000);
        terms.putString("output", "fixture:gas");
        gas.readData(terms);
        gas.onCreated();
        terms.putString("input", "minecraft:bread");
        terms.putString("output", "minecraft:apple");
        terms.putString("recipe", "fixture:press");
        cycle.readData(terms);
        cycle.onCreated();
        var saved = new CompoundTag();
        cycle.writeData(saved);
        test.assertTrue(saved.getString("input").isEmpty() && saved.getString("output").isEmpty()
                && saved.getString("recipe").equals("fixture:press"), "Stale basin filter");
        file.refreshIDMap();
        var op = new Object();
        Processing.record(source, chemical, op, null, ItemStack.EMPTY, bread);
        Processing.recordBatch(source, chemical, op, java.util.List.of(bread));
        ProcessingTask.outputBatch(source, ResourceLocation.parse(chemical), op, java.util.Map.of("fixture:gas", 9L));
        Processing.recordChemical(source, chemical, op, "minecraft:iron_nugget", 1);
        test.assertTrue(data.getProgress(gas) == 0, "Item evidence reached a chemical task");
        Processing.recordChemical(source, chemical, op, "fixture:gas", 64);
        Processing.recordChemical(source, chemical, op, "fixture:gas", 64);
        Processing.record(source, basin, new Object(), ResourceLocation.parse("fixture:press"), ItemStack.EMPTY, ItemStack.EMPTY);
        test.assertTrue(data.getProgress(gas) == 64 && data.getProgress(cycle) == 1, "Typed evidence not counted exactly once");
        var mined = new Object();
        for (int repeat = 0; repeat < 2; repeat++)
            Processing.recordBatch(source, item, mined, java.util.List.of(bread, new ItemStack(Items.BREAD, 2)));
        test.assertTrue(data.getProgress(units) == 16, "Duplicate or lost item batch");
        System.out.println("Questweft invalid item reports 0, same token chemical 64, recipe-only 1, accepted item batch 9");
        var a = ResourceLocation.parse("fixture:grain");
        var b = ResourceLocation.parse("fixture:bake");
        String route = "fixture:bakery";
        if (!TaskTypes.TYPES.containsKey(ResourceLocation.parse(route)))
            Processing.registerRoute(route, "minecraft:item/bread", a, b);
        var linked = TaskTypes.TYPES.get(ResourceLocation.parse(route)).createTask(31805, quest);
        tag.putString("scope", "LINKED");
        tag.putString("input", "minecraft:wheat_seeds");
        linked.readData(tag);
        linked.onCreated();
        file.refreshIDMap();
        var pos = new BlockPos(2, 1, 1);
        test.setBlock(pos, Blocks.BARREL);
        var oven = test.getLevel().getBlockEntity(test.absolutePos(pos));
        var bindings = Bindings.of(test.getLevel().getServer());
        var rival = UUID.randomUUID();
        test.assertTrue(bindings.add(rival, oven), "Rival link");
        var lot = new Object();
        var grain = new ItemStack(Items.WHEAT, 3);
        var first = Processing.committedStage(source, lot, a, new ItemStack(Items.WHEAT_SEEDS), grain);
        var last = Processing.committedStage(oven, lot, b, grain, bread);
        Processing.recordRoute(route, first, last);
        test.assertTrue(data.getProgress(linked) == 0, "Mixed team chain");
        bindings.bind(rival, null);
        test.assertTrue(bindings.add(data.getTeamId(), oven), "Oven link");
        Processing.recordRoute(route, first, Processing.committedStage(oven, new Object(), b, grain, bread));
        Processing.recordRoute(route, first, Processing.committedStage(oven, lot, b, new ItemStack(Items.WHEAT), bread));
        Processing.recordRoute(route, last, first);
        test.assertTrue(data.getProgress(linked) == 0, "Unrelated, partial or reversed chain");
        var nextLot = new Object();
        first = Processing.committedStage(source, nextLot, a, new ItemStack(Items.WHEAT_SEEDS), grain);
        last = Processing.committedStage(oven, nextLot, b, grain, bread);
        Processing.recordRoute(route, first, last);
        Processing.recordRoute(route, first, last);
        test.assertTrue(data.getProgress(linked) == 1, "Route replay");
        bindings.release(test.getLevel().dimension(), oven.getBlockPos());
        System.out.println("Questweft linked route counted once, rival, partial, reversed and unrelated stages refused");
        System.out.println("Questweft quantity API 7 items, 125 mB, duplicate, wrong type and mismatched filters ignored");
    }

    @GameTest(template = "empty")
    public static void sequentialProcessing(GameTestHelper test) {
        var level = test.getLevel();
        var pos = new BlockPos(1, 1, 1);
        test.setBlock(pos, Blocks.BARREL);
        var machine = level.getBlockEntity(test.absolutePos(pos));
        var file = ServerQuestFile.INSTANCE;
        bakery(test, machine);
        var chapter = new Chapter(31002, file, file.getDefaultChapterGroup());
        chapter.onCreated();
        var quest = new Quest(31001, chapter);
        quest.onCreated();
        CompoundTag config = new CompoundTag();
        config.putBoolean("require_sequential_tasks", true);
        quest.readData(config);
        var key = ResourceLocation.parse("questweft:test_operation");
        if (!TaskTypes.TYPES.containsKey(key)) {
            dev.nstut.questweft.api.Processing.register(key.toString(), "minecraft:item/bread");
        }
        var first = TaskTypes.TYPES.get(key).createTask(31004, quest);
        var second = TaskTypes.TYPES.get(key).createTask(31005, quest);
        first.onCreated();
        second.onCreated();
        var contractQuest = new Quest(31006, chapter);
        contractQuest.onCreated();
        var contract = TaskTypes.TYPES.get(key).createTask(31007, contractQuest);
        CompoundTag settings = new CompoundTag();
        settings.putLong("count", 2);
        settings.putInt("batches", 2);
        settings.putInt("window", 20);
        settings.putString("output", "minecraft:bread");
        var timed = TaskTypes.TYPES.get(key).createTask(0, contractQuest);
        var duration = settings.copy();
        duration.putInt("sustain", 9);
        timed.readData(duration);
        test.assertTrue(timed.getMaxProgress() == 10 && "7t".equals(timed.formatProgress(null, 8))
                && "9t".equals(timed.formatMaxProgress()), "Sustained task leaked its internal start marker");
        duration.putInt("sustain", 1200);
        timed.readData(duration);
        test.assertTrue("0:30".equals(timed.formatProgress(null, 601))
                && "1:00".equals(timed.formatMaxProgress()), "Mismatched sustained clock units");
        contract.readData(settings);
        CompoundTag saved = new CompoundTag();
        contract.writeData(saved);
        contract.readData(saved);
        test.assertTrue(contract.getMaxProgress() == 4 && saved.getInt("window") == 20, "Contract settings lost");
        contract.onCreated();
        var compound = (CompoundTask) TaskTypes.TYPES.get(ResourceLocation.parse("questweft:compound"))
                .createTask(31008, contractQuest);
        CompoundTag members = new CompoundTag();
        members.putString("members", "791c 791d");
        compound.readData(members);
        compound.onCreated();
        // FTB Quests 2001 indexes the chapter tree in a separate pass.
        file.refreshIDMap();
        test.assertTrue(file.getTask(first.id) == first && file.getTask(second.id) == second, "Missing indexed tasks");
        test.assertTrue(quest.getRequireSequentialTasks(), "Sequential setting lost");
        var data = file.getOrCreateTeamData(UUID.randomUUID());
        var state = Bindings.of(level.getServer());
        test.assertTrue(state.bind(data.getTeamId(), machine), "Binding failed");
        quantityProviders(test, chapter, data, machine);
        crossEvidence(test, chapter, data, machine, true);
        crossEvidence(test, chapter, data, machine, false);
        try {
            Object operation = new Object();
            var input = new ItemStack(Items.WHEAT);
            var output = new ItemStack(Items.BREAD);
            ProcessingTask.record(machine, key, operation, null, input, output);
            test.assertTrue(data.isCompleted(first), "Operation skipped the first task");
            test.assertTrue(!data.isCompleted(second), "One event advanced both tasks");
            ProcessingTask.record(machine, key, operation, null, input, output);
            test.assertTrue(data.getProgress(second) == 0, "Duplicate credit");
            compound.evaluate(data);
            test.assertTrue(data.getProgress(compound) == 1, "Incorrect AND partial progress");
            ProcessingTask.record(machine, key, new Object(), null, input, output);
            test.assertTrue(data.isCompleted(second), "Independent second completion ignored");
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
            var packet = new net.minecraft.network.FriendlyByteBuf(io.netty.buffer.Unpooled.buffer());
            try {
                saved.putBoolean("consecutive", true);
                contract.readData(saved);
                contract.writeNetData(packet);
                var copy = TaskTypes.TYPES.get(key).createTask(31009, contractQuest);
                copy.readNetData(packet);
                saved.putBoolean("consecutive", false);
                contract.readData(saved);
                var copied = new CompoundTag();
                copy.writeData(copied);
                test.assertTrue(copy.getMaxProgress() == 4 && copied.getInt("window") == 20
                        && copied.getBoolean("consecutive") && "minecraft:bread".equals(copied.getString("output")) && !packet.isReadable(),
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
            quest.deleteSelf();
            chapter.deleteSelf();
            file.refreshIDMap();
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
        var top = new net.minecraftforge.items.wrapper.SidedInvWrapper(furnace, net.minecraft.core.Direction.UP);
        var bottom = new net.minecraftforge.items.wrapper.SidedInvWrapper(furnace, net.minecraft.core.Direction.DOWN);
        test.assertTrue(dev.nstut.questweft.api.StockIdentity.resolve(furnace, top) == furnace
                && dev.nstut.questweft.api.StockIdentity.resolve(furnace, bottom) == furnace
                && dev.nstut.questweft.api.StockIdentity.resolve(furnace,
                new net.minecraftforge.items.wrapper.CombinedInvWrapper(top, bottom)) == null, "Face backing ambiguous");
        var chapter = new Chapter(51002, file, file.getDefaultChapterGroup());
        chapter.onCreated();
        var quest = new Quest(51001, chapter);
        quest.onCreated();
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
        var heat = (MeasurementTask) TaskTypes.TYPES.get(ResourceLocation.parse("questweft:furnace_lit")).createTask(51200, quest);
        heat.onCreated();
        var consumed = (ProcessingTask) TaskTypes.TYPES.get(ResourceLocation.parse("questweft:ingredient_consumed")).createTask(51201, quest);
        var ingredient = new CompoundTag();
        ingredient.putString("input", "minecraft:raw_iron");
        ingredient.putLong("count", 1000);
        consumed.readData(ingredient);
        consumed.onCreated();
        var tasks = new java.util.ArrayList<ProcessingTask>();
        for (String kind : java.util.List.of("item_production", "energy_generation", "energy_consumption",
                "item_throughput", "item_delivery", "fluid_production", "efficiency")) {
            var key = ResourceLocation.parse("questweft:" + kind);
            var task = (ProcessingTask) TaskTypes.TYPES.get(key).createTask(51004 + tasks.size(), quest);
            CompoundTag config = new CompoundTag();
            config.putLong("count", 9000);
            if (kind.equals("item_throughput")) config.putString("scope", "LINKED");
            if (kind.equals("item_production")) {
                config.putString("input", "minecraft:raw_iron");
                config.putString("output", "minecraft:iron_ingot");
            }
            if (kind.equals("fluid_production")) config.putString("output", "minecraft:water");
            task.readData(config);
            task.onCreated();
            tasks.add(task);
        }
        file.refreshIDMap();
        String orderId = "questweft:test_surrender";
        var orderKey = ResourceLocation.parse(orderId);
        if (!TaskTypes.TYPES.containsKey(orderKey)) Processing.registerSurrender(orderId, "minecraft:item/bread");
        for (String bad : java.util.List.of("", " ", "bread", "Air", "minecraft:air", "missing:wrong", "minecraft:bread@north")) {
            test.assertTrue(!ProcessingTask.validPayment(bad, ItemStack.EMPTY), "Invalid payment " + bad);
            test.assertTrue(ProcessingTask.validPayment(bad, new ItemStack(Items.BREAD)), "Effective picker ignored");
        }
        test.assertTrue(ProcessingTask.validPayment("minecraft:bread", ItemStack.EMPTY)
                && !ProcessingTask.validPayment("", new ItemStack(Items.AIR)), "Air or canonical payment");
        System.out.println("Questweft hand-in output rejected blank, air, short, unknown, malformed, accepted canonical picker override");
        var order = TaskTypes.TYPES.get(orderKey).createTask(51101, quest);
        var rival = TaskTypes.TYPES.get(orderKey).createTask(51102, quest);
        var payment = new CompoundTag();
        payment.putLong("count", 5L);
        payment.putString("output", "minecraft:bread");
        order.readData(payment);
        rival.readData(payment);
        order.onCreated();
        rival.onCreated();
        tasks.add((ProcessingTask) order);
        tasks.add((ProcessingTask) rival);
        file.refreshIDMap();
        var bread = new ItemStack(Items.BREAD, 3);
        java.util.function.BooleanSupplier reject = () -> { throw new AssertionError("Unsafe consumption"); };
        test.assertTrue(!Processing.surrender(furnace, orderId, new Object(), bread, reject), "Ambiguous order");
        payment.putString("output", "minecraft:stone");
        rival.readData(payment);
        Processing.record(furnace, orderId, new Object(), null, ItemStack.EMPTY, bread);
        test.assertTrue(!Processing.surrender(furnace, orderId, new Object(), bread, () -> false)
                && data.getProgress(order) == 0, "Failed debit or ordinary event counted");
        test.assertTrue(!Processing.surrender(hopper, orderId, new Object(), bread, reject), "Non-primary source");
        // An external provider can fail after taking items. Never retry the same receipt
        // or issue credit for a callback that failed to confirm the debit.
        // Exercise the real operator dispatcher without relying on any other fixture's receipts.
        try {
            var server = level.getServer();
            var history = HandIns.journal(server);
            var initial = history.page(1).total();
            var ids = new java.util.ArrayList<UUID>();
            for (int i = 0; i < 21; i++) {
                var id = UUID.randomUUID();
                ids.add(id);
                test.assertTrue(history.begin(new HandInJournal.Request(id, null, id, 11, 12,
                        "minecraft:bread", 1, 0)), "Receipt fixture conflict");
            }
            var dispatcher = server.getCommands().getDispatcher();
            var console = server.createCommandSourceStack().withPermission(4);
            test.assertTrue(dispatcher.execute("questweft receipts", console) == initial + 21
                    && dispatcher.execute("questweft receipts page 2", console) == initial + 21,
                    "Unreachable receipt page");
            for (var id : ids) test.assertTrue(history.resolve(id, true, false), "Fixture resolution");
            test.assertTrue(history.page(1).total() == initial, "Fixture receipts leaked");
            System.out.println("Questweft operator dispatcher listed 21 temporary receipts across two pages");
        } catch (java.io.IOException | com.mojang.brigadier.exceptions.CommandSyntaxException failure) {
            throw new AssertionError(failure);
        }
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
        for (String kind : java.util.List.of("item_production", "energy_generation", "energy_consumption",
                "item_throughput", "item_delivery", "fluid_production", "efficiency", "ingredient_consumed")) {
            Processing.record(furnace, "questweft:" + kind, token, null,
                    new ItemStack(Items.RAW_IRON), new ItemStack(Items.IRON_INGOT));
        }
        test.assertTrue(tasks.subList(0, 7).stream().allMatch(task -> data.getProgress(task) == (task == tasks.get(4) ? 3 : 0))
                && data.getProgress(consumed) == 0, "Generic operation report bypassed resource units");
        System.out.println("Questweft generic report rejected on eight resource types before valid same-token FE");
        ResourceEvents.generated(furnace, token, 123);
        ResourceEvents.generated(furnace, token, 123);
        ResourceEvents.consumed(furnace, new Object(), 50);
        ResourceEvents.transferred(furnace, new Object(), new ItemStack(Items.IRON_INGOT, 7));
        ResourceEvents.fluidProduced(furnace, new Object(), null, "minecraft:lava", 1000);
        var fluidToken = new Object();
        for (String bad : java.util.List.of("", "Bad:Water", "unknown:no_fluid", "minecraft:empty"))
            ResourceEvents.fluidProduced(furnace, fluidToken, null, bad, 123);
        ResourceEvents.fluidProduced(furnace, fluidToken, null, "minecraft:water", 500);
        ResourceEvents.fluidProduced(furnace, fluidToken, null, "minecraft:water", 500);
        test.assertTrue(data.getProgress(tasks.get(5)) == 500, "Invalid fluid reserved a token or duplicate credit");
        System.out.println("Questweft malformed, unregistered and empty fluids refused, corrected token credited 500 mB once");
        ResourceEvents.converted(furnace, new Object(), 4, 5);
        ResourceEvents.converted(furnace, new Object(), 1, 2);
        heat.measure(data, level.getServer());
        test.assertTrue(!data.isCompleted(heat) && heat.autoSubmitOnPlayerTick() == 5, "Unlit furnace or wrong sample interval");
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
            heat.measure(data, level.getServer());
            test.assertTrue(data.isCompleted(heat) && data.getProgress(consumed) == 0, "Heat credited recipe input");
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
                test.assertTrue(data.getProgress(consumed) == 1, "Wrong ingredient total");
                System.out.println("Questweft sided wrappers resolved, ambiguous union refused, lit furnace consumed exactly one raw iron");
                test.assertTrue(furnace.getItem(2).getCount() == 8, "Furnace did not smelt");
                test.assertTrue(data.getProgress(tasks.get(0)) == 1, "Expected only the smelted ingot");
            } finally {
                state.bind(data.getTeamId(), null);
                for (var task : tasks) task.deleteSelf();
                quest.deleteSelf();
                chapter.deleteSelf();
                file.refreshIDMap();
            }
            test.succeed();
        });
    }
}
