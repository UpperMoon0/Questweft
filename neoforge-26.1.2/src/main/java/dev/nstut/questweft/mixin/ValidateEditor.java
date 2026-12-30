package dev.nstut.questweft.mixin;

import dev.ftb.mods.ftblibrary.client.config.EditableConfigGroup;
import dev.ftb.mods.ftblibrary.client.config.gui.EditConfigScreen;
import dev.nstut.questweft.Picker;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Intercept before FTB saves any field, sends an edit packet or closes the editor. */
@Mixin(value = EditConfigScreen.class, remap = false)
public abstract class ValidateEditor {
    @Shadow @Final private EditableConfigGroup group;

    @Inject(method = "doAccept", at = @At("HEAD"), cancellable = true)
    private void questweft$checkDraft(CallbackInfo ci) {
        var problem = Picker.error(group);
        if (problem.isEmpty()) return;
        ci.cancel();
        ((EditConfigScreen) (Object) this).openConfirmationModal(problem.get(), () -> {});
    }
}
