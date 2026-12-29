package dev.nstut.questweft.mixin;

import dev.ftb.mods.ftbquests.quest.Quest;
import dev.ftb.mods.ftbquests.quest.QuestFile;
import dev.ftb.mods.ftbquests.quest.task.Task;
import dev.ftb.mods.ftbquests.quest.task.TaskType;
import dev.nstut.questweft.StoredObjective;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(value = QuestFile.class, remap = false)
abstract class MissingStorage {
    // Only the 1605 chapter reader. Never accept unknown types from creation packets.
    @Redirect(method = "lambda$readDataFull$0", at = @At(value = "INVOKE",
            target = "Ldev/ftb/mods/ftbquests/quest/task/TaskType;createTask(Ldev/ftb/mods/ftbquests/quest/Quest;Ljava/lang/String;)Ldev/ftb/mods/ftbquests/quest/task/Task;"))
    private Task questweft$loadStorage(Quest quest, String type) {
        Task task = TaskType.createTask(quest, type);
        return task == null && type.startsWith("questweft_refined_storage:")
                ? new StoredObjective(quest, type) : task;
    }
}
