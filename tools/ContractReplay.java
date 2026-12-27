package dev.nstut.questweft;

import java.util.ArrayDeque;
import java.util.Random;

/** Check the packaged counter against an independent queue of absolute event times. */
public final class ContractReplay {
    private static final class Order {
        final ArrayDeque<Long> timestamps = new ArrayDeque<>();
        Window window = new Window();
        long published;
        int width = 1200;
    }

    public static void main(String[] args) {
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
                    order.timestamps.clear();
                    break;
                case 1: // Quest reset.
                    order.published = 0;
                    order.timestamps.clear();
                    break;
                case 2:
                    int width = widths[random.nextInt(widths.length)];
                    if (width != order.width) order.timestamps.clear();
                    order.width = width;
                    break;
                default: break;
            }
            boolean add = random.nextBoolean();
            while (!order.timestamps.isEmpty() && order.timestamps.peek() <= tick - order.width)
                order.timestamps.remove();
            if (add) order.timestamps.add(tick);
            order.published = order.window.update((int)tick, order.width, 1000001L, order.published, add);
            if (order.published != order.timestamps.size())
                throw new AssertionError("Event " + i + " tick " + tick + " expected " +
                        order.timestamps.size() + " got " + order.published);
        }
        System.out.println("Passed 1000000 randomized updates across 100 teams with tick wrap, resets, restarts and window edits");
    }
}
