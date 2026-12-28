package dev.nstut.questweft.api;

import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiFunction;

/** Canonical backing objects for the three built-in stock measurements. */
public final class StockIdentity {
    private StockIdentity() {}

    private static final Map<Class<?>, BiFunction<Object, Object, Object>> RESOLVERS = new ConcurrentHashMap<>();

    /**
     * Register once during common setup for an exact endpoint class. The callback
     * receives the endpoint and the exposed capability (or chest). Return the
     * same live object for equivalent views, the handler for an unrelated view,
     * or null to reject an ambiguous measurement. Never load chunks here.
     */
    public static <T> void register(Class<T> endpoint, BiFunction<T, Object, Object> resolver) {
        Objects.requireNonNull(resolver);
        if (RESOLVERS.putIfAbsent(endpoint, (block, view) -> resolver.apply(endpoint.cast(block), view)) != null)
            throw new IllegalStateException("Duplicate stock resolver for " + endpoint.getName());
    }

    public static boolean registered(Object endpoint) {
        return RESOLVERS.containsKey(endpoint.getClass());
    }

    public static Object resolve(Object endpoint, Object view) {
        if (view == null) return null;
        BiFunction<Object, Object, Object> resolver = RESOLVERS.get(endpoint.getClass());
        Object backing = resolver == null ? view : resolver.apply(endpoint, view);
        if (backing instanceof net.neoforged.neoforge.items.wrapper.InvWrapper)
            return ((net.neoforged.neoforge.items.wrapper.InvWrapper) backing).getInv();
        return backing;
    }
}
