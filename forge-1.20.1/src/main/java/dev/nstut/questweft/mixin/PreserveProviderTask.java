package dev.nstut.questweft.mixin;

import dev.ftb.mods.ftbquests.quest.Quest;
import dev.ftb.mods.ftbquests.quest.ServerQuestFile;
import dev.ftb.mods.ftbquests.quest.task.Task;
import dev.ftb.mods.ftbquests.quest.task.TaskType;
import dev.nstut.questweft.MissingProviderTask;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = TaskType.class, remap = false)
public abstract class PreserveProviderTask {
    @Inject(method = "createTask(JLdev/ftb/mods/ftbquests/quest/Quest;Ljava/lang/String;)Ldev/ftb/mods/ftbquests/quest/task/Task;",
            at = @At("RETURN"), cancellable = true)
    private static void questweft$preserve(long id, Quest quest, String type, CallbackInfoReturnable<Task> result) {
        if (result.getReturnValue() != null || !(quest.getQuestFile() instanceof ServerQuestFile)) return;
        var dormant = MissingProviderTask.forAdapter(id, quest, type);
        if (dormant != null) result.setReturnValue(dormant);
    }
}
