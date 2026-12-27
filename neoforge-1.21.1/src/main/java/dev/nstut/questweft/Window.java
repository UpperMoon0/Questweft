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
        return update(now, width, target, published, add ? 1L : 0L);
    }

    long update(int now, int width, long target, long published, long amount) {
        if (width == 0) return Quantity.add(published, amount, target);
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
        if (amount > 0 && total < target) {
            if (events.isEmpty() || events.peekLast().tick != now) events.addLast(new Bucket(now));
            long credited = Math.min(amount, target - total);
            events.peekLast().count += credited;
            total += credited;
        }
        return total;
    }

    boolean matches(int width, long target, long progress) {
        return previousWidth == width && previousTarget == target && total == progress && progress > 0;
    }

    long changedAt;

    boolean obsolete(long now) {
        return now < changedAt || now - changedAt >= previousWidth;
    }

    void write(java.io.DataOutput out) throws java.io.IOException {
        out.writeLong(changedAt);
        out.writeInt(previousWidth);
        out.writeLong(previousTarget);
        out.writeInt(events.size());
        for (Bucket event : events) {
            out.writeInt((int) changedAt - event.tick);
            out.writeLong(event.count);
        }
    }

    static Window read(java.io.DataInput in) throws java.io.IOException {
        Window result = new Window();
        result.changedAt = in.readLong();
        int width = result.previousWidth = in.readInt();
        long target = result.previousTarget = in.readLong();
        int size = in.readInt();
        if (result.changedAt < 0 || width < 1 || width > LIMIT || target <= 1 || size < 1 || size > width)
            throw new java.io.IOException("Invalid rolling order");
        int lastAge = width;
        for (int i = 0; i < size; i++) {
            int age = in.readInt();
            long count = in.readLong();
            if (age < 0 || age >= lastAge || count < 1 || count >= target - result.total)
                throw new java.io.IOException("Invalid rolling bucket");
            Bucket event = new Bucket((int) result.changedAt - age);
            event.count = count;
            result.events.addLast(event);
            result.total += count;
            lastAge = age;
        }
        return result;
    }
}
