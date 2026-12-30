package dev.nstut.questweft;

import dev.nstut.questweft.api.ResourceEvents;
import net.minecraft.util.ResourceLocation;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;

/** Only trusted server scripts should supply committed operation evidence. */
public final class KubeEvents {
    public Object token() { return new Object(); }

    public long units(double value) {
        if (!(value >= 0 && value <= 9007199254740991D) || Math.floor(value) != value)
            throw new IllegalArgumentException("Expected an exact nonnegative JavaScript integer");
        return (long) value;
    }

    /** One completed operation of an integration's registered processing task. */
    public void record(TileEntity source, String id, Object token, ResourceLocation recipe, ItemStack input, ItemStack output) {
        if (source == null || token == null || id == null || ResourceLocation.tryParse(id) == null
                || input == null || output == null) return;
        dev.nstut.questweft.api.Processing.record(source, id, token, recipe, input, output);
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
