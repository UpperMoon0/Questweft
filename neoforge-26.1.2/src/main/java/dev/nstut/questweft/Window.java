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
    private ArrayDeque<Bucket> events = new ArrayDeque<>();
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

    // Keep only the newest quota of units. Any older excess would expire before all
    // of these units and therefore cannot affect whether the threshold is satisfied.
    private int duration, elapsed;

    long sustain(long now, int width, long quota, int ticks, long progress, long amount) {
        if (progress != 1L + elapsed || previousWidth != width || previousTarget != quota || duration != ticks) {
            events.clear();
            total = elapsed = 0;
            changedAt = now;
        }
        duration = ticks;
        previousWidth = width;
        previousTarget = quota;
        // Finalize [changedAt, now) only. A player poll before a machine event on the
        // same tick must not break the streak. Across gaps only expirations can occur.
        long gap = now - changedAt;
        if (gap > 0) {
            long covered = total == quota ? width - ((int)changedAt - events.peekFirst().tick) : 0;
            if (elapsed + Math.min(gap, covered) >= ticks) return ticks + 1L;
            elapsed = gap <= covered ? elapsed + (int)gap : 0;
            while (!events.isEmpty() && (int)now - events.peekFirst().tick >= width)
                total -= events.removeFirst().count;
        }
        changedAt = now;
        if (amount > 0) {
            long add = Math.min(quota, amount);
            long excess = add - (quota - total);
            while (excess > 0) {
                Bucket first = events.peekFirst();
                long remove = Math.min(first.count, excess);
                first.count -= remove;
                total -= remove;
                excess -= remove;
                if (first.count == 0) events.removeFirst();
            }
            if (events.isEmpty() || events.peekLast().tick != (int)now) events.addLast(new Bucket((int)now));
            events.peekLast().count += add;
            total += add;
        }
        // A nonzero marker makes an FTB reset distinguishable from partial accumulation.
        return total == 0 && elapsed == 0 ? 0 : 1L + elapsed;
    }

    boolean matches(int width, long target, long progress) {
        return previousWidth == width && previousTarget == target && total == progress && progress > 0;
    }

    long changedAt;

    // Read only on a player's explicit request. Never expire buckets or advance the clock here.
    long current(long now, int width, long target, long progress, int sustain, boolean best) {
        if (now < changedAt || now - changedAt >= width || previousWidth != width || previousTarget != target
                || duration != sustain || progress <= 0 || (!best && progress != (sustain > 0 ? 1L + elapsed : total))) return 0;
        long result = 0;
        for (Bucket event : events) {
            if (Integer.compareUnsigned((int) now - event.tick, width) < 0) result += event.count;
        }
        return result;
    }

    long recordBest(long now, int width, long target, long progress, long amount) {
        long live = update((int) now, width, target, total, amount);
        changedAt = now;
        return Math.max(progress, live);
    }

    boolean obsolete(long now) {
        if (now < changedAt) return true;
        if (now - changedAt < previousWidth + (duration > 0 ? 1 : 0)) return false;
        // A team may come back long after its final qualifying tick. Keep one compact
        // proof until the next eligible evaluation, which still checks for an FTB reset.
        if (duration > 0 && total == previousTarget) {
            Bucket oldest = events.peekFirst();
            int covered = previousWidth - ((int) changedAt - oldest.tick);
            if (elapsed + (long) covered >= duration) {
                if (events.size() > 1) {
                    events = new ArrayDeque<>(1);
                    oldest.count = total;
                    events.add(oldest);
                }
                return false;
            }
        }
        return true;
    }

    void write(java.io.DataOutput out) throws java.io.IOException {
        out.writeLong(changedAt);
        // Negative widths were invalid in the original format and identify the extension.
        out.writeInt(duration > 0 ? -previousWidth : previousWidth);
        if (duration > 0) {
            out.writeInt(duration);
            out.writeInt(elapsed);
        }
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
        int width = in.readInt();
        if (width < 0) {
            width = -width;
            result.duration = in.readInt();
            result.elapsed = in.readInt();
            if (result.duration < 1 || result.elapsed < 0 || result.elapsed >= result.duration)
                throw new java.io.IOException("Invalid sustain duration");
        }
        result.previousWidth = width;
        long target = result.previousTarget = in.readLong();
        int size = in.readInt();
        if (result.changedAt < 0 || width < 1 || width > LIMIT || target < (result.duration > 0 ? 1 : 2) || size < (result.elapsed > 0 ? 0 : 1) || size > width)
            throw new java.io.IOException("Invalid rolling order");
        int lastAge = width;
        for (int i = 0; i < size; i++) {
            int age = in.readInt();
            long count = in.readLong();
            if (age < 0 || age >= lastAge || count < 1 || count > target - result.total || (result.duration == 0 && count == target - result.total))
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
