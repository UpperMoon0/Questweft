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
import net.minecraftforge.gametest.GameTestHolder;

import java.util.List;
import java.util.UUID;

@GameTestHolder("questweft")
public final class MachineGameTest {
    @GameTestGenerator
    public static List<TestFunction> machines() {
        if (!Boolean.getBoolean("questweft.allIntegrations")) return List.of();
        return List.of(machine("create:creative_motor", "questweft_create:rpm", 16),
                machine("mekanism:basic_energy_cube", "questweft_mekanism:energy_stored", 0));
    }

    private static TestFunction machine(String block, String taskId, long expected) {
        return new TestFunction("machines", taskId.replace(':', '.'), "questweft:empty", 150, 0, true, test -> {
            var pos = new BlockPos(1, 1, 1);
            var level = test.getLevel();
            test.setBlock(pos, BuiltInRegistries.BLOCK.getOptional(ResourceLocation.parse(block)).orElseThrow());
            var target = level.getBlockEntity(test.absolutePos(pos));
            var file = ServerQuestFile.INSTANCE;
            var quest = new Quest(20101, new Chapter(20102, file, new ChapterGroup(20103, file)));
            var type = TaskTypes.TYPES.get(ResourceLocation.parse(taskId));
            test.assertTrue(type != null, "Missing task " + taskId);
            var task = (MeasurementTask) type.createTask(20104, quest);
            var config = new CompoundTag();
            config.putString("comparison", "EXACT");
            config.putLong("threshold", expected);
            task.readData(config);
            var team = new TeamData(UUID.randomUUID(), file);
            var links = Bindings.of(level.getServer());
            test.assertTrue(target != null && links.bind(team.getTeamId(), target), "Cannot bind " + block);
            test.runAfterDelay(40, () -> {
                task.measure(team, level.getServer());
                test.assertTrue(team.isCompleted(task), "Expected " + expected + " for " + taskId);
                links.bind(team.getTeamId(), null);
                test.succeed();
            });
        });
    }
}
