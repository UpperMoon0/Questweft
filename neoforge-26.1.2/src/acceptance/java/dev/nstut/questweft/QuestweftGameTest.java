package dev.nstut.questweft;

import dev.ftb.mods.ftbquests.quest.*;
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
    private static final Identifier NAME = Identifier.parse("questweft:monitor_barrel");

    @SubscribeEvent
    public static void functions(RegisterEvent event) {
        event.register(Registries.TEST_FUNCTION, NAME, () -> QuestweftGameTest::monitorBarrel);
    }

    @SubscribeEvent
    public static void tests(RegisterGameTestsEvent event) {
        var environment = event.registerEnvironment(NAME);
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
        test.runAfterDelay(2, () -> {
            barrel.clearContent();
            task.measure(data, level.getServer());
            test.assertTrue(data.getProgress(task) == 0, "Stale inventory");
            bindings.bind(data.getTeamId(), null);
            test.succeed();
            com.mojang.logging.LogUtils.getLogger().info("Questweft barrel acceptance passed");
        });
    }

}
