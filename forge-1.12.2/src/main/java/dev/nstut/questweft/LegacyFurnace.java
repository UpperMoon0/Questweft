package dev.nstut.questweft;

import dev.nstut.questweft.api.ResourceEvents;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntityFurnace;

public final class LegacyFurnace {
    private final TileEntityFurnace furnace;
    private final ItemStack input;
    private final int before;

    public LegacyFurnace(TileEntityFurnace furnace) {
        this.furnace = furnace;
        input = furnace.getStackInSlot(0).copy();
        before = furnace.getStackInSlot(2).getCount();
    }

    public void commit() {
        ItemStack output = furnace.getStackInSlot(2);
        int amount = output.getCount() - before;
        if (amount <= 0 || input.isEmpty() || furnace.getStackInSlot(0).getCount() != input.getCount() - 1) return;
        ItemStack made = output.copy();
        made.setCount(amount);
        input.setCount(1);
        ResourceEvents.produced(furnace, this, null, input, made);
    }
}
