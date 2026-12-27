package dev.nstut.questweft;

import java.util.ArrayDeque;

/** Exact trailing interval (now - width, now], one bucket per active tick. */
final class Window {
    static final int LIMIT = 72000;
    private static final class Bucket {
        final int tick;
        long count;
        Bucket(int tick) { this.tick = tick; }
    }
    private final ArrayDeque<Bucket> events = new ArrayDeque<>();
    private long total;
    private int previousWidth;
    private long previousTarget;

    static long target(long count, int batches) {
        return count < 1 || batches < 1 || count > Long.MAX_VALUE / batches ? 0 : count * batches;
    }

    long update(int now, int width, long target, long published, boolean add) {
        if (width == 0) return add && published < target ? published + 1 : published;
        if (width < 1 || width > LIMIT || target <= 0) return 0;
        // FTB owns progress resets. Never reuse a previous contract's events.
        if (published != total || previousWidth != width || previousTarget != target ||
                (!events.isEmpty() && now - events.peekLast().tick < 0)) {
            events.clear();
            total = 0;
        }
        previousWidth = width;
        previousTarget = target;
        while (!events.isEmpty() && Integer.compareUnsigned(now - events.peekFirst().tick, width) >= 0)
            total -= events.removeFirst().count;
        if (add && total < target) {
            if (events.isEmpty() || events.peekLast().tick != now) events.addLast(new Bucket(now));
            events.peekLast().count++;
            total++;
        }
        return total;
    }
}
