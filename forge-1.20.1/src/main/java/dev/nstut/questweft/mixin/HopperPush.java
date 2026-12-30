package dev.nstut.questweft.mixin;

import dev.nstut.questweft.HopperCommit;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = HopperBlockEntity.class, remap = false)
public abstract class HopperPush {
    @Inject(method = "ejectItems", at = @At("HEAD"), remap = false)
    private static void questweft$begin(net.minecraft.world.level.Level level, net.minecraft.core.BlockPos pos,
            net.minecraft.world.level.block.state.BlockState state, HopperBlockEntity hopper, CallbackInfoReturnable<Boolean> ci) {
        HopperCommit.begin(hopper);
    }

    @Inject(method = "ejectItems", at = @At("RETURN"), remap = false)
    private static void questweft$commit(net.minecraft.world.level.Level level, net.minecraft.core.BlockPos pos,
            net.minecraft.world.level.block.state.BlockState state, HopperBlockEntity hopper, CallbackInfoReturnable<Boolean> ci) {
        HopperCommit.finish(hopper, ci.getReturnValueZ());
    }
}
