package dev.nstut.questweft.mixin;

import net.minecraft.world.WorldlyContainer;
import net.minecraftforge.items.wrapper.SidedInvWrapper;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(value = SidedInvWrapper.class, remap = false)
public interface SidedInventory {
    @Accessor("inv") WorldlyContainer questweft$inventory();
}
