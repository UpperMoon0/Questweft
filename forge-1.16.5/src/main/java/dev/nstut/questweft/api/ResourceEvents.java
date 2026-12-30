package dev.nstut.questweft.api;

import net.minecraft.util.ResourceLocation;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import dev.nstut.questweft.ProcessingTask;

/**
 * Server-only committed events. The caller owns the proof of completion and must suppress
 * simulations, retries and cancellations. Reuse the same token object within a tick.
 * An event represents a single kind of evidence. Never infer production from insertion.
 */
public final class ResourceEvents {
    private ResourceEvents() {}

    public static void produced(TileEntity source, Object token, ResourceLocation recipe, ItemStack input, ItemStack result) {
        if (result == null || result.isEmpty()) return;
        emit(source, token, "item_production", recipe, input, result, null, result.getCount());
    }

    public static void fluidProduced(TileEntity source, Object token, ResourceLocation recipe, String fluid, long millibuckets) {
        if (fluid == null || fluid.isEmpty() || millibuckets <= 0) return;
        ResourceLocation key = ResourceLocation.tryParse(fluid);
        if (key == null || !key.toString().equals(fluid)) return;
        net.minecraft.fluid.Fluid type = net.minecraftforge.registries.ForgeRegistries.FLUIDS.getValue(key);
        if (type == null || type == net.minecraft.fluid.Fluids.EMPTY) return;
        emit(source, token, "fluid_production", recipe, ItemStack.EMPTY, ItemStack.EMPTY, fluid, millibuckets);
    }

    public static void generated(TileEntity source, Object token, long fe) {
        emit(source, token, "energy_generation", null, ItemStack.EMPTY, ItemStack.EMPTY, null, fe);
    }

    public static void consumed(TileEntity source, Object token, long fe) {
        emit(source, token, "energy_consumption", null, ItemStack.EMPTY, ItemStack.EMPTY, null, fe);
    }

    /** Useful FE and supplied FE must cover the same completed conversion. */
    public static void converted(TileEntity source, Object token, long useful, long supplied) {
        emit(source, token, "efficiency", null, ItemStack.EMPTY, ItemStack.EMPTY, null,
                ProcessingTask.basisPoints(useful, supplied));
    }

    /** Gross accepted item movement. Circulation can count again. */
    public static void transferred(TileEntity source, Object token, ItemStack accepted) {
        if (accepted == null || accepted.isEmpty()) return;
        emit(source, token, "item_throughput", null, ItemStack.EMPTY, accepted, null, accepted.getCount());
    }

    /** Only for items finally consumed by the destination or irrevocably surrendered to an order. */
    public static void delivered(TileEntity source, Object token, ItemStack surrendered) {
        if (surrendered == null || surrendered.isEmpty()) return;
        emit(source, token, "item_delivery", null, ItemStack.EMPTY, surrendered, null, surrendered.getCount());
    }

    private static void emit(TileEntity source, Object token, String type, ResourceLocation recipe, ItemStack input,
                             ItemStack result, String fluid, long amount) {
        if (source == null || token == null || amount <= 0 || input == null) return;
        ProcessingTask.quantity(source, new ResourceLocation("questweft:" + type), token, recipe, input, result, fluid, amount);
    }
}
