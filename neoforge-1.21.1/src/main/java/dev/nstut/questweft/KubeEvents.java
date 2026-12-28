package dev.nstut.questweft;

import dev.nstut.questweft.api.ResourceEvents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;

/** Only trusted server scripts should supply committed operation evidence. */
public final class KubeEvents {
    public Object token() { return new Object(); }

    public long units(double value) {
        if (!(value >= 0 && value <= 9007199254740991D) || Math.floor(value) != value)
            throw new IllegalArgumentException("Expected an exact nonnegative JavaScript integer");
        return (long) value;
    }

    public void produced(BlockEntity source, Object token, ResourceLocation recipe, ItemStack input, ItemStack result) {
        ResourceEvents.produced(source, token, recipe, input, result);
    }

    public void fluidProduced(BlockEntity source, Object token, ResourceLocation recipe, String fluid, double amount) {
        ResourceEvents.fluidProduced(source, token, recipe, fluid, units(amount));
    }

    public void generated(BlockEntity source, Object token, double fe) {
        ResourceEvents.generated(source, token, units(fe));
    }

    public void consumed(BlockEntity source, Object token, double fe) {
        ResourceEvents.consumed(source, token, units(fe));
    }

    public void converted(BlockEntity source, Object token, double useful, double supplied) {
        ResourceEvents.converted(source, token, units(useful), units(supplied));
    }

    public void transferred(BlockEntity source, Object token, ItemStack accepted) {
        ResourceEvents.transferred(source, token, accepted);
    }

    public void delivered(BlockEntity source, Object token, ItemStack surrendered) {
        ResourceEvents.delivered(source, token, surrendered);
    }
}
