# Forge 1.20.1 factory and storage acceptance

## Packaged restart checks for #12

The [disposable fixture and commands](../../../../tools/forge-1.20.1/factory-server/README.md) use Forge 47.4.21, Corretto 17.0.21.1, four independent adapters and Questweft 0.0.1. The [five source revisions](controls.json) identify the gameplay builds. The 19 JAR hashes, initial level hash, launch flags, process exits and snapshots are recorded in [the shared barrel run](both.json). The fixture hash starts with `b5430ee46237`.

Dependencies were Architectury 9.2.14, FTB Library 2001.2.13, Teams 2001.3.2, Quests 2001.4.22, Create 6.0.8-289 slim, Ponder 1.0.91, Flywheel 1.0.5, Registrate MC1.20-1.3.3, MixinExtras 0.4.1, Mekanism 10.4.16.80, AE2 15.4.12 (QRpVsqDI), GuideME UD2nQxJx and Refined Storage 1.12.4 (ZITLFjjf).

The expected checkpoint was one gravel and two ingots, five pending inputs, active orders for 64 sticks and 81 nuggets, and zero order credits. One solid stack of stone occupied each of the 27 barrel slots. The fixture verified this condition before saving and again on resume. It opened three slots only after both root orders had finished internally. The expected final totals were four gravel, four ingots, 64 sticks and 81 nuggets in the barrel, one credit per storage job and no rival credit.

| Path | JVM exits | Gravel / iron at resume | Sticks / nuggets in storage at resume | Order credits at resume | Delivered sticks / nuggets | Final mill / factory / AE2 / RS credits |
| --- | --- | --- | --- | --- | --- | --- |
| Uninterrupted | 0 | 1 / 2 | 0 / 0 | 0 / 0 | 64 / 81 | 4 / 4 / 1 / 1 |
| Clean stop | 0, 0 | 1 / 2 | 0 / 9 | 0 / 0 | 64 / 81 | 4 / 4 / 1 / 1 |
| SIGKILL after save | −9, 0 | 1 / 2 | 0 / 0 | 0 / 0 | 64 / 81 | 4 / 4 / 1 / 1 |

Each path matched the expected totals. The nine nuggets on clean resume came from partial work before the check. Both networks reported busy, the RS task retained its original UUID and the barrel was still full. The fixture never resubmits on reload. Across all paths there was no premature or duplicate credit, rival credit or observed cancellation. Continuous uptime resets on process exit and counts active ticks within the current JVM.

The [disk audit](both-ledgers.json) checks the stopped copies' FTB team SNBT, binary hashes and console markers against the captured JSON. The task IDs ending in 2003, 2004, 2005 and 2006 respectively represent milling, smelting, the AE2 job and the Refined Storage job. Before each restart only the two machine counters were present. FTB did not persist the empty rival team. The runtime rival check read zero at every checkpoint. These fixed team IDs are synthetic and no player was connected.

The forced exit followed explicit FTB and world saves. No run interrupted an in-progress disk write. This scenario tested a blocked downstream destination. Neither network used the barrel as an external storage mount. The test did not unload an active job's chunk or force an upstream cancellation.

