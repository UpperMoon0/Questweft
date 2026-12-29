# Factory load on Forge 1.16.5

[Questweft #15](https://github.com/UpperMoon0/Questweft/issues/15) uses the [five builds and pinned dependencies](editor.md) plus the [test-only fixture](../../../tools/forge-1.16.5/factory) from 7d27e18. The instrumented production sources match c933b75. Start with a fresh, EULA-accepted Forge 36.2.42 template containing the four packaged adapters, their upstream dependencies and the core prerequisites. Leave out the production core. Use a Gradle 8.14 compatible JVM with a Java 8 toolchain for compilation. Use Corretto 8u514 for the dedicated server and JDK 21 for offline JFR analysis.

```sh
f=tools/forge-1.16.5/factory
d=$(mktemp -d)
bash "$f/build.sh" "$d/instrumented"
PATH="$JAVA8/bin:$PATH" bash "$f/matrix.sh" "$SERVER" "$d/instrumented/disposable-only.jar" "$d/matrix"
PATH="$JAVA21/bin:$PATH" bash "$f/report.sh" "$d/matrix" "$d/results" docs/evidence/1.16.5/controls.json
python3 -B tools/factory-load-live/audit.py "$d/results"
```

The runner copies one stopped seed and runs off, one team, overlap, overlap, one team and off sequentially. Each copy has two offline Forge FakePlayers, a motor-driven millstone and a powered basic smelting factory using two input lanes. The storage adapters load but have no orders in this workload. Every 20 ticks both players switch held items. Each tracking team submits 16 sustained area scans over the same two block types. Only the owner has processing links to the machines. The second team uses a barrel.

Each run records 10 baseline ticks, 40 warmup ticks, 438 steady ticks, one flushed save, one resource reload and 10 cooldown ticks after releasing the target and waiting 160 ticks. Elapsed time spans Forge server tick events. The trace also includes the vanilla tick ring, epoch time, timed I/O and the physical output ledger. Heap is sampled after requesting GC outside the measured interval. Polls count distinct cached readings, retained counts selected binding map entries and loaded chunks counts only the target. The packet column here is a constant zero with no connected players. The [two-client runs](packets/README.md) measure traffic separately. Neither establishes a multiplayer capacity limit.

The [raw data](factory) includes per-phase summaries, dependency hashes and JFR excerpts for the slowest ticks and those above 50 ms. Matching on wall-clock milliseconds can include nearby samples. Absence of a stack sample does not rule out a cause.

## Six measured runs

The first five timing columns cover steady ticks. The save and reload columns are separate whole-tick costs in milliseconds. Heap is in MiB at the end of active tracking and after cooldown.

| Run | Median ms | p95 ms | p99 ms | Worst ms | Over 50 ms | Save ms | Reload ms | Heap active / idle |
| --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| off-1 | 1.28 | 2.20 | 4.94 | 49.12 | 0 | 436.0 | 2570.2 | 333.6 / 342.8 |
| off-2 | 1.49 | 3.51 | 5.19 | 32.90 | 0 | 544.1 | 3052.4 | 331.3 / 331.6 |
| one-1 | 1.80 | 3.82 | 21.39 | 43.62 | 0 | 604.2 | 3186.1 | 331.2 / 331.3 |
| one-2 | 1.63 | 3.99 | 10.42 | 65.54 | 1 | 495.9 | 3142.9 | 331.7 / 332.3 |
| overlap-1 | 1.74 | 3.37 | 15.90 | 150.20 | 2 | 497.1 | 3311.9 | 331.4 / 333.1 |
| overlap-2 | 1.61 | 3.23 | 12.47 | 47.15 | 0 | 509.0 | 2941.7 | 331.7 / 333.4 |

All 3,000 paired records passed the shared comparator and physical ledger audit. Each run yielded one gravel and four iron. Both tracked configurations awarded exactly five owner credits and zero rival credits. Off awarded none. The 0, 16 and 32 subscriptions produced 0, 4 and 6 distinct cached readings per active tick. All six returned to zero subscriptions, zero readings, zero measured binding entries and no forced or loaded target chunk in cooldown.

The largest workload tested was two simulated players, two overlapping teams, two machines, 32 subscriptions and a single target chunk. This short run on shared hardware does not establish a maximum safe player count. The JFR files were collected with every workload. The saved evidence contains hashes and selected frame counts, not the full recordings.

### Pauses above 50 ms

[Server samples](factory/outliers.txt) show the run, tick and elapsed nanoseconds followed by offsets in milliseconds, event duration in nanoseconds and up to eight frames. Three out of 2,628 steady ticks exceeded 50 ms. No recorded GC pause overlapped these three intervals.

* Overlap 1 tick 113 took 150.20 ms. One sample was in fixture setup for the tick and three were in Minecraft chunk list construction or shuffle.
* Overlap 1 tick 156 took 72.74 ms. Samples included chunk processing, raid management and AE2's world tick.
* One team 2 tick 347 took 65.54 ms. The one server sample landed in a thread-local lookup inside Questweft Metrics.inspect through Bindings.sample. A single sample cannot establish the duration of that call.

The largest observed steady median was 1.80 ms. The two overlap runs had different worst cases despite identical throughput. More repetitions would be needed to assign the tail difference to tracking. Saves and resource reloads exceeded the tick budget in all modes, including off.
