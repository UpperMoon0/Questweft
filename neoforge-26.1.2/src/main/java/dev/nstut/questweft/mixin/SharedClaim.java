package dev.nstut.questweft.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.ftb.mods.ftbquests.quest.TeamData;
import dev.ftb.mods.ftbquests.quest.reward.Reward;
import dev.nstut.questweft.SharedClaims;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(value = TeamData.class, remap = false)
abstract class SharedClaim {
    @WrapMethod(method = "claimReward(Lnet/minecraft/server/level/ServerPlayer;Ldev/ftb/mods/ftbquests/quest/reward/Reward;ZJ)V")
    private void questweft$claim(ServerPlayer player, Reward reward, boolean notify, long when, Operation<Void> original) {
        SharedClaims.run((TeamData) (Object) this, player, reward, when, () -> original.call(player, reward, notify, when));
    }
}
