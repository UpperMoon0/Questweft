package dev.nstut.questweft.mixin;

import dev.ftb.mods.ftbquests.quest.reward.ItemReward;
import dev.nstut.questweft.SharedClaims;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** FTB splits the rolled reward before giving it through Architectury. Observe every split unchanged. */
@Mixin(value = ItemReward.class, remap = false)
abstract class ItemGrant {
    @ModifyArg(method = "claim", index = 1, at = @At(value = "INVOKE",
            target = "Ldev/architectury/hooks/item/ItemStackHooks;copyWithCount(Lnet/minecraft/world/item/ItemStack;I)Lnet/minecraft/world/item/ItemStack;"))
    private int questweft$quantity(int count) {
        SharedClaims.offered((ItemReward) (Object) this, count);
        return count;
    }
}
