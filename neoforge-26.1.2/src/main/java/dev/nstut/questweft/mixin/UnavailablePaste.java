package dev.nstut.questweft.mixin;

import dev.ftb.mods.ftblibrary.client.gui.widget.ContextMenuItem;
import dev.ftb.mods.ftbquests.client.gui.quests.AddTaskButton;
import dev.ftb.mods.ftbquests.quest.task.Task;
import dev.nstut.questweft.UnavailableTask;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import java.util.function.Consumer;

/** Client task copies lack the server-only original settings. */
@Mixin(value = AddTaskButton.PasteTaskMenuItem.class, remap = false)
abstract class UnavailablePaste {
    @Inject(method = "<init>", at = @At("RETURN"))
    private void questweft$disablePaste(Task task, Consumer<?> callback, CallbackInfo ci) {
        if (task instanceof UnavailableTask) ((ContextMenuItem) (Object) this).setEnabled(false);
    }
}
