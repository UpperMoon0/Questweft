"""Instrument the original accounting reference in a temporary directory. Requires JDK 21 or 25."""
from pathlib import Path
from tempfile import TemporaryDirectory
import subprocess, sys

root = Path(__file__).resolve().parents[2]
version = sys.argv[1]
assert version in ('1.21.1', '26.1.2')
src = root / f'neoforge-{version}/src/main/java/dev/nstut/questweft'
reference = (root / 'tools/PersistenceLoad.java').read_text()

def insert(marker, code):
    global reference
    if reference.count(marker) != 1:
        raise ValueError(marker)
    reference = reference.replace(marker, code + '\n' + marker)

insert('long[] referencePeaks', '''
var alloc = (com.sun.management.ThreadMXBean) timer;
if (!cpuEnabled || !alloc.isThreadAllocatedMemoryEnabled()) throw new AssertionError();
long[] bytes = new long[ticks], saves = new long[ticks/300], starts = new long[ticks];
long epoch = System.nanoTime();
System.out.println("epoch_ms=" + java.lang.management.ManagementFactory.getRuntimeMXBean().getUptime());
''')
insert('long cpuStart', 'long a = alloc.getCurrentThreadAllocatedBytes();')
insert('if (tick % 300', 'starts[tick] = start - epoch; bytes[tick] = alloc.getCurrentThreadAllocatedBytes() - a;')
insert('byte[] snapshot', 'long beginSave = System.nanoTime();')
insert('snapshots++;', 'saves[snapshots] = System.nanoTime() - beginSave;')
insert('int slowest =', '''
if (events != 127367322 || snapshots != 240) throw new AssertionError();
Arrays.sort(saves);
System.out.printf("Snapshot encode + reload p50 %d p99 %d max %d ns%n", saves[120], saves[237], saves[239]);
System.out.println("tick since_epoch_ns elapsed_ns thread_cpu_ns allocated_bytes");
java.util.stream.IntStream.range(0, ticks).boxed().sorted((x,y) -> Long.compare(times[y],times[x])).limit(15)
.forEach(i -> System.out.printf("%d %d %d %d %d%n", i, starts[i], times[i], cpu[i], bytes[i]));
''')
with TemporaryDirectory() as tmp:
    copy = Path(tmp) / 'PersistenceLoad.java'
    copy.write_text(reference)
    subprocess.run(['javac', '-d', tmp, copy, *(src / (n+'.java') for n in ('Window', 'Quantity', 'WindowStore'))], check=True)
    subprocess.run(['java', '-XX:ActiveProcessorCount=2', '-Xmx512m', '-Xlog:gc,safepoint:stdout:uptimemillis',
                    '-Dquestweft.ticks=72000', '-cp', tmp, 'dev.nstut.questweft.PersistenceLoad'], check=True)
