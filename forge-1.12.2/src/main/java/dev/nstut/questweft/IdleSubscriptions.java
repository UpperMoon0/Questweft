package dev.nstut.questweft;

import java.util.IdentityHashMap;
import java.util.Map;

/** Transient history belongs to consecutive observations only. Server thread. */
final class IdleSubscriptions {
    private final Map<Runnable, Integer> active = new IdentityHashMap<>();

    void touch(Runnable cleanup, int tick) {
        active.put(cleanup, tick);
    }

    void expire(int tick) {
        if (active.isEmpty()) return;
        active.entrySet().removeIf(entry -> {
            if (entry.getValue() == tick) return false;
            entry.getKey().run();
            return true;
        });
    }

    int size() { return active.size(); }
}