Related adapter requests are [Create #3](https://github.com/UpperMoon0/Questweft-Create/issues/3), [Mekanism #3](https://github.com/UpperMoon0/Questweft-Mekanism/issues/3), [AE2 #3](https://github.com/UpperMoon0/Questweft-AE2/issues/3) and [Refined Storage #3](https://github.com/UpperMoon0/Questweft-Refined-Storage/issues/3).

### Separate storage runs

The [AE2 snapshots](ae2.json) and [Refined Storage snapshots](rs.json) came from the same stopped seed and 19 identical binaries as the shared barrel. The restart fixture is recorded at [09b2b85](https://github.com/UpperMoon0/Questweft/commit/09b2b85). For each separate run only the selected network was built. Outputs stayed in internal storage. The millstone and smelting factory were present throughout.

| Network | Uninterrupted | Clean restart | SIGKILL after save |
| --- | --- | --- | --- |
| AE2 | 64 sticks, 1 credit | 64 sticks, 1 credit | 64 sticks, 1 credit |
| Refined Storage | 81 nuggets, 1 credit | 81 nuggets, 1 credit | 81 nuggets, 1 credit |

Every job was busy at both initial checkpoints, with zero finished items or credits. The active Refined Storage order UUID survived each restart. In both separate series the machines resumed with one gravel, two iron and five pending. They finished with four gravel, four ingots, no pending input and eight machine credits. The rival and inactive network received zero. The [AE2 disk audit](ae2-ledgers.json) and [Refined Storage disk audit](rs-ledgers.json) independently read the final FTB counters and the stop-time ledgers from each restarted world.

The three storage selections together exercised nine paths in fifteen dedicated server processes. These runs used the source revisions in [controls.json](controls.json), including core 62194d6. Subsequent changes to the separate load-comparison fixture do not alter these recorded binary hashes.

## Production load and measured packet traffic for #15

Six fresh copies of the same seed ran serially in Cloud with the same 18 gameplay JARs as #12 and the [packet-aware fixture](load/mods.sha256) whose hash starts with `6894b971cd53`. The [summary](load/summary.json) includes the exact controls for each run. Corretto used two active processors, a 1–3 GiB heap, tiered compilation capped at level 1 and Flight Recorder profiling on an AMD EPYC 9V74 with a four-CPU, 16 GiB cgroup. No builds, desktop clients or other test servers were active. Run order was one, overlap, off, overlap, off, one.

Each trial recorded 10 baseline samples, 40 warmup, 438 steady, one save (271), one resource reload (381) and 10 cooldown. The forced factory chunk at [100, 100] had to start ticking entities before warmup. Chunk acquisition and the 160 ticks between release and cooldown were excluded. All six trials finished with zero subscriptions, retained entries, polls, loaded factory chunks and forced chunks.

The Create millstone and two Mekanism smelting lanes started with four cobblestone and eight raw iron. AE2 and Refined Storage were idle. Every run produced one gravel and four ingots. Tracking off produced zero credits. Tracking on credited WeftA with all five outputs. In overlap, WeftB targeted the same area with a neighboring barrel and received zero. Each tracked team had two production counters and 16 sustained infrastructure subscriptions. Active samples had 0, 4 and 6 distinct cached readings for 0, 16 and 32 subscriptions respectively.

### Outbound packets

Two offline ServerPlayers had Netty embedded connections and entries in the player UUID lookup used by FTB Teams. The fixture changed held items every 20 ticks and invoked inventory broadcasts. The [packet ledgers](load/traces/) capture actual PLAY encoder buffers before framing or compression. These connections omit TCP, desktop clients, login and automatic player ticks. The first warmup and cooldown drains (11 and 491) were empty in every run, so no queued messages appeared from either unsampled interval.

Each off trial emitted 82 vanilla packets (1,886 bytes), 41 for each player. All trials had 48 packets with ID 20 and 34 with ID 61. Each tracked trial emitted 92 packets (2,631 bytes), including five FTB Quests object starts and five task progress updates delivered to WeftA alone. Warmup had 40 packets in every trial. Steady had 42 with tracking off and 52 with tracking on. Decoded iron progress reached 1 and 2 at sample 250 and 3 and 4 at 450. Gravel reached 1 at 301. The audit matched every progress packet to physical production on the same sample.

### Timing and heap

Steady times in milliseconds span Forge server tick callbacks, including scripted activity and packet serialization. Packet draining, post-timer bookkeeping, explicit GC requests and heap probes occur outside that interval. The paired vanilla duration refers to the previous completed tick and is unavailable on tick one. Save and reload show synchronous I/O durations in milliseconds. Heap values in MiB measure whole-JVM usage after GC requests, including the fixture and other mods. They cannot isolate retained Questweft memory or establish leak freedom.

| Trial | Median | p95 | p99 | Worst | Above 50 ms | Heap steady / cooldown | Save | Reload |
|---|---:|---:|---:|---:|---:|---:|---:|---:|
| off-1 | 4.185 | 18.524 | 48.339 | 245.769 | 4 | 410.0 / 398.5 | 594.922 | 7866.719 |
| one-1 | 5.573 | 27.008 | 56.846 | 510.927 | 6 | 410.5 / 398.8 | 167.306 | 6776.613 |
| overlap-1 | 5.228 | 22.468 | 54.500 | 132.858 | 5 | 410.3 / 398.7 | 135.162 | 7749.799 |
| off-2 | 6.341 | 23.198 | 49.290 | 191.590 | 3 | 410.3 / 398.8 | 187.065 | 7072.217 |
| one-2 | 5.918 | 48.667 | 204.512 | 390.562 | 20 | 410.3 / 398.8 | 153.607 | 8463.012 |
| overlap-2 | 5.270 | 17.668 | 46.671 | 116.705 | 4 | 411.0 / 399.3 | 180.944 | 7292.161 |

Median differences from off changed sign between repeats for both tracked modes. Of 2,628 steady samples, 42 exceeded 50 ms. One overlapped recorded GC and five lacked server thread samples. In [one-1](load/traces/one-1.json) sample 201, six of twelve sampled top frames were in SimpleCriterionTrigger. In [one-2](load/traces/one-2.json) sample 203, top frames included ForgeRegistry.getKey, CompletableFuture.getNow and PriorityQueue.clear. Off-1 sample 256 included ServerChunkCache and ChunkHolder frames. The worst overlap-1 tick had no server thread samples. These observations leave causation unresolved. The two-player workload establishes neither sustained 20 TPS nor a maximum supported subscription count.

Follow the [fixture instructions](../../../../tools/forge-1.20.1/factory-server/README.md) with [controls.json](controls.json) to repeat. To audit the archived samples from the repository root, run

```sh
python3 -B tools/forge-1.20.1/factory-server/audit_load.py docs/evidence/1.20.1/factory/load
```
