package dev.nstut.questweft.api;

import dev.ftb.mods.ftblibrary.icon.Icon;
import dev.ftb.mods.ftbquests.quest.task.TaskTypes;
import dev.nstut.questweft.MeasurementTask;
import net.minecraft.util.ResourceLocation;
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

    public static void register(String id, String icon, Probe probe) {
        register(id, icon, probe, entity -> entity);
    }

    private static final java.util.Map<ResourceLocation, java.util.function.Function<TileEntity,Object>> identities = new java.util.HashMap<>();

    public static Object identity(ResourceLocation key, TileEntity entity) {
        java.util.function.Function<TileEntity,Object> resolver = identities.get(key);
        return resolver == null ? entity : resolver.apply(entity);
    }

    /** Supply the same identity for all endpoints sharing a measurement. Null means unavailable. */
    public static void register(String id, String icon, Probe probe, java.util.function.Function<TileEntity,Object> identity) {
        ResourceLocation key = new ResourceLocation(id);
        if (TaskTypes.TYPES.containsKey(key)) throw new IllegalStateException("Duplicate task " + id);
        identities.put(key, java.util.Objects.requireNonNull(identity));
        TaskTypes.register(key, quest -> new MeasurementTask(0, quest, key, probe),
                () -> Icon.getIcon(icon));
    }
}
