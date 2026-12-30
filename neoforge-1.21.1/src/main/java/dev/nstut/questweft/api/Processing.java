package dev.nstut.questweft.api;

import dev.ftb.mods.ftblibrary.icon.Icon;
import dev.ftb.mods.ftbquests.quest.task.TaskTypes;
import dev.nstut.questweft.ProcessingTask;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;

/** For committed processing only. Never publish simulations, recipe matches or inventory transfers. */
public final class Processing {
    private Processing() {}

    private static final java.util.Set<ResourceLocation> NO_RECIPE = new java.util.HashSet<>();

    /** Register a committed operation with item input and output but no observable recipe ID. */
    public static void registerWithoutRecipe(String id, String icon) {
        register(id, icon);
        NO_RECIPE.add(ResourceLocation.parse(id));
    }

    public static boolean withoutRecipe(ResourceLocation id) { return NO_RECIPE.contains(id); }

    public static void register(String id, String icon) {
        ResourceLocation key = ResourceLocation.parse(id);
        if (TaskTypes.TYPES.containsKey(key)) throw new IllegalStateException("Duplicate task " + id);
        TaskTypes.register(key, (taskId, quest) -> new ProcessingTask(taskId, quest, key), () -> Icon.getIcon(icon));
    }

    /** Output filters are independent of counting units. One job can deliver many items or mB. */
    public record Output(boolean fluid, boolean jobs) {
        public String unit() {
            return jobs ? "questweft.observe.jobs" : fluid
                    ? "questweft.metric.questweft.fluid.unit" : "questweft.metric.questweft.items.unit";
        }
    }

    private static final java.util.Map<ResourceLocation, Output> OUTPUTS = new java.util.HashMap<>();

    public static Output output(ResourceLocation id) { return OUTPUTS.get(id); }

    public static void registerOutput(String id, String icon, boolean fluid) {
        registerOutput(id, icon, fluid, false);
    }

    public static void registerOutput(String id, String icon, boolean fluid, boolean jobs) {
        register(id, icon);
        OUTPUTS.put(ResourceLocation.parse(id), new Output(fluid, jobs));
    }

    private static final java.util.Map<ResourceLocation, Boolean> CHEMICALS = new java.util.HashMap<>();

    public static void registerChemical(String id, String icon,
            java.util.function.Supplier<java.util.Map<String, net.minecraft.network.chat.Component>> options) {
        registerChemical(id, icon, options, false);
    }

    /** A native chemical quantity in mB, optionally with a consumed item. */
    public static void registerChemical(String id, String icon,
            java.util.function.Supplier<java.util.Map<String, net.minecraft.network.chat.Component>> options, boolean input) {
        register(id, icon);
        CHEMICALS.put(ResourceLocation.parse(id), input);
        EditorRules.choices(id, options);
    }

    public static boolean chemical(ResourceLocation id) { return CHEMICALS.containsKey(id); }
    public static boolean chemicalInput(ResourceLocation id) { return CHEMICALS.getOrDefault(id, false); }

    /** Publish committed units only. For a job use one per completed root order. */
    public static void recordFluid(BlockEntity source, String id, Object operation, String fluidId, long amount) {
        if (source == null || fluidId == null || amount <= 0) return;
        var key = ResourceLocation.parse(id);
        var output = output(key);
        var fluid = ResourceLocation.tryParse(fluidId);
        if (output == null || !output.fluid || output.jobs && amount != 1 || fluid == null
                || net.minecraft.core.registries.BuiltInRegistries.FLUID.getOptional(fluid)
                .filter(f -> f != net.minecraft.world.level.material.Fluids.EMPTY).isEmpty()) return;
        ProcessingTask.quantity(source, key, operation, null, ItemStack.EMPTY, ItemStack.EMPTY, fluid.toString(), amount);
    }

    /** One committed operation with several accepted output stacks. Never report possible drops. */
    public static void recordBatch(BlockEntity source, String id, Object operation, java.util.List<ItemStack> moved) {
        if (source == null || operation == null || moved == null || moved.isEmpty()) return;
        var key = ResourceLocation.parse(id);
        var rule = output(key);
        if (rule == null || rule.fluid || rule.jobs) return;
        var amounts = ResourceEvents.quantities(moved);
        if (!amounts.isEmpty()) ProcessingTask.outputBatch(source, key, operation, amounts);
    }

    /** The stack identifies the resource. The committed quantity may exceed a stack. */
    public static void recordQuantity(BlockEntity source, String id, Object operation, ItemStack item, long amount) {
        if (source == null || item == null || item.isEmpty() || amount <= 0) return;
        var key = ResourceLocation.parse(id);
        var output = output(key);
        if (output == null || output.fluid || output.jobs && amount != 1) return;
        ProcessingTask.quantity(source, key, operation, null, ItemStack.EMPTY, item, null, amount);
    }

    /** Register an exclusive, cumulative order. Ordinary record calls cannot advance this task. */
    public static void registerSurrender(String id, String icon) {
        ResourceLocation key = ResourceLocation.parse(id);
        if (TaskTypes.TYPES.containsKey(key)) throw new IllegalStateException("Duplicate task " + id);
        TaskTypes.register(key, (taskId, quest) -> new ProcessingTask(taskId, quest, key, true), () -> Icon.getIcon(icon));
    }

    /**
     * Use a dedicated operation token. Reuse in another provider or team in this tick is rejected.
     * Offer a homogeneous batch from an explicitly linked source to a single exact order.
     * The callback must recheck and remove exactly the offered batch synchronously or return
     * false without mutation. It must never edit quests, change bindings or submit other events.
     * Returns false without invoking the callback for absent, ambiguous or oversized orders.
     * Persist a random UUID before the first call and reuse it for the same payment across restarts.
     * Other tokens retain only tick-local identity. An exception can leave an unresolved debit.
     * Do not retry a failed operation with a fresh token. Review /questweft receipts first.
     */
    public static boolean surrender(BlockEntity source, String id, Object operation, ItemStack offered,
                                    java.util.function.BooleanSupplier consume) {
        return ProcessingTask.surrender(source, ResourceLocation.parse(id), operation, offered, consume);
    }

    /** One committed operation. Any consumed input and any actual result may satisfy the respective filters. */
    public static void recordRecipeBatch(BlockEntity source, String id, Object operation, ResourceLocation recipe,
                                         java.util.List<ItemStack> inputs, java.util.List<ItemStack> outputs) {
        ResourceLocation key = ResourceLocation.tryParse(id);
        if (key == null || key.getNamespace().equals("questweft") && key.getPath().equals("item_production")
                || inputs == null || outputs == null || inputs.isEmpty() && outputs.isEmpty()) return;
        ProcessingTask.recipeBatch(source, key, operation, recipe, ResourceEvents.recipeSide(inputs), ResourceEvents.recipeSide(outputs));
    }

    /** Use the same operation object for all notifications of one completion in this server tick. */
    public static void record(BlockEntity source, String id, Object operation, @org.jetbrains.annotations.Nullable ResourceLocation recipe,
                              ItemStack input, ItemStack output) {
        ProcessingTask.record(source, ResourceLocation.parse(id), operation, recipe, input, output);
    }
}
