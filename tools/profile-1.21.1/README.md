# Profiling NeoForge order accounting

Use Python 3 and a JDK on PATH. Run from this folder. The [driver](run.py) instruments a temporary copy of the repository’s independent rolling and best-window reference. It compiles the selected port’s Window, WindowStore and Quantity unchanged. It checks every team every tick, each reload, expired counts and retained peaks. The input source was cc614f4. No server, clients or network traffic are involved.

~~~sh
# JDK 21
python3 run.py 1.21.1
# JDK 25
python3 run.py 26.1.2
~~~

## Cost and attribution

The shared Xeon Platinum 8573C host had a four CPU quota and a 16 GiB cgroup. The accounting JVM used two reported processors, G1 and a 512 MiB maximum heap. Both runs reproduced 10,000 machines, 100 teams, 72,000 ticks, 127,367,322 operations, 240 snapshots and reloads and a maximum snapshot of 1,672,016 bytes. Each snapshot records up to 1,200 ticks of history. Other processes shared the host.

| Port and raw log | Wall p99 / max (ms) | Over 50 ms | CPU at slowest tick (ms) | Allocated bytes at slowest tick | Snapshot and reload p50 / p99 / max (ms) |
| --- | --- | ---: | ---: | ---: | --- |
| [1.21.1](../../docs/evidence/1.21.1/accounting/replay.txt) | 1.916 / 66.480 | 1 | 66.489 | 141,296 | 22.13 / 58.50 / 84.71 |
| [26.1.2](../../docs/evidence/26.1.2/accounting/replay.txt) | 2.275 / 109.159 | 3 | 100.586 | 152,368 | 24.06 / 85.10 / 100.42 |

Times exclude snapshot work from ordinary ticks. The snapshot column includes encoding and rebuilding the in-memory store, excluding filesystem I/O. The top 15 ticks have per-thread allocation and CPU counts. CPU surrounds the wall timer and can exceed elapsed time by the small cost of taking samples. The worst 1.21.1 sample is CPU dominated. On 26.1.2 the slowest sample has about 8.57 ms outside thread CPU. That difference cannot distinguish scheduling, quota throttling and waits. The largest recorded young pauses were 17.02 and 17.72 ms. Neither worst sample coincides with a comparable GC pause in the uptime log. The timing markers have millisecond accuracy and include startup uncertainty.

This stress test intentionally retains thousands of buckets for many simultaneous orders. Even without world I/O, encoding and reloading can exceed a full 50 ms server tick. Prefer a shorter rolling window when a shorter observation period answers the same gameplay question. Use cumulative goals for lifetime totals. Profile save, traffic and loaded machine work independently before increasing the number of simultaneous contracts. These measurements establish no safe player or machine cap.
