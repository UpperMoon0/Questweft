package dev.nstut.questweft;

import dev.nstut.questweft.api.ResourceEvents;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ResourceLocation;

/** Only trusted server scripts should supply committed operation evidence. */
public final class KubeEvents {
    public Object token() { return new Object(); }

    public ResourceLocation recipe(String id) {
        if (id == null || !id.matches("[a-z0-9_.-]+:[a-z0-9_./-]+")) throw new IllegalArgumentException("Expected mod:id");
        return new ResourceLocation(id);
    }

    public long basisPoints(double useful, double supplied) {
        return ProcessingTask.basisPoints(units(useful), units(supplied));
    }

    public long units(double value) {
        if (!(value >= 0 && value <= 9007199254740991D) || Math.floor(value) != value)
            throw new IllegalArgumentException("Expected an exact nonnegative JavaScript integer");
        return (long) value;
    }

    public void produced(TileEntity source, Object token, ResourceLocation recipe, ItemStack input, ItemStack result) {
        ResourceEvents.produced(source, token, recipe, input, result);
    }

    public void fluidProduced(TileEntity source, Object token, ResourceLocation recipe, String fluid, double amount) {
        ResourceEvents.fluidProduced(source, token, recipe, fluid, units(amount));
    }

    public void generated(TileEntity source, Object token, double fe) {
        ResourceEvents.generated(source, token, units(fe));
    }

    public void consumed(TileEntity source, Object token, double fe) {
        ResourceEvents.consumed(source, token, units(fe));
    }

    public void converted(TileEntity source, Object token, double useful, double supplied) {
        ResourceEvents.converted(source, token, units(useful), units(supplied));
    }

    public void transferred(TileEntity source, Object token, ItemStack accepted) {
        ResourceEvents.transferred(source, token, accepted);
    }

    public void delivered(TileEntity source, Object token, ItemStack surrendered) {
        ResourceEvents.delivered(source, token, surrendered);
    }
}
