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
        config.putString("filter", "minecraft:bread@north");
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
        var contractQuest = new Quest(31006, chapter);
        contractQuest.onCreated();
        var contract = TaskTypes.TYPES.get(key).createTask(31007, contractQuest);
        CompoundTag settings = new CompoundTag();
        settings.putLong("count", 2);
        settings.putInt("batches", 2);
        settings.putInt("window", 20);
        settings.putString("output", "minecraft:bread");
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
                contract.writeNetData(packet);
                var copy = TaskTypes.TYPES.get(key).createTask(31009, contractQuest);
                copy.readNetData(packet);
                var copied = new CompoundTag();
                copy.writeData(copied);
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
            quest.deleteSelf();
            chapter.deleteSelf();
            file.refreshIDMap();
        }
        test.succeed();
    }
}
