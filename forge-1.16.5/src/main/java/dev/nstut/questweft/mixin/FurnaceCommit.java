package dev.nstut.questweft.mixin;

import dev.nstut.questweft.api.ResourceEvents;
import net.minecraft.tileentity.AbstractFurnaceTileEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.IRecipe;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.Shadow;
import dev.nstut.questweft.Cooking;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = AbstractFurnaceTileEntity.class, remap = false)
public abstract class FurnaceCommit implements Cooking {
    @Shadow(aliases = "field_214020_l", remap = false) private int cookingProgress;
    @Unique private int questweft$start;
    @Unique private int questweft$last;
    @Unique private boolean questweft$advanced;

    @Inject(method = {"tick", "func_73660_a"}, at = @At("HEAD"), remap = false)
    private void questweft$begin(CallbackInfo ci) {
        questweft$start = cookingProgress;
        questweft$advanced = false;
    }

    @Inject(method = {"tick", "func_73660_a"}, at = @At("RETURN"), remap = false)
    private void questweft$end(CallbackInfo ci) {
        questweft$advanced |= cookingProgress > questweft$start;
        if (questweft$advanced) {
            net.minecraft.world.World level = ((AbstractFurnaceTileEntity) (Object) this).getLevel();
            if (level != null && !level.isClientSide) questweft$last = level.getServer().getTickCount();
        }
    }

    @Override public boolean questweft$cooking(int serverTick) {
        int age = serverTick - questweft$last;
        return questweft$advanced && (age == 0 || age == 1);
    }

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
        questweft$advanced = true;
        ItemStack made = output.copy();
        made.setCount(amount);
        ResourceEvents.produced(furnace, new Object(), recipe.getId(), input, made);
    }
}
