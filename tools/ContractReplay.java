package dev.nstut.questweft;

import java.util.ArrayDeque;
import java.util.Random;

/** Check the packaged counter against an independent queue of absolute event times. */
public final class ContractReplay {
    private static final class Order {
        final ArrayDeque<long[]> amounts = new ArrayDeque<>();
        long expected;
        void clear() {
            amounts.clear();
            expected = 0;
        }
        Window window = new Window();
        long published;
        int width = 1200;
    }

    public static void main(String[] args) {
        periods();
        peaks();
        final int[] widths = {1, 2, 20, 1200, 72000};
        final Order[] teams = new Order[100];
        for (int i = 0; i < teams.length; i++) teams[i] = new Order();
        Random random = new Random(7919L);
        long tick = Integer.MAX_VALUE - 1000L;
        for (int i = 0; i < 1000000; i++) {
            if (random.nextInt(10) == 0) tick += random.nextInt(5);
            Order order = teams[random.nextInt(teams.length)];
            switch (random.nextInt(250)) {
                case 0: // Server restart with the previously published FTB value.
                    order.window = new Window();
                    order.clear();
                    break;
                case 1: // Quest reset.
                    order.published = 0;
                    order.clear();
                    break;
                case 2:
                    int width = widths[random.nextInt(widths.length)];
                    if (width != order.width) order.clear();
                    order.width = width;
                    break;
                default: break;
            }
            long amount = random.nextBoolean() ? random.nextInt(1000000) + 1L : 0L;
            while (!order.amounts.isEmpty() && order.amounts.peek()[0] <= tick - order.width)
                order.expected -= order.amounts.remove()[1];
            if (amount > 0) {
                order.amounts.add(new long[]{tick, amount});
                order.expected += amount;
            }
            order.published = order.window.update((int) tick, order.width, Long.MAX_VALUE, order.published, amount);
            if (order.published != order.expected)
                throw new AssertionError("Event " + i + " tick " + tick + " expected " +
                        order.expected + " got " + order.published);
        }
        System.out.println("Passed 1000000 randomized updates across 100 teams with variable quantities, tick wrap, resets, restarts and window edits");
    }

    // Independent fixed-period model. Step through every elapsed tick, including silent ticks.
    private static void periods() {
        Random rng = new Random(91823L);
        WindowStore store = new WindowStore(() -> {});
        long now = Integer.MAX_VALUE - 5000L, published = 0;
        int finished = 0, filled = 0, remaining = 0;
        int width = 31, quota = 80, batches = 5;
        for (int i = 0; i < 100000; i++) {
            int delay = rng.nextInt(12);
            while (delay-- > 0) {
                now++;
                if (remaining > 0 && --remaining == 0) {
                    if (filled == quota) {
                        finished++;
                        remaining = width;
                    } else finished = 0;
                    filled = 0;
                }
            }
            if (i % 251 == 0) store.load(store.save(now));
            if (rng.nextInt(71) == 0 || published == quota * batches) {
                published = remaining = finished = filled = 0;
            }
            int amount = rng.nextInt(3) == 0 ? 0 : rng.nextInt(48);
            if (amount > 0) {
                if (remaining == 0) remaining = width;
                filled = Math.min(quota, filled + amount);
            }
            published = store.contract("streak", now, width, quota * batches, published, amount, quota, true);
            if (published != finished * quota + filled)
                throw new AssertionError("Interval update " + i + " at " + now + " expected " +
                        (finished * quota + filled) + " got " + published);
        }
        System.out.println("Passed 100000 interval updates with silent ticks, restarts and missed quotas");
    }

    private static void peaks() {
        Random rng = new Random(32829L);
        WindowStore store = new WindowStore(() -> {});
        ArrayDeque<long[]> events = new ArrayDeque<>();
        long tick = Integer.MAX_VALUE - 500L;
        long published = 0, expected = 0, live = 0;
        final int width = 1200;
        for (int i = 0; i < 100000; i++) {
            tick += rng.nextInt(10);
            if (rng.nextInt(300) == 0) {
                // An externally reset order must never reuse an earlier peak or its active events.
                published = expected = live = 0;
                events.clear();
            }
            if (rng.nextInt(600) == 0) {
                byte[] saved = store.save(tick);
                store = new WindowStore(() -> {});
                store.load(saved);
            }
            while (!events.isEmpty() && events.peek()[0] <= tick - width) live -= events.remove()[1];
            long amount = rng.nextInt(100);
            if (amount != 0) {
                live += amount;
                events.add(new long[]{tick, amount});
            }
            expected = Math.max(expected, live);
            published = store.measure("order", tick, width, Long.MAX_VALUE, published, amount,
                    Long.MAX_VALUE, false, 0, true);
            if (published != expected || store.current("order", tick, width, Long.MAX_VALUE, published, 0, true) != live)
                throw new AssertionError("Incorrect live or peak quantity at " + tick);
        }
        System.out.println("Passed 100000 peak updates including live readings, resets, restarts and tick wrap");
    }
}
