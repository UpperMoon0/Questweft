# Four-integration load comparison on Forge 1.12.2

The string counter reads the primary millstone output slot. Secondary rolls are checked separately in the [Forge 1.12.2 mill trial](https://github.com/UpperMoon0/Questweft-Create/blob/d35ccc0/docs/evidence/1.12.2/README.md).

[Profiled repeat series](encoded/README.md) includes encoded payload counts, clock alignment and JFR outliers.

[Questweft #15](https://github.com/UpperMoon0/Questweft/issues/15) compares a stopped save under different tracking workloads. This series runs a Create Legacy millstone, two Mekanism basic smelting factories, an AE2 crafting CPU and a Refined Storage crafter together on the dedicated server. Both storage systems export into one physical chest. The [smaller Mekanism comparison](../factory.md) used a different pack and JVM settings. Each comparison has its own tracking-off control.

## Setup

Use the [shared storage fixture](../storage.md#setup) to prepare the installed server, production JARs and stopped shared seed. Minecraft 1.12.2, Forge 14.23.5.2864, OpenJDK Zulu 8u514, FTB Quests 3156637, FTBLib 2985811, FTB Utilities 3157548 and Item Filters 3003364 are pinned. All five Questweft JARs use MIT 0.0.1.

| Integration | Commit | Provider |
| --- | --- | --- |
| Core | 6290e64 | FTB Quests 1202.9.0.15 |
| Create | c04514f | Create Legacy KPid9MeX/FLd6AfVl with MysticalLib 3483816 and MelonLib 6110523 |
| Mekanism | c506517 | Mekanism Ce6I4WUE/KIzASRO5 and Generators OFVYKsAk/b84Y8s7p |
| Applied Energistics 2 | 8d708ea | rv6-stable-7, 2747063 |
| Refined Storage | 452e8c3 | 1.6.16, KDvYkUg3/wEzhu0F6 |

The test-only [benchmark](../../../../tools/forge-1.12.2/packbench/PackBench.java) runs alongside the inactive storage fixture. The server needs a disposable directory with Forge libraries and server JARs, a mods folder, accepted EULA and loopback properties. Use a flat world with seed 1122, view distance 3, server IP 127.0.0.1, port 25583 and online mode disabled. Set JAVA_HOME to the JDK 8 directory and build the five Forge modules first. From the core checkout, set SERVER to the installed disposable server root and SEED to the previously stopped shared seed directory containing world and config.

```bash
export JAVA_TOOL_OPTIONS=-XX:ActiveProcessorCount=2
tools="$PWD/tools/forge-1.12.2/packbench"
bash "$tools/build.sh"
cp "$tools/.build/packbench.jar" "$SERVER/mods/"
(cd "$SERVER" && SEED="$SEED" bash "$tools/run.sh") > series.log
python3 "$tools/audit.py" series.log
```

The runner retains each trial under a new directory. Never distribute the test JARs. The fixture creates and dismantles machinery in its disposable copy. [Recorded hashes and raw samples](series.txt) identify the binaries and preserve tick order. To verify the [summary](summary.csv) directly, run this command from the core checkout.

```bash
python3 tools/forge-1.12.2/packbench/audit.py docs/evidence/1.12.2/packbench/series.txt
```

## Controlled workload

The Cloud host reported AMD EPYC 9V74, a four-CPU quota and 16 GiB container memory. Each separate JVM used two active processors, a 512–1300 MiB heap and tiered compilation capped at level 1. The runner starts one benchmark process at a time, restoring the same stopped storage world and configuration for each trial. The host is shared with other Cloud work.

Two Forge fake players use deterministic offline UUIDs for WeftA and WeftB. They supply server-side observer identities during direct FTB task submissions. No clients connect. Team 51 owns both storage orders, the mill and one smelting factory when tracking is active. Team 52 observes only the second factory in the two-team workload. Both teams' 16-block observation radii overlap. Each tracking team polls eight sustained energy tasks once per tick, with thresholds of 1–8 J and durations of 1,000 ticks. With tracking disabled, all provider mods and quest definitions remain installed, no links remain and no measurements are submitted.

Each trial loads the remote chunk explicitly, installs the same machinery and warms up for 50 ticks. The next 200 ticks include the following work.

* Six independent factory lanes consume one iron ore apiece and produce six iron ingots. The fixture replenishes energy every tick.
* The fixture turns the mill crank every five ticks. Two wool produce four string in two operations.
* One AE2 job and one Refined Storage job each convert four ingots into 36 nuggets. The chest starts blocked. After 100 measured ticks the fixture clears two slots. The final chest must contain 36 gold and 36 iron nuggets, with both crafting queues idle.
* The fixture checks every owner's task progress against physical production, including zero on all unowned tasks. It checks that each active sustained objective published 240 ticks after 250 samples, matching the legacy 20-tick update interval.

The Netty observer counts outbound FTB Quests channel writes before encoding. The expected number is ten progress messages per active sustained objective plus one per credited completion. These counts describe application writes with no client fan-out. Wire bytes and multiplayer delivery latency remain unmeasured.

Tick durations come from Minecraft's server tick time array, which includes the overworld measurement calls and excludes Forge's final server-tick callbacks. Save time includes world save, chunk flush and queued IO. The fixture requests full GC and samples heap before the explicit save and again after cleanup. Those probes and the save occur outside steady timing. Percentiles use nearest ranks. Each median averages the two middle samples.

The [disk reader](../../../../tools/forge-1.12.2/packbench/disk.py) uses the independent NBT parser in the hand-in fixture and compares all twelve stored task maps against the expected production ledger after shutdown. With the original trial directories present, run `python3 "$tools/disk.py" "$SERVER" series.log`. The [recorded maps](teams.txt) use hexadecimal task IDs. IDs 00751003 and 00751004 are the RS and AE2 jobs. IDs 00761002 and 00761003 are milling and factory operations. The eight IDs from 00761004 to 0076100b record the sustained observations in ticks.

## Scope and caveats

The fixture removes the links after the timed samples and checks that the polling count stops growing. It queues an unload and waits ten ticks before recording subscription count, forced chunk count and chunk residency. If the area is still loaded, the fixture dismantles the test machines and requests unload again. At tick 275 it requires zero subscriptions, no forced chunks and an unloaded factory area. The harness retains its own machine references while running, so heap changes alone cannot establish that objects were reclaimed.

The fixture uses the same installed pack and identical seed copies for each trial. Other Cloud JVMs shared the host during part of the series. In particular, a client and another server were active during later trials. Timing differences are descriptive. No CPU, scheduler or GC profile was collected to attribute individual outliers. This run covers up to two tracking teams and 16 sustained observations with no connected users. It cannot establish multiplayer capacity.

Forge logged a missing matching AE2 signature at startup with the pinned provider JAR. The fixture records the SHA-256 of the file it used. The grid loaded and performed real crafting and export operations.

## Results

Every run produced six iron ingots and four string. The common chest received 36 gold and 36 iron nuggets in every trial. The two teams’ twelve saved FTB task maps matched the expected outputs and streaks across all six runs. The application emitted 0, 87 and 170 FTB progress updates for zero, one and two tracking teams respectively.

| Teams | Trial | Median ms | p95 ms | p99 ms | Worst ms | Sample | Above 50 ms | Save ms |
| --- | --- | --- | --- | --- | --- | --- | --- | --- |
| 2 | 1 | 0.825 | 23.829 | 44.173 | 55.969 | 165 | 2 | 73.636 |
| 0 | 1 | 0.624 | 2.725 | 28.461 | 42.980 | 1 | 0 | 53.543 |
| 1 | 1 | 0.950 | 3.360 | 8.374 | 38.233 | 1 | 0 | 57.178 |
| 1 | 2 | 0.891 | 4.245 | 23.709 | 38.096 | 2 | 0 | 53.510 |
| 0 | 2 | 0.781 | 3.774 | 12.545 | 62.177 | 2 | 1 | 53.054 |
| 2 | 2 | 0.986 | 42.691 | 67.808 | 103.262 | 19 | 8 | 52.878 |

The series contained 11 ticks above 50 ms out of 1,200 measured ticks. Sample numbers indicate the worst tick within each 200-tick interval, starting at one. Save duration and heap samples are reported separately in the CSV.

All six trials reached zero subscriptions and zero forced chunks at the first check. The chunk was still loaded at that check, including both tracking-off trials. All six trials passed the final unload check after the fixture dismantled the machinery and retried. This leaves automatic unloading with intact machinery unverified.

## Two-team Flight Recorder follow-up

The original six trials ran without profiling. For the follow-up the same production pack, seed, two-team scenario and JVM limits ran with Zulu 8u514 Flight Recorder using its profile settings. The host remained shared. The test-only benchmark adds one JFR event per timed tick under the optional profile flag. Each marker spans Forge server tick START to END at the fixture's event priority. Minecraft's own tick timer has slightly different boundaries. The [correlator](../../../../tools/forge-1.12.2/packbench/Correlate.java) verifies each marker's index and embedded game duration against the 200 logged values, then finds JFR events overlapping the marker interval. It prints the five slowest ticks and every tick over 50 ms. The listed timestamps are JVM recording times in UTC.

A first instrumentation pass gave 150.845 ms for sample 1 but only 99.246 ms inside that first marker. The revised fixture registers and commits a dummy event before warmup. Its index zero is excluded. Keep the profiled trial separate from the original timings. The JFR probe itself changes code loading and timing.

Use the same setup and shell variables as above, rebuild and copy the test JAR, then run the following commands using the JFR-enabled JDK. Keep the binary recording in the disposable trial directory.

```bash
(cd "$SERVER" && PROFILE=1 SEED="$SEED" bash "$tools/run.sh" 2) > profile.log
trial=$(sed -n 's/^Trial 2 in //p' profile.log)
"$JAVA_HOME/bin/javac" -d "$tools/.build" "$tools/Correlate.java"
"$JAVA_HOME/bin/java" -Xmx400m -cp "$tools/.build" Correlate "$trial/bench.jfr" profile.log
```

[Profile trial output](profile.txt) and [matched JFR events](correlation.txt) include the measured game durations, marker times, stop-the-world GC pause overlaps and selected server-thread events. The event filter covers Java execution samples, native method samples, parks, monitor enter and wait events, and file reads and writes. The profile samples Java execution approximately every 10 ms and native methods every 20 ms. Sparse stacks establish what code was observed, without quantifying its contribution or identifying the cause of a long tick.

The [instrumentation pilot](pilot.txt) had three ticks above 50 ms. Its [event matches](pilot-correlation.txt) include class loading beneath AE2 job planning on sample 1 and two Mekanism component stacks on sample 105. Sample 2 had no matching selected server-thread event. Marker setup overlapped the first measured tick in that pilot.

With marker setup moved to warmup, the follow-up had zero ticks above 50 ms, p95 of 4.629 ms, p99 of 25.958 ms and a maximum of 44.247 ms. The slowest tick was sample 2. Two execution samples there showed class loading during AE2 job submission and class transformation during Refined Storage task creation. Sample 1 showed class transformation under Create Legacy. Neither recording had a GC pause overlapping a measured marker. Both profiled passes matched the production ledger and 170 FTB progress writes. The original six runs did not have JFR instrumentation, so the causes of their individual slow ticks remain unresolved.

## Matched CPU and packet measurements

A [six-trial profiled comparison](encoded/README.md) adds encoded FTB packet counts, payload lengths, server thread CPU clocks and separate timings for the observer loop. The results above remain the original unprofiled comparison and two early JFR runs.
