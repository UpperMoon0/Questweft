package dev.nstut.questweft.mixin;

import dev.nstut.questweft.api.ResourceEvents;
import net.minecraft.tileentity.AbstractFurnaceTileEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.IRecipe;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = AbstractFurnaceTileEntity.class, remap = false)
public abstract class FurnaceCommit {
    @Unique private int questweft$before;

    @Unique private ItemStack questweft$input;

    @Inject(method = {"burn", "func_214007_c"}, at = @At("HEAD"), remap = false)
    private void questweft$capture(IRecipe<?> recipe, CallbackInfo ci) {
        AbstractFurnaceTileEntity furnace = (AbstractFurnaceTileEntity) (Object) this;
        questweft$input = furnace.getItem(0).copy();
        questweft$before = furnace.getItem(2).getCount();
    }

    @Inject(method = {"burn", "func_214007_c"}, at = @At("RETURN"), remap = false)
    private void questweft$commit(IRecipe<?> recipe, CallbackInfo ci) {
        AbstractFurnaceTileEntity furnace = (AbstractFurnaceTileEntity) (Object) this;
        ItemStack input = questweft$input;
        questweft$input = null;
        if (recipe == null || input == null || input.isEmpty()
                || furnace.getItem(0).getCount() != input.getCount() - 1) return;
        input.setCount(1);
        ItemStack output = furnace.getItem(2);
        int amount = output.getCount() - questweft$before;
        if (amount <= 0) return;
        ItemStack made = output.copy();
        made.setCount(amount);
        ResourceEvents.produced(furnace, new Object(), recipe.getId(), input, made);
    }
}
