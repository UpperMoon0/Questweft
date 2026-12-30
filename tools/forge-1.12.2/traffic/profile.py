"""Instrument a temporary copy of PersistenceLoad. The simulation and assertions are unchanged."""
from pathlib import Path
import sys

load = Path(__file__).resolve().parents[2] / 'PersistenceLoad.java'
src = load.read_text()
src = src.replace("int slowest = 0", """
        Integer[] indices = new Integer[ticks];
        for (int i = 0; i < ticks; i++) indices[i] = i;
        Arrays.sort(indices, java.util.Comparator.comparingLong(i -> -times[i]));
        System.out.println("tick wall_ns cpu_ns alloc_bytes gc_count gc_ms");
        for (int i : Arrays.copyOf(indices, 20))
            System.out.println(i+" "+times[i]+" "+cpu[i]+" "+allocated[i]+" "+countsGC[i]+" "+timesGC[i]);
        System.out.println("Observed accounting allocations "+Arrays.stream(allocated).sum()+" bytes, GC "+Arrays.stream(countsGC).sum()+" collections "+Arrays.stream(timesGC).sum()+" ms");
        Arrays.sort(saves);
        System.out.println("Reloads including saves and checks p99_ns="+saves[saves.length*99/100]+" max_ns="+saves[saves.length-1]);
        int slowest = 0""")
src = src.replace("long events = 0;", """
        com.sun.management.ThreadMXBean probe = (com.sun.management.ThreadMXBean)timer;
        if (!cpuEnabled || !probe.isThreadAllocatedMemoryEnabled()) throw new AssertionError();
        long tid = Thread.currentThread().getId();
        java.lang.management.GarbageCollectorMXBean[] collectors = java.lang.management.ManagementFactory
                .getGarbageCollectorMXBeans().toArray(new java.lang.management.GarbageCollectorMXBean[0]);
        long[] allocated = new long[ticks], countsGC = new long[ticks], timesGC = new long[ticks];
        long[] saves = new long[ticks / 300];
        long events = 0;""")
src = src.replace("long cpuStart =", """
            for (java.lang.management.GarbageCollectorMXBean collector : collectors) {
                countsGC[tick] -= collector.getCollectionCount();
                timesGC[tick] -= collector.getCollectionTime();
            }
            allocated[tick] = -probe.getThreadAllocatedBytes(tid);
            long cpuStart =""")
src = src.replace("if (tick % 300 == 299) {", """
            allocated[tick] += probe.getThreadAllocatedBytes(tid);
            for (java.lang.management.GarbageCollectorMXBean collector : collectors) {
                countsGC[tick] += collector.getCollectionCount();
                timesGC[tick] += collector.getCollectionTime();
            }
            if (tick % 300 == 299) {
                long saveStart = System.nanoTime();""")
src = src.replace("            }\n        }\n        for (int i = 0; i < teams; i += 8)", """                saves[snapshots-1] = System.nanoTime() - saveStart;
            }
        }
        for (int i = 0; i < teams; i += 8)""")
assert 'saves[snapshots-1]' in src
if len(sys.argv) == 3 and sys.argv[2] == 'sched':
    src = src.replace("public static void main(String[] args) {", """
    private static final byte[] stats = new byte[128];
    private static long delay(java.io.RandomAccessFile f) throws java.io.IOException {
        f.seek(0);
        int size = f.read(stats);
        int i = 0;
        while (i < size && stats[i++] != 32) {}
        long value = 0;
        while (i < size && stats[i] != 32) value = value * 10 + stats[i++] - 48;
        if (i >= size) throw new java.io.IOException("schedstat missing");
        return value;
    }
    public static void main(String[] args) throws java.io.IOException {
        java.io.RandomAccessFile scheduler = new java.io.RandomAccessFile("/proc/thread-self/schedstat", "r");""")
    src = src.replace("long events = 0;", "long[] wait = new long[ticks]; long events = 0;")
    src = src.replace("long cpuStart =", "wait[tick] = -delay(scheduler); long cpuStart =")
    src = src.replace("allocated[tick] +=", "wait[tick] += delay(scheduler); allocated[tick] +=")
    src = src.replace('gc_count gc_ms"', 'gc_count gc_ms runnable_wait_ns"')
    src = src.replace('+" "+timesGC[i]);', '+" "+timesGC[i]+" "+wait[i]);')
Path(sys.argv[1], 'PersistenceLoad.java').write_text(src)
