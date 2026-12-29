package dev.nstut.questweft;

import dev.ftb.mods.ftbquests.quest.ServerQuestFile;
import dev.ftb.mods.ftbquests.quest.task.TaskTypes;
import dev.nstut.questweft.api.EditorRules;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.*;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.registries.RegisterEvent;

@EventBusSubscriber(modid="questweft")
public final class Loopback {
    static final Identifier TEST = Identifier.parse("questweft:missing");
    @SubscribeEvent public static void functions(RegisterEvent event) {
        event.register(Registries.TEST_FUNCTION, TEST, () -> Loopback::check);
    }
    @SubscribeEvent public static void tests(RegisterGameTestsEvent event) {
        var env = event.registerEnvironment(TEST);
        event.registerTest(TEST, new FunctionGameTestInstance(ResourceKey.create(Registries.TEST_FUNCTION, TEST),
                new TestData<>(env, Identifier.parse("minecraft:empty"), 200, 0, true)));
    }

    static void check(GameTestHelper test) {
        var file = ServerQuestFile.getInstance();
        var chapter = file.getChapter(0x721001);
        var stock = EditorRules.forMetric(Identifier.parse("questweft:items"));
        var disk = Identifier.parse("questweft_refined_storage:disk_percent");
        boolean present = Boolean.getBoolean("weft.present");
        test.assertTrue(chapter != null && chapter.getQuests().size()==4, "chapter");
        test.assertTrue(TaskTypes.TYPES.containsKey(disk)==present, "task registration");
        test.assertTrue(UnavailableTask.fallback("foreign:missing")==null, "unrelated type intercepted");
        test.assertTrue((UnavailableTask.fallback(disk.toString())!=null)!=present, "fallback");
        var problem = stock.problem("refinedstorage:1k_storage_disk");
        test.assertTrue(problem.equals(present ? "" : "questweft.editor.missing_resource"), "registry response");
        test.assertTrue(stock.problem("minecraft:bread").isEmpty(), "unrelated stock");
        int active = 0;
        for (var quest : chapter.getQuests()) {
            test.assertTrue(quest.getTasks().size()==1, "lost objective");
            var task = quest.getTasks().iterator().next();
            System.out.println("MOD_TASK " + task.id + " " + task.getClass().getSimpleName() + " " + task.getMaxProgress());
            if (task instanceof MeasurementTask) {
                test.assertTrue(task.getMaxProgress()==1200, "duration");
                active++;
            } else {
                test.assertTrue(!present && task instanceof UnavailableTask, "unexpected fallback");
                test.assertTrue(task.getMaxProgress()==Long.MAX_VALUE && task.autoSubmitOnPlayerTick()==0, "active fallback");
            }
        }
        test.assertTrue(active==(present?4:2), "expected only available tasks to measure");
        file.markDirty();
        file.saveNow();
        System.out.println("MOD_CHECK present=" + present + " stockError=" + problem + " measurements=" + active);
        test.succeed();
    }
}
