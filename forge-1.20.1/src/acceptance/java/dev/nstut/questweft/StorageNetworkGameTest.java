package dev.nstut.questweft;

import dev.ftb.mods.ftbquests.quest.*;
import dev.nstut.questweft.api.Metrics;
import dev.ftb.mods.ftbquests.quest.task.TaskTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestGenerator;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestFunction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.gametest.GameTestHolder;

import java.util.List;
import java.util.UUID;

@GameTestHolder("questweft")
public final class StorageNetworkGameTest {
    @GameTestGenerator
    public static List<TestFunction> networks() {
        if (!Boolean.getBoolean("questweft.packTest")) return List.of();
        return List.of(
                network("questweft_ae2", "ae2:creative_energy_cell", "ae2:drive"),
                network("questweft_refined_storage", "refinedstorage:creative_controller", "refinedstorage:disk_drive")
        );
    }

    private static TestFunction network(String mod, String supply, String drive) {
        return new TestFunction("storage", mod + ".active_drive", "questweft:empty", 340, 0, true,
                test -> checkDrive(test, mod, supply, drive));
    }

    private static Metrics.Probe probe(MeasurementTask task) {
        try {
            var field = MeasurementTask.class.getDeclaredField("probe");
            field.setAccessible(true);
            return (Metrics.Probe) field.get(task);
        } catch (ReflectiveOperationException failure) {
            throw new AssertionError(failure);
        }
    }

    private static void checkDrive(GameTestHelper test, String mod, String supply, String drive) {
        var level = test.getLevel();
        var pos = new BlockPos(1, 1, 1);
        var otherPos = pos.above(2);
        for (var at : List.of(pos, otherPos)) {
            test.setBlock(at.west(), BuiltInRegistries.BLOCK.getOptional(ResourceLocation.parse(supply)).orElseThrow());
            test.setBlock(at, BuiltInRegistries.BLOCK.getOptional(ResourceLocation.parse(drive)).orElseThrow());
        }
        var separateDrive = level.getBlockEntity(test.absolutePos(otherPos));
        var target = level.getBlockEntity(test.absolutePos(pos));
        test.assertTrue(target != null, "Missing drive for " + mod);
        var file = ServerQuestFile.INSTANCE;
        var quest = new Quest(20001, new Chapter(20002, file, new ChapterGroup(20003, file)));
        var type = TaskTypes.TYPES.get(ResourceLocation.parse(mod + ":devices"));
        var task = (MeasurementTask) type.createTask(20004, quest);
        var tag = new CompoundTag();
        tag.putLong("threshold", 20);
        task.readData(tag);
        var team = new TeamData(UUID.randomUUID(), file);
        var bindings = Bindings.of(level.getServer());
        test.assertTrue(bindings.bind(team.getTeamId(), target), "Drive binding failed");
        var online = (MeasurementTask) TaskTypes.TYPES.get(ResourceLocation.parse(mod + ":online"))
                .createTask(20005, quest);
        tag.putString("scope", "LINKED");
        tag.putString("aggregation", "SUM");
        online.readData(tag);
        var sameNetwork = level.getBlockEntity(test.absolutePos(pos.west()));
        test.assertTrue(bindings.add(team.getTeamId(), sameNetwork), "Supply binding failed");
        test.assertTrue(bindings.add(team.getTeamId(), separateDrive), "Additional drive binding failed");
        test.runAfterDelay(100, () -> {
            for (var metric : List.of("online", "devices", "item_stock", "fluid_stock", "patterns")) {
                var key = ResourceLocation.parse(mod + ":" + metric);
                var identity = Metrics.identity(key, target);
                test.assertTrue(identity != null && identity == Metrics.identity(key, sameNetwork),
                        "Expected one network identity for " + key);
                test.assertTrue(identity != Metrics.identity(key, separateDrive), "Conflated networks for " + key);
            }
            var local = ResourceLocation.parse(mod + (mod.equals("questweft_ae2") ? ":local_channels" : ":disk_used"));
            test.assertTrue(Metrics.identity(local, target) == target, "Lost local identity for " + local);
            online.measure(team, level.getServer());
            test.assertTrue(team.getProgress(online) == 2, "Three anchors on two networks must count twice for " + mod);
            task.measure(team, level.getServer());
            test.assertTrue(team.getProgress(task) >= (mod.equals("questweft_ae2") ? 2 : 1), "Expected active devices for " + mod
                    + ", got " + team.getProgress(task));
            var bad = Metrics.inspect(() -> probe(task).read(target, "minecraft:bread"));
            test.assertTrue(bad.value() == -1 && bad.reason() == Metrics.Failure.FILTER,
                    "Unsupported devices filter mislabeled for " + mod);
            test.setBlock(otherPos.west(), Blocks.AIR);
        });
        test.runAfterDelay(180, () -> {
            var key = ResourceLocation.parse(mod + ":devices");
            var offline = Metrics.inspect(() -> Metrics.identity(key, separateDrive));
            test.assertTrue(offline.value() == null && offline.reason() == Metrics.Failure.NETWORK,
                    "Unpowered drive was not identified as offline for " + mod);
            test.setBlock(otherPos.west(), BuiltInRegistries.BLOCK.getOptional(ResourceLocation.parse(supply)).orElseThrow());
        });
        test.runAfterDelay(280, () -> {
            var repaired = Metrics.inspect(() -> probe(task).read(separateDrive, ""));
            test.assertTrue(repaired.value() >= (mod.equals("questweft_ae2") ? 2 : 1) && repaired.reason() == Metrics.Failure.UNKNOWN,
                    "Drive did not recover after power restoration for " + mod);
            System.out.println("Questweft filter, offline drive and repair passed for " + mod);
            test.setBlock(pos, Blocks.AIR);
            test.runAfterDelay(3, () -> {
                task.measure(team, level.getServer());
                test.assertTrue(team.getProgress(task) == 0, "Removed drive still earns progress");
                // A persisted controller can reconnect before the next GameTest creates its drive.
                bindings.bind(team.getTeamId(), null);
                test.setBlock(otherPos, Blocks.AIR);
                test.setBlock(pos.west(), Blocks.AIR);
                test.setBlock(otherPos.west(), Blocks.AIR);
                test.succeed();
            });
        });
    }
}
