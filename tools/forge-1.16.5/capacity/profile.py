"""Instrument the common reference workload without changing its update loop or oracle."""
import os
from pathlib import Path
import subprocess
import tempfile

root = Path(__file__).resolve().parents[3]
src = root / 'forge-1.16.5/src/main/java/dev/nstut/questweft'
java = Path(os.environ['JAVA8']) / 'bin'
code = (root / 'tools/PersistenceLoad.java').read_text()

def inject(marker, addition):
    global code
    assert code.count(marker) == 1
    code = code.replace(marker, addition + '\n        ' + marker)

inject('long events = 0;', '''com.sun.management.ThreadMXBean alloc = (com.sun.management.ThreadMXBean)timer;
        long thread = Thread.currentThread().getId();
        java.util.List<java.lang.management.GarbageCollectorMXBean> collectors =
            java.lang.management.ManagementFactory.getGarbageCollectorMXBeans();
        java.util.function.LongSupplier gc = () -> {
            long total = 0;
            for (int i = 0; i < collectors.size(); i++) total += collectors.get(i).getCollectionTime();
            return total;
        };
        long[] pauses = new long[ticks], bytes = new long[ticks], saves = new long[ticks/300];
        int saveIndex = 0;
        if (!cpuEnabled || !alloc.isThreadAllocatedMemoryEnabled()) throw new AssertionError();''')
inject('long cpuStart =', '''long allocated = alloc.getThreadAllocatedBytes(thread), prior = gc.getAsLong();''')
inject('if (tick % 300 == 299) {', '''pauses[tick] = gc.getAsLong() - prior;
            bytes[tick] = alloc.getThreadAllocatedBytes(thread) - allocated;
            if (tick % 300 == 299) {
                saves[saveIndex] = System.nanoTime();
            }''')
inject('snapshots++;', 'saves[saveIndex] = System.nanoTime() - saves[saveIndex]; saveIndex++;')
inject('int slowest =', '''if (events != 127367322L || snapshots != 240) throw new AssertionError();
        Integer[] order = new Integer[ticks];
        for (int i = 0; i < ticks; i++) order[i] = i;
        Arrays.sort(order, (i, j) -> Long.compare(times[j], times[i]));
        System.out.println("tick wall_ns cpu_ns allocated_bytes collector_elapsed_ms");
        for (int rank = 0; rank < 20 || rank < ticks && times[order[rank]] > 50000000L; rank++) {
            int i = order[rank];
            System.out.printf("%d %d %d %d %d%n", i,times[i],cpu[i],bytes[i],pauses[i]);
        }
        Arrays.sort(saves);
        System.out.printf("save+load ns median %d p99 %d max %d%n", saves[120], saves[237], saves[239]);
        System.out.printf("accounting thread allocated %d bytes%n", Arrays.stream(bytes).sum());''')
with tempfile.TemporaryDirectory() as tmp:
    p = Path(tmp) / 'PersistenceLoad.java'
    p.write_text(code)
    subprocess.run([java/'javac','-d',tmp,p,*(src/(c+'.java') for c in ('Quantity','Window','WindowStore'))],check=True)
    subprocess.run([java/'java','-Xmx512m','-XX:ActiveProcessorCount=2','-Dquestweft.ticks=72000',
                    '-cp',tmp,'dev.nstut.questweft.PersistenceLoad'],check=True)
