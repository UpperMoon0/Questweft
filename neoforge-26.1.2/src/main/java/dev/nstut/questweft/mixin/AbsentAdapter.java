package dev.nstut.questweft.mixin;

import dev.ftb.mods.ftbquests.quest.task.TaskType;
import dev.nstut.questweft.UnavailableTask;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = TaskType.class, remap = false)
abstract class AbsentAdapter {
    @Inject(method = "getOrThrow", at = @At("HEAD"), cancellable = true)
    private static void questweft$missing(String name, CallbackInfoReturnable<TaskType> result) {
        var type = UnavailableTask.fallback(name);
        if (type != null) result.setReturnValue(type);
    }
}
