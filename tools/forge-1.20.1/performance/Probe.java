package dev.nstut.questweft;

import java.lang.management.ManagementFactory;
import java.nio.file.*;
import java.util.*;

final class Probe {
    record Sample(int tick, long wall, long cpu, long waitNs, long bytes, long gcMs) {}
    static final List<Sample> samples = new ArrayList<>(), saves = new ArrayList<>();
    static final com.sun.management.ThreadMXBean timer =
            (com.sun.management.ThreadMXBean) ManagementFactory.getThreadMXBean();
    static final long id = Thread.currentThread().getId();
    static final java.lang.management.GarbageCollectorMXBean[] collectors =
            ManagementFactory.getGarbageCollectorMXBeans().toArray(java.lang.management.GarbageCollectorMXBean[]::new);
    static long wall, cpu, wait, bytes, gc;
    static long gcTime() {
        long total = 0;
        for (var collector : collectors) total += collector.getCollectionTime();
        return total;
    }
    static long queue() {
        try {
            return Long.parseLong(Files.readString(Path.of("/proc/thread-self/schedstat")).trim().split(" +")[1]);
        } catch (java.io.IOException e) { throw new RuntimeException(e); }
    }
    static void start() {
        wait = queue();
        gc = gcTime();
        bytes = timer.getThreadAllocatedBytes(id);
        cpu = timer.getCurrentThreadCpuTime();
        wall = System.nanoTime();
    }
    static void end(int tick, long elapsed, long used) {
        samples.add(sample(tick, elapsed, used));
    }
    static Sample sample(int tick, long elapsed, long used) {
        long allocated = timer.getThreadAllocatedBytes(id) - bytes;
        return new Sample(tick, elapsed, used, Math.max(0, queue() - wait), allocated, gcTime() - gc);
    }
    static void save(int tick) {
        saves.add(sample(tick, System.nanoTime() - wall, timer.getCurrentThreadCpuTime() - cpu));
    }
    static void report(long events, int reloads) {
        if (events != 127367322 || reloads != 240 || samples.size() != 72000) throw new AssertionError(events);
        for (var rows : List.of(samples, saves)) {
            rows.sort(Comparator.comparingLong(Sample::wall));
            System.out.printf("%s n=%d wallNs p50=%d p95=%d p99=%d totalAllocated=%d over50ms=%d%n",
                    rows == saves ? "Save+reload" : "Accounting", rows.size(), rows.get(rows.size()/2).wall(),
                    rows.get(rows.size()*95/100).wall(), rows.get(rows.size()*99/100).wall(),
                    rows.stream().mapToLong(Sample::bytes).sum(), rows.stream().filter(s -> s.wall() > 50000000).count());
            rows.subList(rows.size()-10, rows.size()).forEach(System.out::println);
        }
    }
}
