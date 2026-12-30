# Live factory load comparison

This disposable NeoForge mod instruments the [paired comparison](../../docs/factory-comparison.md) for 1.21.1. It runs on a dedicated server with the five packaged Questweft modules. It places a motor-driven Create millstone, a Mekanism basic smelting factory and a barrel. AE2 and Refined Storage must be installed, but this workload does not run storage jobs.

## Reproduce

Use Bash, GNU coreutils, Python 3 and JDK 21 on Linux. Supply a stopped, EULA-accepted server with a fresh flat world, the runtime pack and no other players. Use a fixed seed, no structures, simulation and view distance 3, offline mode and a loopback bind. The measured chunk at (100,100) must start unloaded with no forced chunks. Have at least 2 GiB of free disk space for server copies and Java Flight Recorder profiles. Allow more for large worlds. Do not use a production save.

Start with a controls JSON containing `hardware`, `jvm`, `minecraft`, `loader`, `activity`, `chunk_plan` and the five `commits` fields from [the comparison schema](../../docs/factory-comparison.md). Describe the actual hardware and JVM arguments used by the script. The collector calculates SHA-256 digests of sorted file manifests for the frozen world and installed JARs.

```bash
cd tools/factory-load-live
./matrix.sh /path/to/stopped/server /path/to/controls.json /tmp/factory-comparison
python3 audit.py /tmp/factory-comparison/results
python3 ../factory_compare.py /tmp/factory-comparison/results/*.csv
```

The script excludes the restart test mod and datapack from the copy. It compiles one test JAR, then starts six independent copies of the same stopped save on 127.0.0.1 port 25682. Each copy uses the same factory placement script. The world snapshot precedes factory placement. The order is one, overlap, off, then overlap, off, one. Java Flight Recorder, JVM flags, links, machine count and activity schedules can be inspected in the scripts and source.

## Workload and limits

* Two deterministic server-side NeoForge FakePlayers alternate the item in their main hand every 20 ticks. They are not connected clients. The fixture requires the server's player and connection lists to be empty. Zero client packets are expected by construction. These runs cannot measure network synchronization cost.
* Each subscribed team submits 16 sustained infrastructure checks per active tick via the normal task method. Half request the millstone and half request the factory in the **same area**. The first team links the two production machines and the second links only the neighboring barrel. Both machine positions are inside both search regions. Ownership excludes the rival from both machines. No machine is shared across teams. The two additional production tasks listen for attributed commits.
* Counts come from the active subscription map and distinct cached probe readings. In the off mode there are no links or scans. One team produces 16 subscriptions and four readings per tick. Two teams produce 32 subscriptions and six readings. Retained entries count the current and previous subscriptions, links, owners, reading and query caches and locked-at-commit map. They exclude permanent global task definitions, persisted team progress and unrelated JVM state.
* The factory receives four cobblestone and eight raw iron divided between two active smelting lanes. It gets a full energy buffer each tick. The independent physical ledger reads all output slots and compares each tracked machine's actual output to the owning team's live credit on every tick. An unlinked machine must give zero credit. There is no synthetic production callback.
* Ten idle ticks precede the chunk ticket. The fixture waits until the region can tick entities. The 40 warmup ticks include placement. The next 440 ticks include 438 steady samples, one explicit world and FTB save and one synchronous resource reload. A resource reload is distinct from a process restart. The controller releases links and the chunk ticket, allows 160 ticks to settle and samples another ten unloaded ticks. The CSV tick column is a consecutive observation index. Per-run traces preserve actual server tick numbers including gaps for loading and cleanup.
* The sampled span runs from the first-priority pre-tick event through entry to the last-priority post-tick observer. It includes the workload, synchronous I/O when scheduled and intervening listeners. The independent inventory audit and two explicit GC requests are outside the measured spans. The trace includes Minecraft's own tick duration from its just-written 100-entry ring, plus separate I/O durations. Post-GC heap is the JVM's used heap immediately after requesting collection.
* Trace JSON records the worst measured tick and every tick longer than 50 ms in each analyzed phase. Entries count samples on the server thread, rank the five most frequent top frames, and list full durations in nanoseconds for GC pauses overlapping the span. Matching uses millisecond wall timestamps. The missing end of a sampled stack, absence of a sample or simultaneous activity on other threads cannot establish causation. Preserve the full per-run `profile.jfr` files for inspection. The comparison covers only this load, not a player limit or a production-scale capacity claim.

## Recorded 1.21.1 runs

The [run summaries and paired deltas](results/summary.json) use 438 steady samples per run. Times are milliseconds. Save and reload are the full tick containing each synchronous operation. The traces include the time spent in the operation itself. Heap is shown in MiB. All six runs had two offline FakePlayers, two producing machines, one loaded and forced test chunk during the active period, no client connections and zero client packets. The off, one and overlap workloads had 0, 16 and 32 active subscriptions respectively.

| Run | Median | p95 | p99 | Worst | >50 ms | Heap before / after unload (MiB) | Save | Reload |
| --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| off-1 | 4.89 | 58.83 | 191.74 | 280.94 | 29 | 313.6 / 314.6 | 866.7 | 22513.5 |
| one-1 | 10.70 | 86.76 | 235.16 | 466.91 | 54 | 314.0 / 313.0 | 585.6 | 35667.7 |
| overlap-1 | 8.73 | 75.55 | 152.48 | 376.64 | 41 | 313.7 / 308.9 | 796.7 | 43956.1 |
| off-2 | 3.43 | 24.58 | 58.44 | 221.65 | 7 | 313.3 / 301.8 | 386.6 | 15690.7 |
| one-2 | 9.11 | 69.77 | 189.57 | 496.50 | 35 | 313.2 / 312.6 | 1204.1 | 44523.7 |
| overlap-2 | 8.56 | 69.96 | 190.66 | 499.66 | 41 | 313.4 / 310.7 | 548.0 | 40594.6 |

The physical output in **every** run was one gravel and four iron ingots. With tracking on, the owner earned one mill credit and four factory credits. The rival earned zero. Both inactive players earned zero with tracking off. During all ten cooldown samples per run the test region was unloaded, forced chunks were zero, and retained entries and polls were back to the zero baseline. The independent auditor checks the machine ledger, credits and poll counts for all 3,000 rows.

Steady medians exceeded the corresponding off run by 5.82 and 5.68 ms for one team, and by 3.84 and 5.14 ms for overlapping teams. The 50 ms budget was exceeded even with tracking off. In the 207 steady ticks above budget, six overlapped a recorded GC pause and 63 contained no sampled server frame. The largest one-team tick in repeat 2 included a class loader sample. The largest overlapping tick in repeat 2 included an FTB quest exclusion check. These are sparse observations from [the outlier profiles](results/traces), gathered with simultaneous Cloud builds, clients and servers. Differences include scheduling delays and the work of submitting tasks to FTB. They do not isolate Questweft CPU time or establish reliable 20 TPS capacity.

[Exact binary hashes](results/mods.sha256) identify the pack. The core JAR with digest starting `a09e810a` came from the work leading to `7bd6c90` before a final editor adjustment. Each JSON sidecar records the revision anchors, initial world digest, player identities, workload script hash and original JFR hash. Run `python3 -B audit.py results` here to repeat the checks on the exported data. Full JFR files are kept with the disposable server copies in Cloud and excluded from Git.

These six dedicated server runs establish correctness at the stated 1.21.1 workload. The [two-client packet comparison](../packet-load-1.21.1/README.md) and the [smaller 26.1.2 workload](../load-26.1.2/README.md) use separate profiles. Active storage jobs, longer soak tests and other chunk plans remain outside these measurements.
