package dev.nstut.questweft.mixin;

import dev.ftb.mods.ftbquests.quest.TeamData;
import dev.ftb.mods.ftbquests.quest.reward.Reward;
import dev.nstut.questweft.SharedClaims;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = TeamData.class, remap = false)
abstract class SharedClaim {
    @Inject(method = "claimReward(Lnet/minecraft/server/level/ServerPlayer;Ldev/ftb/mods/ftbquests/quest/reward/Reward;ZJ)V",
            at = @At("HEAD"), cancellable = true)
    private void questweft$claim(ServerPlayer player, Reward reward, boolean notify, long when, CallbackInfo ci) {
        if (SharedClaims.intercept((TeamData) (Object) this, player, reward, notify, when)) ci.cancel();
    }
}
