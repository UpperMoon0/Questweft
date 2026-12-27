package dev.nstut.questweft;

import dev.ftb.mods.ftbquests.quest.*;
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
    @GameTest(template = "empty")
    public static void monitorBarrel(GameTestHelper test) {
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
        config.putString("filter", "minecraft:bread");
        task.readData(config);
        var data = new TeamData(UUID.randomUUID(), file);
        var other = new TeamData(UUID.randomUUID(), file);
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
        test.runAfterDelay(2, () -> {
            barrel.clearContent();
            task.measure(data, level.getServer());
            test.assertTrue(data.getProgress(task) == 0, "Stale inventory");
            barrel.setLootTable(ResourceLocation.parse("minecraft:chests/simple_dungeon"), 42L);
            test.runAfterDelay(2, () -> {
                task.measure(data, level.getServer());
                test.assertTrue(barrel.lootTable != null, "Inventory probe generated loot");
                test.assertTrue(data.getProgress(task) == 0, "Pending loot credited");
                bindings.bind(data.getTeamId(), null);
                test.succeed();
            });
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

    @GameTest(template = "empty")
    public static void sequentialProcessing(GameTestHelper test) {
        var level = test.getLevel();
        var pos = new BlockPos(1, 1, 1);
        test.setBlock(pos, Blocks.BARREL);
        var machine = level.getBlockEntity(test.absolutePos(pos));
        var file = ServerQuestFile.INSTANCE;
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
        // FTB Quests 2001 indexes the chapter tree in a separate pass.
        file.refreshIDMap();
        test.assertTrue(file.getTask(first.id) == first && file.getTask(second.id) == second, "Missing indexed tasks");
        test.assertTrue(quest.getRequireSequentialTasks(), "Sequential setting lost");
        var data = file.getOrCreateTeamData(UUID.randomUUID());
        var state = Bindings.of(level.getServer());
        test.assertTrue(state.bind(data.getTeamId(), machine), "Binding failed");
        try {
            Object operation = new Object();
            var input = new ItemStack(Items.WHEAT);
            var output = new ItemStack(Items.BREAD);
            ProcessingTask.record(machine, key, operation, null, input, output);
            test.assertTrue(data.isCompleted(first), "Operation skipped the first task");
            test.assertTrue(!data.isCompleted(second), "One event advanced both tasks");
            ProcessingTask.record(machine, key, operation, null, input, output);
            test.assertTrue(data.getProgress(second) == 0, "Duplicate credit");
            ProcessingTask.record(machine, key, new Object(), null, input, output);
            test.assertTrue(data.isCompleted(second), "Independent second completion ignored");
        } finally {
            state.bind(data.getTeamId(), null);
            second.deleteSelf();
            first.deleteSelf();
            quest.deleteSelf();
            chapter.deleteSelf();
            file.refreshIDMap();
        }
        test.succeed();
    }
}
