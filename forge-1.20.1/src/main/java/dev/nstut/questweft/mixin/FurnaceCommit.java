package dev.nstut.questweft.mixin;

import dev.nstut.questweft.api.ResourceEvents;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = AbstractFurnaceBlockEntity.class, remap = false)
public abstract class FurnaceCommit {
    @Unique private int questweft$before;

    @Unique private Item questweft$input;
    @Unique private int questweft$units;

    @Inject(method = {"serverTick", "m_155013_"}, at = @At("HEAD"), remap = false)
    private static void questweft$capture(Level level, BlockPos pos, BlockState state,
                                          AbstractFurnaceBlockEntity furnace, CallbackInfo ci) {
        FurnaceCommit self = (FurnaceCommit) (Object) furnace;
        ItemStack input = furnace.getItem(0);
        self.questweft$input = input.isEmpty() ? null : input.getItem();
        self.questweft$units = input.getCount();
        self.questweft$before = furnace.getItem(2).getCount();
    }

    @Inject(method = {"serverTick", "m_155013_"}, at = @At("RETURN"), remap = false)
    private static void questweft$clear(Level level, BlockPos pos, BlockState state,
                                        AbstractFurnaceBlockEntity furnace, CallbackInfo ci) {
        ((FurnaceCommit) (Object) furnace).questweft$input = null;
    }

    @Inject(method = {"setRecipeUsed", "m_6029_"}, at = @At("RETURN"), remap = false)
    private void questweft$commit(Recipe<?> recipe, CallbackInfo ci) {
        AbstractFurnaceBlockEntity furnace = (AbstractFurnaceBlockEntity) (Object) this;
        Item item = questweft$input;
        questweft$input = null;
        if (recipe == null || item == null || furnace.getItem(0).getCount() != questweft$units - 1) return;
        ItemStack input = new ItemStack(item);
        ItemStack output = furnace.getItem(2);
        int amount = output.getCount() - questweft$before;
        if (amount <= 0) return;
        ItemStack made = output.copy();
        made.setCount(amount);
        Object commit = new Object();
        ResourceEvents.produced(furnace, commit, recipe.getId(), input, made);
        ResourceEvents.ingredientConsumed(furnace, commit, recipe.getId(), input, made);
    }
}
