package dev.nstut.questweft;

import dev.ftb.mods.ftbquests.quest.ServerQuestFile;
import dev.ftb.mods.ftbquests.quest.task.TaskTypes;
import dev.nstut.questweft.api.EditorRules;
import net.minecraft.gametest.framework.*;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.gametest.*;

@GameTestHolder("questweft")
@PrefixGameTestTemplate(false)
public final class Loopback {
    @GameTest(template="empty",timeoutTicks=200)
    public static void check(GameTestHelper test) {
        var file = ServerQuestFile.INSTANCE;
        var chapter = file.getChapter(0x71C001);
        var stock = EditorRules.forMetric(ResourceLocation.parse("questweft:items"));
        var disk = ResourceLocation.parse("questweft_refined_storage:disk_percent");
        boolean present = Boolean.getBoolean("weft.present");
        test.assertTrue(chapter != null && chapter.getQuests().size()==7, "chapter");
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
        test.assertTrue(active==(present?7:5), "expected only available tasks to measure");
        file.markDirty();
        file.saveNow();
        System.out.println("MOD_CHECK present=" + present + " stockError=" + problem + " measurements=" + active);
        test.succeed();
    }
}
