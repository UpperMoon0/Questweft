package dev.nstut.questweft;

import java.util.Arrays;

/** Reproducible single-thread load test of event accounting, independent of world sampling and packets. */
public final class FactoryLoad {
    public static void main(String[] args) {
        final int teams = 100, machines = 10000, width = 1200, ticks = 3600;
        final Window[] counters = new Window[teams];
        final long[] progress = new long[teams], costs = new long[ticks];
        final long[][] oracle = new long[teams][width];
        for (int i = 0; i < teams; i++) counters[i] = new Window();
        long operations = 0;
        for (int tick = 0; tick < ticks; tick++) {
            int slot = tick % width;
            for (int team = 0; team < teams; team++) oracle[team][slot] = 0;
            long start = System.nanoTime();
            for (int machine = 0; machine < machines; machine++) {
                int team = machine % teams;
                if ((tick + machine) % (2 + team % 13) != 0) continue;
                progress[team] = counters[team].update(tick, width, Long.MAX_VALUE, progress[team], true);
                oracle[team][slot]++;
                operations++;
            }
            for (int team = 0; team < teams; team++)
                progress[team] = counters[team].update(tick, width, Long.MAX_VALUE, progress[team], false);
            costs[tick] = System.nanoTime() - start;
            if (slot == 0 || tick % 101 == 0 || tick == ticks - 1) {
                for (int team = 0; team < teams; team++) {
                    long expected = Arrays.stream(oracle[team]).sum();
                    if (expected != progress[team]) throw new AssertionError("Divergence at team " + team + " tick " + tick);
                }
            }
        }
        for (int team = 0; team < teams; team++)
            if (counters[team].update(ticks + width, width, Long.MAX_VALUE, progress[team], false) != 0)
                throw new AssertionError("Idle expiry failed");
        Arrays.sort(costs);
        System.out.printf("%d teams, %d machines, %d ticks, %d operations. Tick cost p50 %,d ns, p95 %,d ns, p99 %,d ns, max %,d ns.%n",
                teams, machines, ticks, operations, costs[ticks / 2], costs[ticks * 95 / 100], costs[ticks * 99 / 100], costs[ticks - 1]);
    }
}
