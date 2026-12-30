package dev.nstut.questweft.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.ftb.mods.ftbquests.quest.reward.Reward;
import dev.nstut.questweft.SharedClaims;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = Reward.class, remap = false)
abstract class ApprovedReward {
    @WrapOperation(method = "tryClaim", at = @At(value = "INVOKE",
            target = "Ldev/ftb/mods/ftbquests/quest/reward/Reward;claim(Lnet/minecraft/server/level/ServerPlayer;Z)Z"))
    private boolean questweft$approved(Reward reward, ServerPlayer player, boolean notify, Operation<Boolean> original) {
        return SharedClaims.grant(reward, player, () -> original.call(reward, player, notify));
    }
}
