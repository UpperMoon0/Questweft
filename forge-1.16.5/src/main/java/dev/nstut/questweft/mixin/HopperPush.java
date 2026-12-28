package dev.nstut.questweft.mixin;

import dev.nstut.questweft.HopperCommit;
import net.minecraft.tileentity.HopperTileEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = HopperTileEntity.class, remap = false)
public abstract class HopperPush {
    @Inject(method = {"ejectItems", "func_145883_k"}, at = @At("HEAD"), remap = false)
    private void questweft$begin(CallbackInfoReturnable<Boolean> ci) {
        HopperCommit.begin((HopperTileEntity) (Object) this);
    }

    @Inject(method = {"ejectItems", "func_145883_k"}, at = @At("RETURN"), remap = false)
    private void questweft$commit(CallbackInfoReturnable<Boolean> ci) {
        HopperCommit.finish((HopperTileEntity) (Object) this, ci.getReturnValueZ());
    }
}
