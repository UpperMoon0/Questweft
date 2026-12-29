package dev.nstut.questweft.mixin;

import dev.ftb.mods.ftblibrary.config.ConfigGroup;
import dev.nstut.questweft.EditorDraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = ConfigGroup.class, remap = false)
abstract class EditorSave {
    // Check the entire tree before FTB invokes any setter or sends the quest edit packet.
    @Inject(method = "save", at = @At("HEAD"), cancellable = true)
    private void questweft$validate(boolean accepted, CallbackInfo ci) {
        if (accepted && EditorDraft.invalid((ConfigGroup) (Object) this)) ci.cancel();
    }
}
