package dev.nstut.questweft;

import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Set;

/** Server-thread only. The same completion may produce several metrics but has just one owner. */
final class OperationLedger<T, K> {
    private final IdentityHashMap<Object, Claim<T, K>> claims = new IdentityHashMap<>();
    private int tick;

    private static final class Part {
        final Object root;
        Part(Object root) { this.root = root; }
    }

    static Object root(Object token) {
        return token instanceof Part ? ((Part) token).root : token;
    }

    static Object part(Object token) {
        return token == null ? null : new Part(root(token));
    }

    private static final class Claim<T, K> {
        final T team;
        final K first;
        final boolean exclusive;
        Set<K> additional;

        Claim(T team, K first, boolean exclusive) {
            this.team = team;
            this.first = first;
            this.exclusive = exclusive;
        }
    }

    // A late end-tick listener can still publish events. Never clear within the same tick.
    boolean advance(int now) {
        if (tick == now) return false;
        claims.clear();
        tick = now;
        return true;
    }

    boolean accept(T team, K key, Object operation, boolean exclusive) {
        if (operation == null || team == null || key == null) return false;
        if (operation instanceof Part) {
            if (exclusive) return false;
            Object root = root(operation);
            Claim<T, K> owner = claims.get(root);
            if (owner == null) claims.put(root, new Claim<>(team, null, false));
            else if (owner.exclusive || !owner.team.equals(team)) return false;
        }
        Claim<T, K> prior = claims.get(operation);
        if (prior == null) {
            claims.put(operation, new Claim<>(team, key, exclusive));
            return true;
        }
        if (exclusive || prior.exclusive || !prior.team.equals(team) || key.equals(prior.first)) return false;
        if (prior.additional == null) prior.additional = new HashSet<>();
        return prior.additional.add(key);
    }
}
