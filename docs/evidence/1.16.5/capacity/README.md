# Forge 1.16.5 capacity checks for #7

Two connected runs completed every output check. Both exceeded the 50 ms tick budget on some ordinary ticks. A world save and a resource reload could stall the server much longer. These results support a small, monitored trial. They do not establish a production player or machine limit.

## Accounting simulation

The [Java 8 profile](profile.txt) ran the repository's [reference workload](../../../../tools/PersistenceLoad.java) with a 512 MiB heap and two available processors. It replayed 127,367,322 operations over 72,000 ticks for 100 teams and 10,000 simulated machines. All 240 in-memory snapshot round trips passed the rolling and peak checks. The largest snapshot was 1,672,016 bytes.

Accounting took 0.483 ms at p99 and 24.180 ms at maximum. No accounting tick exceeded 50 ms on this run. Thread CPU reached 0.442 ms at p99. The slowest tick used 16.517 ms of CPU, allocated 184,688 bytes and recorded no collector time. The runner did not measure how much of that gap was scheduler wait. Tick 1040 used just 0.420 ms of CPU during 21.377 ms elapsed, with 20 ms of collector time. Total accounting-thread allocation was 14,502,051,352 bytes over the run. Save plus load was measured separately and reached 24.554 ms at p99 and 66.874 ms maximum. A snapshot can therefore exceed a tick by itself. This fixture excludes world ticking, network traffic and disk I/O.

## Connected measurements

Both runs used the Forge 36.2.42 test setup with [pinned dependencies](../editor.md), Corretto 8u514 and MIT 0.0.1 modules. The instrumented core was built from the working tree based on the Forge 1.16.5 sources in 2c4cfa2. These runs preceded the final receipt and adapter review fixes. [First hashes](soak/sha256.json) and [profiled hashes](profiled/sha256.json) identify the actual server and client mods. The Cloud host reported an AMD EPYC 9V45 with a four-CPU quota and 16 GiB memory limit. The dedicated server and two software-rendered, mapped clients each used a 2,304 MiB maximum heap, two active processors and tiered compilation capped at level 1. Other builds and JVMs shared the quota.

The deterministic offline players WeftA and WeftB joined over loopback. The script held both teams locked before and after the workload. Each active team submitted 12 overlapping area tasks and four linked network tasks each tick. A motor drove a Create millstone, and the fixture supplied energy directly to two Mekanism smelting lanes. Powered AE2 and Refined Storage grids each had a drive and controller. The players stayed near spawn. For each run the test measured 10 baseline ticks, 40 warmup ticks, 3,600 workload ticks and 10 cooldown ticks. The chunk startup wait and 160-tick release interval are outside the sample. The six explicit save and reload ticks are excluded from the steady percentiles.

| Measurement | [First run](soak/overlap-1) | [Profiled run](profiled/overlap-1) |
| --- | ---: | ---: |
| Steady p50 / p95 in ms | 6.566 / 34.942 | 6.368 / 26.871 |
| Steady p99 / maximum in ms | 115.457 / 345.941 | 48.196 / 205.513 |
| Steady ticks above 50 ms out of 3,594 | 113 | 30 |
| Largest save tick in ms | 907.138 | 1,152.029 |
| Largest resource reload tick in ms | 5,034.134 | 7,528.532 |
| Incoming / outgoing Minecraft packets | 403 / 4,410 | 411 / 3,641 |
| Used heap after GC request, active / idle bytes | 371,362,904 / 369,878,728 | 371,365,688 / 368,917,024 |

The [calculated report](measurements.txt) includes all six synchronous calls per run and custom channel counts. Packet counts cover both players across all sampled phases. See the [meter boundaries](../packets/README.md). Totals include other mods and background play traffic. The timing difference cannot be attributed to a change in code given shared CPU, JVM warmup and differing background activity.

The profiled run recorded p99 server-thread CPU of 18.533 ms and p99 server-thread allocation of 1,166,864 bytes per steady tick. Of 30 slow ticks, five had over 50 ms CPU, seven overlapped collector activity and 18 had neither condition. Sample 833 took 205.513 ms including 57.408 ms CPU. Linux reported 151.036 ms of runnable wait in the enclosing observation interval. Sample 666 took 200.420 ms with 47.279 ms CPU and 105 ms of collector time. The first resource reload allocated 981,548,128 bytes on the server thread. Collector times are JVM-wide. The scheduler observer sampled roughly every 20 ms, so its enclosing intervals include neighboring work. These counters overlap and should not be added together.

Each active sample compared physical inventory with owner and rival progress. Both runs ended at 14 gravel and 36 iron ingots credited exactly once, zero rival output and four owner grid readings of 3,620 ticks each with zero rival credit. The fixture deliberately forced one target chunk. During steady work 32 subscriptions produced 12 cached readings and 87 entries across the monitored maps. The count of distinct cache entries does not count every internal provider call. After release the target unloaded and forced tickets, retained entries, subscriptions and readings all reached zero. Two heap endpoints cannot exclude slow leaks.

Each live workload lasts three minutes at 20 TPS. Multi-hour stability, simultaneous Mekanism transport, storage crafting, heterogeneous factory sizes, and a full census of chunk loads and provider invocations remain open. Increase active teams and scan radii gradually on a copy of the pack. Check p99, slow-tick counts and after-GC heap across repeated unloads. Reserve CPU headroom, keep scan areas local and schedule resource reloads outside busy periods. Repeat with isolated hardware before assigning a player cap.

## Reproduction

