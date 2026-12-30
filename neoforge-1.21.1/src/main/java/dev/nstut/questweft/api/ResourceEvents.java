package dev.nstut.questweft.api;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import dev.nstut.questweft.ProcessingTask;

/**
 * Server-only committed events. The caller owns the proof of completion and must suppress
 * simulations, retries and cancellations. Reuse the same token object within a tick.
 * An event represents a single kind of evidence. Never infer production from insertion.
 */
public final class ResourceEvents {
    private ResourceEvents() {}

    public static void produced(BlockEntity source, Object token, ResourceLocation recipe, ItemStack input, ItemStack result) {
        if (result == null || result.isEmpty()) return;
        emit(source, token, "item_production", recipe, input, result, null, result.getCount());
    }

    /** One committed operation, including its actual secondary results. Never pass recipe possibilities. */
    public static void producedBatch(BlockEntity source, Object token, ResourceLocation recipe, ItemStack input,
                                     java.util.List<ItemStack> accepted) {
        if (source == null || token == null || input == null || accepted == null || accepted.isEmpty()) return;
        var amounts = quantities(accepted);
        if (!amounts.isEmpty()) ProcessingTask.batch(source, token, recipe, input, amounts);
    }

    /** Credit accepted units once, regardless of how many consumed inputs match. */
    public static void producedRecipeBatch(BlockEntity source, Object operation, ResourceLocation recipe,
                                            java.util.List<ItemStack> inputs, java.util.List<ItemStack> outputs) {
        if (inputs == null || outputs == null) return;
        ProcessingTask.recipeBatch(source, ResourceLocation.parse("questweft:item_production"), operation, recipe,
                recipeSide(inputs), quantities(outputs));
    }

    // A fluid-only side satisfies the wildcard but never a specific item filter.
    static java.util.Map<String, Long> recipeSide(java.util.List<ItemStack> stacks) {
        return stacks.isEmpty() ? java.util.Map.of("", 0L) : quantities(stacks);
    }

    static java.util.Map<String, Long> quantities(java.util.List<ItemStack> accepted) {
        var amounts = new java.util.HashMap<String, Long>();
        for (var stack : accepted) {
            if (stack == null) return java.util.Map.of();
            if (stack.isEmpty()) continue;
            String id = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
            amounts.merge(id, (long) stack.getCount(), Math::addExact);
            amounts.merge("", (long) stack.getCount(), Math::addExact);
        }
        return amounts;
    }

    public static void fluidProduced(BlockEntity source, Object token, ResourceLocation recipe, String fluid, long millibuckets) {
        if (fluid == null || millibuckets <= 0) return;
        var key = ResourceLocation.tryParse(fluid);
        if (key == null || net.minecraft.core.registries.BuiltInRegistries.FLUID.getOptional(key)
                .filter(f -> f != net.minecraft.world.level.material.Fluids.EMPTY).isEmpty()) return;
        emit(source, token, "fluid_production", recipe, ItemStack.EMPTY, ItemStack.EMPTY, key.toString(), millibuckets);
    }

    public static void generated(BlockEntity source, Object token, long fe) {
        emit(source, token, "energy_generation", null, ItemStack.EMPTY, ItemStack.EMPTY, null, fe);
    }

    public static void consumed(BlockEntity source, Object token, long fe) {
        emit(source, token, "energy_consumption", null, ItemStack.EMPTY, ItemStack.EMPTY, null, fe);
    }

    /** Useful FE and supplied FE must cover the same completed conversion. */
    public static void converted(BlockEntity source, Object token, long useful, long supplied) {
        emit(source, token, "efficiency", null, ItemStack.EMPTY, ItemStack.EMPTY, null,
                ProcessingTask.basisPoints(useful, supplied));
    }

    /** Gross accepted item movement. Circulation can count again. */
    public static void transferred(BlockEntity source, Object token, ItemStack accepted) {
        if (accepted == null || accepted.isEmpty()) return;
        emit(source, token, "item_throughput", null, ItemStack.EMPTY, accepted, null, accepted.getCount());
    }

    /** Only for items finally consumed by the destination or irrevocably surrendered to an order. */
    public static void delivered(BlockEntity source, Object token, ItemStack surrendered) {
        if (surrendered == null || surrendered.isEmpty()) return;
        emit(source, token, "item_delivery", null, ItemStack.EMPTY, surrendered, null, surrendered.getCount());
    }

    private static void emit(BlockEntity source, Object token, String type, ResourceLocation recipe, ItemStack input,
                             ItemStack result, String fluid, long amount) {
        if (source == null || token == null || amount <= 0 || input == null) return;
        ProcessingTask.quantity(source, ResourceLocation.parse("questweft:" + type), token, recipe, input, result, fluid, amount);
    }
}
