# Forge 1.12.2 server work and encoded task updates

This follow-up repeats the [four-integration workload](../README.md) in six separate JVMs with Zulu 8u514 Flight Recorder enabled throughout. The two other Cloud test operators paused their dedicated JVMs for the series. The host remains shared. The earlier [11 ticks over budget](../summary.csv) and [instrumentation pilot](../pilot.txt) remain separate evidence.

The [run record](measured.txt) includes the production and test JAR hashes. The server files and all mods except the benchmark JAR match the earlier series. Before each launch the runner checked a SHA-256 digest of the relative paths and contents of all regular files under the stopped seed's world and config directories against the copy. All six copies matched `abc041acb425720e58142926fa117b70bf02025e0733c0621f6b62ae96ac22f9`. This fingerprints one actual save. A newly generated world can have different metadata even with the same world generation seed.

## Reproduction

Use the [same setup](../README.md#setup) and rebuild the test JAR with a JFR-enabled Java 8 JDK. Keep the retained trial directories, one recording and one server log per trial, for local analysis. With absolute paths for SERVER and SEED, run from the core checkout.

```bash
tools="$PWD/tools/forge-1.12.2/packbench"
(cd "$SERVER" && PROFILE=1 SEED="$SEED" bash "$tools/run.sh") > "$SERVER/measured.log"
bash "$tools/analyze.sh" "$SERVER" "$SERVER/report"
```

To verify the published summaries and clock alignment without a server or binary recordings, run these checks from the core checkout.

```bash
report=docs/evidence/1.12.2/packbench/encoded
python3 tools/forge-1.12.2/packbench/audit.py "$report/measured.txt" | diff - "$report/summary.csv"
python3 tools/forge-1.12.2/packbench/validate.py "$report"
```

## Measurement boundaries

* The application observer counts `MessageUpdateTaskProgress` writes on the server's `ftbquests` channel. A second Netty handler counts each outbound `FMLProxyPacket` after encoding and reads `payload().readableBytes()` before Forge selects recipients. The count includes the FML discriminator. It excludes recipient fan-out, Minecraft framing, compression, socket traffic and other channels. Two deterministic fake players drive submissions and no clients connect.
* Each row of [ticks.csv](ticks.csv) pairs the game's tick duration with a Forge START to END JFR event, a server thread CPU delta from `ThreadMXBean`, the task submission loop's wall and CPU deltas and that event's packet totals. Timestamps use UTC. The CPU clock surrounds the JFR marker, while Minecraft times a slightly different interval. The game duration determines whether the tick exceeds 50 ms.
* The observer timer encloses only the loop over zero, eight or sixteen sustained energy task submissions in the overworld START callback. It includes synchronous processing and probe overhead. It excludes storage job submission, provider machine updates, completion hooks outside that loop and work on other threads. The zero-team loop measures probe overhead. [Cost summaries](cost.csv) give milliseconds across each 200-tick interval. The `cpu` scope is server thread CPU around the whole marker.
* The [JFR matches](jfr.txt) use the earlier correlator's event filters. They report the slowest five ticks and all ticks above 50 ms, with sampled stacks and overlapping pauses when present. Sampling can miss work. Large wall and CPU differences alone do not identify scheduler delays or blocking.

The packet check predicts each marker's byte count independently from the pinned FTB format. Each progress update has a one-byte discriminator, two-byte team, four-byte task and variable-length progress. All credited operations and streaks at 60, 80, 100 and 120 fit in one progress byte. Streaks at 140 through 240 in steps of 20 use a prefix and a short. Each sustained objective therefore emits 92 payload bytes over ten updates. The seven credited operations with one team add 56 bytes. With two teams, ten credited operations add 80 bytes.

## Results

Every trial produced six iron ingots, four string and 36 nuggets of each metal. All [twelve saved team maps](teams.txt) matched. The [full summary](summary.csv) also records heap readings, save duration, packet totals and the first unload check. As before, no subscriptions or forced chunks remained after unlinking, but the chunk stayed loaded until the fixture dismantled the machinery and retried.

| Trial | Teams | Median tick ms | p95 ms | p99 ms | Worst ms | Median observer CPU ms | Encoded packets | Payload bytes |
| --- | --- | --- | --- | --- | --- | --- | --- | --- |
| 1 | 2 | 0.910 | 3.575 | 21.438 | 43.027 | 0.185 | 170 | 1,552 |
| 2 | 0 | 0.659 | 1.667 | 9.267 | 46.622 | 0.001 | 0 | 0 |
| 3 | 1 | 0.917 | 5.712 | 11.980 | 33.451 | 0.167 | 87 | 792 |
| 4 | 1 | 0.912 | 3.089 | 6.495 | 41.786 | 0.147 | 87 | 792 |
| 5 | 0 | 0.612 | 1.643 | 10.387 | 51.143 | 0.001 | 0 | 0 |
| 6 | 2 | 1.050 | 2.638 | 9.073 | 36.005 | 0.217 | 170 | 1,552 |

The [boundary check](boundaries.csv) initially failed when it required the marker sums to equal the full channel counts. In each active trial, the channel counted one more eight-byte update than the sum of the START to END markers. The channel observer remains active between those callbacks during the measurement window. The check now reports the difference separately and checks every scheduled streak batch and all byte totals. The recording does not identify which operation emitted that update or its exact time. Totals in the table include it.

One of 1,200 game ticks exceeded 50 ms. Trial 5 had tracking off. Its first measured tick lasted 51.143 ms with 31.684 ms of server thread CPU. A 17.313 ms GC pause occurred within a 17.864 ms monitor entry event in Create Legacy's hand crank update. These durations overlap and cannot be added. The two execution samples showed class loading, one under AE2 crafting job planning. No observer submitted a task and no FTB progress packet was encoded in that trial.

The profile covers two repeats per workload and no connected users. It does not explain individual outliers in the earlier unprofiled series or establish multiplayer capacity.
