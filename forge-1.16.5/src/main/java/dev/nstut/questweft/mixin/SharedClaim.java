package dev.nstut.questweft.mixin;

import dev.ftb.mods.ftbquests.quest.TeamData;
import dev.ftb.mods.ftbquests.quest.reward.Reward;
import dev.nstut.questweft.SharedClaims;
import net.minecraft.entity.player.ServerPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = TeamData.class, remap = false)
abstract class SharedClaim {
    private static final String CLAIM = "claimReward(Lnet/minecraft/entity/player/ServerPlayerEntity;Ldev/ftb/mods/ftbquests/quest/reward/Reward;Z)V";

    @Inject(method = CLAIM, at = @At("HEAD"), cancellable = true)
    private void questweft$check(ServerPlayerEntity player, Reward reward, boolean notify, CallbackInfo ci) {
        if (!SharedClaims.allowed((TeamData) (Object) this, player, reward)) ci.cancel();
    }

    @Redirect(method = CLAIM, at = @At(value = "INVOKE",
            target = "Ldev/ftb/mods/ftbquests/quest/reward/Reward;claim(Lnet/minecraft/entity/player/ServerPlayerEntity;Z)V"))
    private void questweft$approved(Reward reward, ServerPlayerEntity player, boolean notify) {
        SharedClaims.grant((TeamData) (Object) this, player, reward, notify);
    }
}
