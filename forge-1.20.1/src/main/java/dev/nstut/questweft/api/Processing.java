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

    public static void register(String id, String icon) {
        ResourceLocation key = ResourceLocation.parse(id);
        if (TaskTypes.TYPES.containsKey(key)) throw new IllegalStateException("Duplicate task " + id);
        TaskTypes.register(key, (taskId, quest) -> new ProcessingTask(taskId, quest, key), () -> Icon.getIcon(icon));
    }

    private static final java.util.Set<ResourceLocation> RESOURCES = new java.util.HashSet<>();

    /** Reserve a resource type for ResourceEvents rather than generic operation reports. */
    public static void registerResource(String id, String icon) {
        register(id, icon);
        RESOURCES.add(ResourceLocation.parse(id));
    }

    private static final java.util.Set<ResourceLocation> UNITS = new java.util.HashSet<>();
    private static final java.util.Set<ResourceLocation> FLUIDS = new java.util.HashSet<>();

    /** Register a separate task type for committed item quantities, not operation counts. */
    public static void registerUnits(String id, String icon) {
        register(id, icon);
        UNITS.add(ResourceLocation.parse(id));
    }

    /** Register a separate task type for committed millibuckets, with a fluid output selector. */
    public static void registerFluid(String id, String icon) {
        register(id, icon);
        FLUIDS.add(ResourceLocation.parse(id));
    }

    private static final java.util.Set<ResourceLocation> FLUID_JOBS = new java.util.HashSet<>();

    /** A completed job can be filtered by pattern and fluid, independently of delivered volume. */
    public static void registerFluidJobs(String id, String icon) {
        registerFluid(id, icon);
        FLUID_JOBS.add(ResourceLocation.parse(id));
    }

    public static boolean isFluidJob(ResourceLocation key) { return FLUID_JOBS.contains(key); }
    public static boolean isFluid(ResourceLocation key) { return FLUIDS.contains(key); }
    public static boolean isUnits(ResourceLocation key) { return UNITS.contains(key); }

    /** Use the same token as record for a distinct quantity task on the same completion. */
    public static void recordUnits(BlockEntity source, String id, Object operation, ResourceLocation recipe,
                                   ItemStack input, ItemStack output) {
        ResourceLocation key = ResourceLocation.parse(id);
        if (!isUnits(key) || source == null || input == null || output == null || output.isEmpty()) return;
        ProcessingTask.quantity(source, key, operation, recipe, input, output, null, output.getCount());
    }

    /** Report positive executed millibuckets or one confirmed job for registerFluidJobs. Use separate IDs for transport and production. */
    public static void recordFluid(BlockEntity source, String id, Object operation, ResourceLocation recipe,
                                   String fluid, long millibuckets) {
        ResourceLocation key = ResourceLocation.parse(id);
        if (!isFluid(key) || isFluidJob(key) && millibuckets != 1 || source == null || fluid == null || millibuckets <= 0) return;
        var resource = ResourceLocation.tryParse(fluid);
        if (resource == null || net.minecraft.core.registries.BuiltInRegistries.FLUID.getOptional(resource)
                .filter(value -> value != net.minecraft.world.level.material.Fluids.EMPTY).isEmpty()) return;
        ProcessingTask.quantity(source, key, operation, recipe, ItemStack.EMPTY, ItemStack.EMPTY,
                resource.toString(), millibuckets);
    }

    private static final java.util.Set<ResourceLocation> CHEMICALS = new java.util.HashSet<>();

    /** Pair with EditorRules.chemicalOutput for the chemical registry and optional choices. */
    public static void registerChemical(String id, String icon) {
        registerResource(id, icon);
        CHEMICALS.add(ResourceLocation.parse(id));
    }

    public static boolean isChemical(ResourceLocation key) { return CHEMICALS.contains(key); }

    public static void recordChemical(BlockEntity source, String id, Object operation, String chemicalId, long amount) {
        recordChemical(source, id, operation, chemicalId, amount, ItemStack.EMPTY);
    }

    public static void recordChemical(BlockEntity source, String id, Object operation, String chemicalId,
                                      long amount, ItemStack input) {
        var key = ResourceLocation.parse(id);
        if (isChemical(key) && input != null)
            ProcessingTask.quantity(source, key, operation, null, input, ItemStack.EMPTY, chemicalId, amount);
    }

    /** All committed stacks from one transaction use one eligibility snapshot. */
    public static void recordBatch(BlockEntity source, String id, Object operation, java.util.List<ItemStack> moved) {
        if (source == null || operation == null || moved == null || moved.isEmpty()) return;
        var key = ResourceLocation.parse(id);
        var rule = output(key);
        if (!isUnits(key) && (rule == null || rule.fluid || rule.jobs)) return;
        var amounts = ResourceEvents.quantities(moved);
        if (!amounts.isEmpty()) ProcessingTask.outputBatch(source, key, operation, amounts);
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

    /** The stack identifies the resource. The committed quantity may exceed a stack. */
    public static void recordQuantity(BlockEntity source, String id, Object operation, ItemStack item, long amount) {
        if (source == null || item == null || item.isEmpty() || amount <= 0) return;
        var key = ResourceLocation.parse(id);
        var output = output(key);
        if (output == null || output.fluid || output.jobs && amount != 1) return;
        ProcessingTask.quantity(source, key, operation, null, ItemStack.EMPTY, item, null, amount);
    }

    private record Route(ResourceLocation first, ResourceLocation last) {}
    private static final java.util.Map<ResourceLocation, Route> ROUTES = new java.util.HashMap<>();

    /** Two committed recipes with one upstream lot handed directly to a second linked machine. */
    public static void registerRoute(String id, String icon, ResourceLocation first, ResourceLocation last) {
        var route = new Route(java.util.Objects.requireNonNull(first), java.util.Objects.requireNonNull(last));
        register(id, icon);
        ROUTES.put(ResourceLocation.parse(id), route);
    }

    /** Capture immediately at commit. The provider must attest the same physical handoff token. */
    public static final class Stage {
        private final BlockEntity machine;
        private final Object handoff;
        private final ResourceLocation recipe;
        private final ItemStack input, result;
        private final int tick;
        private final java.util.UUID owner;

        private Stage(BlockEntity machine, Object handoff, ResourceLocation recipe, ItemStack input, ItemStack result, int tick) {
            this.machine = machine;
            this.handoff = handoff;
            this.recipe = recipe;
            this.input = input.copy();
            this.result = result.copy();
            this.tick = tick;
            this.owner = ProcessingTask.linkedOwner(machine);
        }
    }

    public static Stage committedStage(BlockEntity machine, Object handoff, ResourceLocation recipe,
                                       ItemStack input, ItemStack result) {
        if (machine == null || !(machine.getLevel() instanceof net.minecraft.server.level.ServerLevel level)
                || !level.getServer().isSameThread() || machine.isRemoved() || handoff == null || recipe == null
                || input == null || input.isEmpty() || result == null || result.isEmpty()) return null;
        return new Stage(machine, handoff, recipe, input, result, level.getServer().getTickCount());
    }

    /** Same tick only. The second machine is the task target. A partial or transformed handoff fails closed. */
    public static void recordRoute(String id, Stage first, Stage last) {
        var key = ResourceLocation.parse(id);
        var route = ROUTES.get(key);
        if (route == null || first == null || last == null || first.machine == last.machine
                || first.handoff != last.handoff || first.tick != last.tick
                || !route.first.equals(first.recipe) || !route.last.equals(last.recipe)
                || !(last.machine.getLevel() instanceof net.minecraft.server.level.ServerLevel level)
                || !level.getServer().isSameThread() || level.getServer().getTickCount() != last.tick
                || first.machine.getLevel() != level || !ItemStack.matches(first.result, last.input)
                || first.owner == null || !first.owner.equals(last.owner)
                || !first.owner.equals(ProcessingTask.linkedOwner(first.machine))
                || !first.owner.equals(ProcessingTask.linkedOwner(last.machine))) return;
        ProcessingTask.quantity(last.machine, key, last.handoff, last.recipe, first.input, last.result, null, 1);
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

    /** Use the same operation object for all notifications of one completion in this server tick. */
    public static void record(BlockEntity source, String id, Object operation, @org.jetbrains.annotations.Nullable ResourceLocation recipe,
                              ItemStack input, ItemStack output) {
        ResourceLocation key = ResourceLocation.parse(id);
        if (RESOURCES.contains(key) || ROUTES.containsKey(key) || Processing.output(key) != null
                || isUnits(key) || isFluid(key)) return;
        ProcessingTask.record(source, key, operation, recipe, input, output);
    }
}
