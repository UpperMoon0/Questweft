package dev.nstut.questweft.api;

import dev.ftb.mods.ftblibrary.icon.Icon;
import dev.ftb.mods.ftbquests.quest.task.TaskTypes;
import dev.nstut.questweft.MeasurementTask;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.tileentity.TileEntity;

/** Register on the main thread via FMLCommonSetupEvent.enqueueWork. */
public final class Metrics {
    private Metrics() {}

    /** Public reasons only. Never include inventories, positions or provider state in diagnostics. */
    public enum Failure { UNKNOWN, NETWORK, STRUCTURE, FILTER }
    public static final class Result<T> {
        private final T value;
        private final Failure reason;

        private Result(T value, Failure reason) {
            this.value = value;
            this.reason = reason;
        }

        public T value() { return value; }
        public Failure reason() { return reason; }
    }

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
        long read(TileEntity target, String filter);
    }

    /**
     * Deduplicate partial overlaps within a sum. Use immutable equality keys scoped to
     * one world. Insert keys for measured parts only. A duplicate view returns -2.
     * Return -1 for an unavailable source. If overlap makes a composite reading
     * ambiguous, return Metrics.unavailable(Failure.STRUCTURE) to invalidate
     * the entire sum. Do not retain the evaluation set.
     */
    public interface MultiProbe extends Probe {
        long readUnique(TileEntity target, String filter, java.util.Set<Object> seen);

        @Override default long read(TileEntity target, String filter) {
            return readUnique(target, filter, new java.util.HashSet<>());
        }
    }

    public static void register(String id, String icon, Probe probe) {
        register(id, icon, probe, entity -> entity);
    }

    private static final java.util.Map<ResourceLocation, java.util.function.Function<TileEntity,Object>> identities = new java.util.HashMap<>();

    public static Object identity(ResourceLocation key, TileEntity entity) {
        java.util.function.Function<TileEntity,Object> resolver = identities.get(key);
        return resolver == null ? entity : resolver.apply(entity);
    }

    /**
     * Immutable, stateless hooks installed on both sides alongside a probe. No world access.
     * The existing task filter carries provider-specific configuration through FTB saves and packets.
     */
    public interface Policy {
        /** Additional condition on a nonnegative aggregate. Never overrides the normal comparison. */
        default boolean accepts(long reading, String filter) { return true; }
        /** Translation key for an invalid filter, or the empty string if valid. */
        default String problem(String filter) { return ""; }
        /** Translation key for the existing filter field. Empty keeps the default name. */
        default String filterLabel() { return ""; }
        /** Optional localized quantity, including units. Null keeps the normal metric labels. */
        default ITextComponent quantity(long amount) { return null; }
        /** Optional instant progress display. A null return uses FTB's formatter. */
        default String formatProgress(long progress, long maximum) { return null; }
        /** Ticks between instant readings, 1..20. Sustained objectives sample every tick. */
        default int interval() { return 20; }
    }

    public static final Policy DEFAULT = new Policy() {};

    /** Supply the same identity for all endpoints sharing a measurement. Null means unavailable. */
    public static void register(String id, String icon, Probe probe, java.util.function.Function<TileEntity,Object> identity) {
        register(id, icon, probe, identity, DEFAULT);
    }

    /** Register once in FMLCommonSetupEvent.enqueueWork, with the same policy on client and server. */
    public static void register(String id, String icon, Probe probe, java.util.function.Function<TileEntity,Object> identity,
                                Policy policy) {
        int interval = java.util.Objects.requireNonNull(policy).interval();
        if (interval < 1 || interval > 20) throw new IllegalArgumentException("Expected interval in 1..20 ticks");
        java.util.Objects.requireNonNull(probe);
        ResourceLocation key = new ResourceLocation(id);
        if (TaskTypes.TYPES.containsKey(key)) throw new IllegalStateException("Duplicate task " + id);
        identities.put(key, java.util.Objects.requireNonNull(identity));
        TaskTypes.register(key, quest -> new MeasurementTask(0, quest, key, probe, policy, interval),
                () -> Icon.getIcon(icon));
    }
}
