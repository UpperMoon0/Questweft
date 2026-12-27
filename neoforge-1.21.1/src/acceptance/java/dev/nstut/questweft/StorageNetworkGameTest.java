package dev.nstut.questweft;

import dev.ftb.mods.ftbquests.quest.*;
import dev.ftb.mods.ftbquests.quest.task.TaskTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestGenerator;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestFunction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;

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
        return new TestFunction("storage", mod + ".active_drive", "questweft:empty", 220, 0, true,
                test -> checkDrive(test, mod, supply, drive));
    }

    private static void checkDrive(GameTestHelper test, String mod, String supply, String drive) {
        var level = test.getLevel();
        var pos = new BlockPos(1, 1, 1);
        test.setBlock(pos.west(), BuiltInRegistries.BLOCK.getOptional(ResourceLocation.parse(supply)).orElseThrow());
        test.setBlock(pos, BuiltInRegistries.BLOCK.getOptional(ResourceLocation.parse(drive)).orElseThrow());
        var target = level.getBlockEntity(test.absolutePos(pos));
        test.assertTrue(target != null, "Missing drive for " + mod);
        var file = ServerQuestFile.INSTANCE;
        var quest = new Quest(20001, new Chapter(20002, file, new ChapterGroup(20003, file)));
        var type = TaskTypes.TYPES.get(ResourceLocation.parse(mod + ":devices"));
        var task = (MeasurementTask) type.createTask(20004, quest);
        var tag = new CompoundTag();
        tag.putLong("threshold", 20);
        task.readData(tag, level.registryAccess());
        var team = new TeamData(UUID.randomUUID(), file);
        var bindings = Bindings.of(level.getServer());
        test.assertTrue(bindings.bind(team.getTeamId(), target), "Drive binding failed");
        test.runAfterDelay(100, () -> {
            task.measure(team, level.getServer());
            test.assertTrue(team.getProgress(task) >= 2, "Expected active supply and drive for " + mod
                    + ", got " + team.getProgress(task));
            test.setBlock(pos, Blocks.AIR);
            test.runAfterDelay(3, () -> {
                task.measure(team, level.getServer());
                test.assertTrue(team.getProgress(task) == 0, "Removed drive still earns progress");
                bindings.bind(team.getTeamId(), null);
                test.succeed();
            });
        });
    }
}
