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

## Two connected clients with four integrations

Use the same offline client prerequisites and display as tools/packet-load-1.21.1 and run
`python3 tools/profile-1.21.1/connected.py /path/to/pack`. Supply the dependency jars
[identified by SHA-256](../../docs/evidence/1.21.1/connected/pack.sha256).
This is an earlier baseline before the latest adapter fixes. The runner patches a private copy.
Recheck the [raw measurements](../../docs/evidence/1.21.1/connected/results.txt) with

```sh
sed 's/{(1, 4)}/{(6, 14)}/' tools/packet_audit.py | python3 - 1.21.1 docs/evidence/1.21.1/connected/results.txt
```

The substitution sets the expected physical throughput for the longer trial.
Each window has 40 warmup ticks, 1,600 measured ticks and 40 for cleanup.
A powered mill and factory yielded 6 gravel and 14 ingots in all eight trials. Only the owner
received credit with tracking on. Both teams got zero with tracking off. The 16 area tasks ran
alongside ME and RS online checks. Owner progress reached 1,620 and 1,640 ticks including
warmup in every active window. Rival progress stayed zero.

[Encoded totals](../../docs/evidence/1.21.1/connected/totals.csv) sum both connections.
Each tracked window emitted 182 FTB packets (11,421 bytes), off emitted zero.
Hover added 172 and 169 request/response pairs. METER_COST records nanoseconds
between the end of a 45 ms park and the next park plus used heap bytes without forced GC.
The p99 range of 137–222 ms includes scheduling delays on a shared host. Even off reached
145 ms p99. These samples fail a 50 ms tail budget. They cannot establish production capacity
or isolate the source of slow ticks. The trial covers network status, excludes factory transport
and does not replicate a large player population.

## Transport supplement

Pass `--transport` after the pack directory for a separate 440-tick comparison.
Use [these input jars](../../docs/evidence/1.21.1/transport/pack.sha256). The core
was the working tree with the chain and recipe changes before the recordBatch addition
in a951ea7. The earlier 1,600-tick results remain separate. Each new trial adds a hopper
above a basic logistical transporter feeding a fresh barrel and measures the last pipe.
The hopper starts with 32 bread. The [raw records](../../docs/evidence/1.21.1/transport/results.txt)
show 32 in the barrel every time, 32 credited to the owner in all six active windows,
zero off and zero for the rival. Both hover trials retained the correct machine totals.
The ME and RS uptime assertions and post-invalidation subscription checks passed.

Run `python3 tools/packet_audit.py 1.21.1 docs/evidence/1.21.1/transport/results.txt`
to reproduce [packet totals](../../docs/evidence/1.21.1/transport/totals.csv).
Active FTB traffic was 84 packets and 5,222 bytes per window. Tracking off sent zero.
Hover added 47 and 43 request/response pairs. Shared-host p99 ranged from 45.24 to
186.10 ms, with a maximum interval of 601.34 ms. Used heap samples ranged from
484,113,872 to 654,163,912 bytes. These samples include garbage awaiting collection
and do not prove absence of leaks. Keep expensive area checks narrow and compare
against an untracked run on the target hardware before increasing the number of teams.

## Two clients with active orders

Run `python3 tools/profile-26.1.2/active.py 1.21.1 PACK` from the repository root under JDK 21 with an X display and the [recorded jars](active.sha256). The shared driver derives a separate fixture from the original trials. To reproduce [the table](active.csv) run `python3 tools/profile-26.1.2/audit.py tools/profile-1.21.1/active.txt`. This is a separate snapshot from the earlier two-client run.

Eight consecutive 900-tick windows used two offline players on separate teams. Each window included an online AE2 grid, a powered millstone, smelting factory, 32 hopper transfers through Mekanism transporters and an RS order converting 18 iron into 162 nuggets. Each crafter was busy for 181 ticks. The audit checks real outputs against owner progress, the disabled controls and zero rival credit. Adding 16 overlapping area checks left encoded outbound FTB traffic at 138 packets (8,609 bytes) in each enabled window. Both disabled windows had zero FTB packets. The hover windows added 90 and 101 request/response pairs.

On the shared four-CPU Linux host with 2,700 MiB JVM heap caps, excluding the intentional 45 ms park, median intervals ranged from 7.18 to 18.08 ms, p99 from 81.6 to 383.1 ms and the maximum reached 8.97 s. Saving during the job at tick 100 cost 95–1,083 ms. After teardown and explicit collection outside each window, none of 16 tracked objects remained reachable. Heap after collection ranged from 371.5 to 373.1 MB. These probes cover the selected provider and job objects only.

Even the smaller observed p99 exceeded a 50 ms tick budget. Stagger saves, limit timed scopes and increase sampling intervals for instant objectives before scaling. Check tails on the intended hardware. The separate synthetic operation and reload run does not imply equivalent live machine capacity.
