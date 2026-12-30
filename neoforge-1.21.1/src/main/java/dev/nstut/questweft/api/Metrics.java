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
        BlockEntity endpoint;
        java.util.function.Predicate<BlockEntity> authorize;
    }
    private static final ThreadLocal<Scope> scope = new ThreadLocal<>();

    /** Capture one identity resolution or probe read, including nested reads and exceptional exits. */
    public static <T> Result<T> inspect(java.util.function.Supplier<T> operation) {
        return inspect(null, null, operation);
    }

    /** Bind an authorization callback to one synchronous inspection. */
    public static <T> Result<T> inspect(BlockEntity endpoint, java.util.function.Predicate<BlockEntity> authorize,
                                        java.util.function.Supplier<T> operation) {
        Scope outer = scope.get();
        Scope current = new Scope();
        current.endpoint = endpoint;
        current.authorize = authorize;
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
     * Return -2 for a duplicate view, -1 for inapplicable and -3 to invalidate the entire aggregate. Add keys only for measured parts. */
    public interface MultiProbe extends Probe {
        long readUnique(BlockEntity target, String filter, java.util.Set<Object> seen);
        @Override default long read(BlockEntity target, String filter) {
            return readUnique(target, filter, new java.util.HashSet<>());
        }
    }

    /** Check every physical store before reading it. Outside the authorized probe this fails closed. */
    public static boolean allowedBacking(BlockEntity endpoint, BlockEntity backing) {
        Scope current = scope.get();
        return endpoint != null && current != null && current.endpoint == endpoint && current.authorize != null
                && backing != null && current.authorize.test(backing);
    }

    private static final java.util.List<MultiProbe> external = new java.util.ArrayList<>();

    /** Common setup. Return -1 for unsupported endpoints. Add only live authorized physical block entities. */
    public static void externalTargets(MultiProbe provider) {
        java.util.Objects.requireNonNull(provider);
        if (external.isEmpty()) {
            String id = "questweft:external_targets";
            EditorRules.register(id, EditorRules.Kind.NONE, true, false, "questweft.editor.empty", key -> false);
            register(id, "minecraft:block/barrel_top", (MultiProbe) (entity, filter, seen) -> {
                if (!filter.isEmpty()) return unavailable(Failure.FILTER);
                for (var probe : external) {
                    long value = probe.readUnique(entity, filter, seen);
                    if (value != -1) return value;
                }
                return -1;
            });
        }
        external.add(provider);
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
        var registered = EditorRules.forMetric(ResourceLocation.parse(id));
        register(id, icon, (entity, value) -> {
            if (!registered.problem(value).isEmpty()) return unavailable(Failure.FILTER);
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
