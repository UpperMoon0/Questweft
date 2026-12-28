package dev.nstut.questweft;

import java.util.IdentityHashMap;

/** One aggregation only. An inconsistent alias invalidates even a maximum goal. */
final class StockViews {
    private final IdentityHashMap<Object, Long> totals = new IdentityHashMap<>();

    enum Result { FIRST, DUPLICATE, CONFLICT }

    Result observe(Object backing, long amount) {
        if (backing == null) return Result.CONFLICT;
        Long previous = totals.putIfAbsent(backing, amount);
        if (previous == null) return Result.FIRST;
        return previous == amount ? Result.DUPLICATE : Result.CONFLICT;
    }
}
