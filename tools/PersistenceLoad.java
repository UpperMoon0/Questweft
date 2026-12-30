package dev.nstut.questweft;

import java.util.Arrays;

/** Reference test for world save data with teams in different stages of an order. */
public final class PersistenceLoad {
    public static void main(String[] args) {
        final int machines = 10000, teams = 100, width = 1200, ticks = Integer.getInteger("questweft.ticks", 3600);
        if (ticks < 1 || ticks > 1728000) throw new IllegalArgumentException("Use 1 to 1728000 ticks");
        long[] peaks = new long[teams];
        String[] keys = new String[teams];
        for (int i = 0; i < teams; i++) keys[i] = "team-" + i + "/123/provider:operation";
        WindowStore store = new WindowStore(() -> {});
        long[] totals = new long[teams], expected = new long[teams], times = new long[ticks];
        java.lang.management.ThreadMXBean timer = java.lang.management.ManagementFactory.getThreadMXBean();
        boolean cpuEnabled = timer.isCurrentThreadCpuTimeSupported() && timer.isThreadCpuTimeEnabled();
        long[] cpu = new long[ticks];
        long[] referencePeaks = new long[teams];
        int[][] counts = new int[teams][width];
        int snapshots = 0, largest = 0;
        long events = 0;
        for (int tick = 0; tick < ticks; tick++) {
            int slot = tick % width;
            for (int team = 0; team < teams; team++) {
                expected[team] -= counts[team][slot];
                counts[team][slot] = 0;
            }
            long cpuStart = cpuEnabled ? timer.getCurrentThreadCpuTime() : 0;
            long start = System.nanoTime();
            for (int m = 0; m < machines; m++) {
                int team = m % teams;
                if ((tick + m) % (2 + team % 13) != 0) continue;
                totals[team] = store.update(keys[team], tick, width, Long.MAX_VALUE, totals[team], true);
                peaks[team] = store.measure(keys[team], tick, width, Long.MAX_VALUE, peaks[team], 1,
                        Long.MAX_VALUE, false, 0, true);
                counts[team][slot]++;
                expected[team]++;
                events++;
            }
            if (tick % 20 == 0) store.prune(tick);
            for (int team = 0; team < teams; team++) {
                totals[team] = store.update(keys[team], tick, width, Long.MAX_VALUE, totals[team], false);
                referencePeaks[team] = Math.max(referencePeaks[team], expected[team]);
                if (peaks[team] != referencePeaks[team]) throw new AssertionError("Incorrect peak at " + tick);
                if (totals[team] != expected[team]) throw new AssertionError("Tick " + tick + " team " + team);
            }
            times[tick] = System.nanoTime() - start;
            if (cpuEnabled) cpu[tick] = timer.getCurrentThreadCpuTime() - cpuStart;
            if (tick % 300 == 299) {
                byte[] snapshot = store.save(tick);
                if (snapshot.length > 2 * teams * (128 + 12 * width)) throw new AssertionError("Unbounded snapshot");
                largest = Math.max(largest, snapshot.length);
                store = new WindowStore(() -> {});
                store.load(snapshot);
                snapshots++;
                for (int team = 0; team < teams; team++)
                    if (store.update(keys[team], tick, width, Long.MAX_VALUE, totals[team], false) != expected[team])
                        throw new AssertionError("Reload " + snapshots + " team " + team);
            }
        }
        for (int i = 0; i < teams; i += 8) store.prune(ticks + width);
        for (int i = 0; i < teams; i++)
            if (store.update(keys[i], ticks + width, width, Long.MAX_VALUE, totals[i], false) != 0)
                throw new AssertionError("Stale progress " + i);
        for (int i = 0; i < teams; i++) {
            if (store.current(keys[i], ticks + width, width, Long.MAX_VALUE, peaks[i], 0, true) != 0)
                throw new AssertionError("Stale live reading " + i);
            if (store.measure(keys[i], ticks + width, width, Long.MAX_VALUE, peaks[i], 0, Long.MAX_VALUE, false, 0, true) != referencePeaks[i])
                throw new AssertionError("Peak expired " + i);
        }
        int slowest = 0, overBudget = 0;
        for (int i = 0; i < ticks; i++) {
            if (times[i] > times[slowest]) slowest = i;
            if (times[i] > 50_000_000L) overBudget++;
        }
        System.out.printf("Slowest tick %d, %d ticks above 50 ms.%n", slowest, overBudget);
        if (cpuEnabled) {
            Arrays.sort(cpu);
            System.out.printf("Accounting thread CPU p99 %d ns, max %d ns excluding save and reload.%n",
                    cpu[ticks * 99 / 100], cpu[ticks - 1]);
        }
        Arrays.sort(times);
        System.out.printf("%d operations with rolling and peak checks, %d teams, %d machines, %d simulated ticks, %d save/reloads, largest snapshot %d bytes. Accounting p99 %d ns, max %d ns excluding save and reload.%n",
                events, teams, machines, ticks, snapshots, largest, times[ticks * 99 / 100], times[ticks - 1]);
    }
}
