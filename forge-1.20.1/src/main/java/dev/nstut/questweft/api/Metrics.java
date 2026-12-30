package dev.nstut.questweft.api;

import dev.ftb.mods.ftblibrary.icon.Icon;
import dev.ftb.mods.ftbquests.quest.task.TaskTypes;
import dev.nstut.questweft.MeasurementTask;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.entity.BlockEntity;

/** Register on the main thread via FMLCommonSetupEvent.enqueueWork. */
public final class Metrics {
    private Metrics() {}

    /** Public reasons only. Never include inventories, positions or provider state in diagnostics. */
    public enum Failure { UNKNOWN, NETWORK, STRUCTURE, FILTER }
    public record Result<T>(T value, Failure reason) {}

    private static final class Scope {
        Failure reason = Failure.UNKNOWN;
    }
    private static final ThreadLocal<Scope> scope = new ThreadLocal<>();

    /** Capture one identity resolution or probe read, including nested reads and exceptional exits. */
    public static <T> Result<T> inspect(java.util.function.Supplier<T> operation) {
        Scope outer = scope.get();
        Scope current = new Scope();
        scope.set(current);
        try {
            T value = operation.get();
            return new Result<>(value, current.reason);
        } finally {
            if (outer == null) scope.remove();
            else scope.set(outer);
        }
    }

    /** Report a missing identity to a surrounding inspection. Ordinary callers still receive null. */
    public static <T> T absent(Failure reason) {
        Scope current = scope.get();
        if (current != null) current.reason = java.util.Objects.requireNonNull(reason);
        return null;
    }

    /** Report a failed read while preserving the original probe contract. */
    public static long unavailable(Failure reason) {
        absent(reason);
        return -1;
    }

    @FunctionalInterface
    public interface Probe {
        /** Read a server snapshot without mutating the world. Return -1 when unavailable. */
        long read(BlockEntity target, String filter);
    }

    /** Deduplicate shared physical parts across this evaluation. Use stable equality keys.
     * Return -2 for a duplicate view and -1 for unknown. Add keys only for measured parts. */
    public interface MultiProbe extends Probe {
        long readUnique(BlockEntity target, String filter, java.util.Set<Object> seen);
        /** Finish one SUM evaluation, for example by dividing unique used and capacity totals. */
        default long finish(java.util.Set<Object> seen, long sum) { return sum; }
        @Override default long read(BlockEntity target, String filter) {
            return readUnique(target, filter, new java.util.HashSet<>());
        }
    }

    /** Common setup only. All fields are optional extensions to the existing probe model. */
    public record Presentation(int interval, java.util.function.LongFunction<net.minecraft.network.chat.Component> quantity) {
        public Presentation {
            // Limit intervals to the lifetime of an outstanding hover request.
            if (interval < 1 || interval > 20) throw new IllegalArgumentException("Expected 1..20 ticks");
            java.util.Objects.requireNonNull(quantity);
        }
    }

    private static final java.util.Map<ResourceLocation, Presentation> displays = new java.util.HashMap<>();

    public static void present(String id, Presentation display) {
        var key = ResourceLocation.parse(id);
        if (!identities.containsKey(key)) throw new IllegalArgumentException("Register the metric first: " + id);
        if (displays.putIfAbsent(key, java.util.Objects.requireNonNull(display)) != null)
            throw new IllegalStateException("Duplicate presentation for " + id);
    }

    public static Presentation presentation(ResourceLocation key) { return displays.get(key); }

    /** Register a binary machine, network or structure condition. A null identity means unavailable.
     * Resolve the same live identity for every endpoint of one logical machine.
     * The detector is invoked only for applicable endpoints. */
    public static void registerCondition(String id, String icon,
            java.util.function.Function<BlockEntity, Object> identity,
            java.util.function.BiPredicate<BlockEntity, String> detector, EditorRules.Rule filter) {
        java.util.Objects.requireNonNull(detector);
        java.util.Objects.requireNonNull(filter);
        if (TaskTypes.TYPES.containsKey(ResourceLocation.parse(id))) throw new IllegalStateException("Duplicate task " + id);
        java.util.Objects.requireNonNull(identity);
        EditorRules.register(id, filter.kind(), filter.optional(), filter.sided(), filter.error(), filter.accepts());
        EditorRules.flag(id);
        register(id, icon, (entity, value) -> {
            if (!filter.problem(value).isEmpty()) return unavailable(Failure.FILTER);
            return detector.test(entity, value) ? 1 : 0;
        }, identity);
    }

    public static void register(String id, String icon, Probe probe) {
        register(id, icon, probe, entity -> entity);
    }

    private static final java.util.Map<ResourceLocation, java.util.function.Function<BlockEntity,Object>> identities = new java.util.HashMap<>();

    public static Object identity(ResourceLocation key, BlockEntity entity) {
        var resolver = identities.get(key);
        return resolver == null ? entity : resolver.apply(entity);
    }

    /** Supply the same identity for all endpoints sharing a measurement. Null means unavailable. */
    public static void register(String id, String icon, Probe probe, java.util.function.Function<BlockEntity,Object> identity) {
        ResourceLocation key = ResourceLocation.parse(id);
        if (TaskTypes.TYPES.containsKey(key)) throw new IllegalStateException("Duplicate task " + id);
        identities.put(key, java.util.Objects.requireNonNull(identity));
        TaskTypes.register(key, (taskId, quest) -> new MeasurementTask(taskId, quest, key, probe),
                () -> Icon.getIcon(icon));
    }
}
