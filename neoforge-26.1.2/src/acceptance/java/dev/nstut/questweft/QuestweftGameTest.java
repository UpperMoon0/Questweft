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