From the repository root set JAVA8 to a Java 8 JDK and follow the [packet fixture prerequisites](../../../../tools/forge-1.16.5/packets/README.md) for SERVER and MAPPED_MODS. Use a fresh disposable directory with the EULA accepted and cached dependencies. For optional Linux scheduling data, during the server's connection wait run `python3 -B tools/forge-1.16.5/capacity/scheduler.py SERVER_PID "$work/run/overlap-1"` in a second shell pointing at the same directory. The script checks the process working directory and disposable marker.

```sh
tools=tools/forge-1.16.5
work=$(mktemp -d)
mkdir "$work/gradle"
cp gradle/release.gradle "$work/gradle/"
cp LICENSE "$work/"
python3 -B "$tools/capacity/profile.py"
bash "$tools/packets/build.sh" "$work/build" -Porg.gradle.java.installations.paths="$JAVA8" --offline
xvfb-run -a -s '-screen 0 1600x1000x24 -nolisten tcp' python3 -Bu "$tools/packets/run.py" "$SERVER" "$work/build" "$work/run" --soak
python3 -B "$tools/packets/audit.py" --soak "$work/run" "$work/results"
python3 -B "$tools/capacity/summarize.py" "$work/results"
```

To audit both archived traces and reproduce the table without launching Minecraft, run the following in Bash.

```sh
d=docs/evidence/1.16.5/capacity
for run in soak profiled; do
  python3 -B tools/forge-1.16.5/packets/audit.py --soak "$d/$run"
done
python3 -B tools/forge-1.16.5/capacity/summarize.py "$d/soak" "$d/profiled" | diff "$d/measurements.txt" -
```

## Concurrent transport and grid replacement

The [prolonged run](prolonged/overlap-1/events.txt) used two real offline clients on different teams. The [hashes](prolonged/sha256.json) identify the instrumented builds. The run includes the independent-network SUM fix and precedes the later large-chest and shared-port guards. No stock goal was measured here. Other test JVMs sometimes shared the same four CPUs. Each of the three game JVMs in this trial had a 1,728 MiB heap limit and two visible processors.

The fixture kept the controllers powered and removed the AE2 and Refined Storage drives for 80 ticks every 1,200 workload ticks. It placed the AE2 block directly and used the owner's item on the neighboring controller to place the RS drive. The millstone and smelting factory ran throughout with scripted energy, input refills and output collection. A separate logistical transporter moved batches of four iron ingots. The [auditor](../../../../tools/forge-1.16.5/packets/audit.py) compares actual receiver inventory to credited freight every active sample. It checks machine output independently, including items collected at the previous refill, and matches all per-player packet counts to the server samples.

[Interrupted trials](interruptions.txt) explain three changes. A client failed while ticking an entity in `Entity.updateFluidOnEyes`. The replay disables mob spawning. A resource reload coincided with both clients disconnecting after 48 seconds under heavy concurrent startup. That trial failed the two-player assertion. A third trial replaced an RS drive via raw block mutation and observed zero restored uptime. The [RS placement listener](https://github.com/refinedmods/refinedstorage/blob/ce027b13c7c143368c325d37a60fcfd592c51166/src/main/java/com/refinedmods/refinedstorage/apiimpl/network/NetworkNodeListener.java#L18-L58) depends on a Forge placement event. The replay uses normal item placement with no explicit network invalidation.

Replay the [prolonged mode](../../../../tools/forge-1.16.5/packets/README.md#transport-and-grid-churn) or audit the saved [compressed CSVs](prolonged/overlap-1) directly.

```sh
d=docs/evidence/1.16.5/capacity
python3 -B tools/forge-1.16.5/packets/audit.py --prolonged "$d/prolonged" | diff "$d/prolonged.json" -
python3 -B tools/forge-1.16.5/capacity/summarize.py "$d/prolonged" | diff "$d/prolonged.txt" -
```

### Results and limits

* [12,060 samples](prolonged.json) included 12,000 workload ticks and 24,120 per-player packet rows. Owner credit matched 47 gravel, 120 smelted ingots and 236 separate transported ingots. Rival credit stayed zero. Both copies of each grid goal reset to zero and recovered to 560 ticks at the prescribed checkpoints in all ten cycles. At the last active sample AE2 showed 600 ticks and RS 620. Packet counts were 1,396 inbound and 12,282 outbound, including 5,526 outbound Architectury payloads. These are packet objects. Architectury traffic includes other mods.
* During active tracking, 32 subscriptions shared at most 14 cached readings. Two area filters cover five owner links and one rival link, plus two distinct valid grid measurements. The auditor checks this bound and exact steady occupancy away from drive replacement. It cannot count internal provider work. The seven monitored maps held 84–91 entries during ordinary ticks and exactly 90 at each active heap checkpoint. The fixture's single forced chunk unloaded. Tickets, subscription counts, cached readings and monitored entries returned to zero and both teams passed the idle sample check.
* [Heap after explicit collection](prolonged.txt) rose from 372,332,320 to 377,222,176 bytes across the five active checkpoints. The harness retained 404,267 to 2,098,126 characters of CSV text in six growing Java 8 buffers over the same interval. Their logical content alone grew by 3,387,718 bytes, excluding spare capacity. The last idle heap was 375,144,792 bytes with the traces still resident. This bounds the observed growth. It leaves retention outside the seven maps unresolved.
* Of 11,980 steady ticks, 201 exceeded 50 ms. Median wall time was 4.097 ms and p99 was 126.837 ms. Thread CPU p99 was 32.344 ms. The worst steady tick overlapped 2,427 ms of collection. The next slowest had about 1,797 ms of nearby runnable wait. The server thread accumulated 531 s of runnable wait across 728 s between the first and last steady starts. Save calls reached 2.52 s and synchronous resource reloads took 6.65–17.85 s. Schedule reloads outside gameplay, reserve CPU for the server, and retest with the intended pack before increasing concurrency. Even this two-player load missed the budget under contention.
