# Forge 1.12.2 factory checks

These disposable dedicated-server scenarios exercise [core #12](https://github.com/UpperMoon0/Questweft/issues/12), [Create #3](https://github.com/UpperMoon0/Questweft-Create/issues/3), [Mekanism #3](https://github.com/UpperMoon0/Questweft-Mekanism/issues/3) and a small workload for [core #15](https://github.com/UpperMoon0/Questweft/issues/15). The fixtures install separately from the packaged mods.

## Environment

* Minecraft 1.12.2, Forge 14.23.5.2864, Zulu OpenJDK 8u514 Linux x86_64. All production Questweft artifacts are MIT 0.0.1.
* Core 6290e64 with FTB Quests 3156637, FTBLib 2985811, Item Filters 3003364 and FTB Utilities 3157548.
* Mekanism integration c506517 with Mekanism 9.8.3.390 (Ce6I4WUE/KIzASRO5) and Generators (OFVYKsAk/b84Y8s7p).
* Create integration c04514f with Create Legacy (KPid9MeX/FLd6AfVl), MysticalLib 3483816 and MelonLib 6110523.
* [SHA-256 digests](mod-hashes.txt) identify all installed mod files by run directory. AMD EPYC 9V74 host, four CPU quota, 16 GiB container. Each server used two active processors and a 512–1300 MiB heap. Other Cloud work shared this host.

## How to repeat

Use isolated directories for the two packs. Build the three modules at the revisions above with the JDK 8 module wrappers, including reobfuscation, and make the core artifact available to each integration using its configured Maven repository. From the core checkout, with the other repositories alongside it, run the following commands.

```bash
cd tools/forge-1.12.2
export JAVA_TOOL_OPTIONS=-XX:ActiveProcessorCount=2
bash compile-fixture.sh factory
bash compile-fixture.sh create
```

Install the Forge dedicated server and the matching pinned mods above into each disposable server directory. Put `factory.jar` in the Mekanism mods folder and `create.jar` in the Create mods folder. Use an accepted EULA in each root and set `JAVA_HOME` to the JDK 8 directory. Use these server properties, changing the port to 25589 for Create.

```properties
server-ip=127.0.0.1
server-port=25588
online-mode=false
level-name=world
level-type=FLAT
level-seed=1122
spawn-monsters=false
view-distance=3
```

From each prepared root, run the same script with an absolute path to the core checkout. Use the first command for Mekanism and the second for Create.

```bash
bash "$CORE/tools/forge-1.12.2/factory/run.sh" force clean baseline load0 load1 load1 load0 load2 load2 > matrix.log
bash "$CORE/tools/forge-1.12.2/factory/run.sh" force clean baseline > matrix.log
```

The script uses a fresh directory for every trial, cloning the original stopped seed world's config and save. It restarts the same trial directory after a requested stop. Retain the logs and all world copies. Use only disposable worlds because the force mode aborts the JVM.

## Restart protocol

The [Mekanism fixture](../../../tools/forge-1.12.2/factory/src/main/java/dev/nstut/questweft/FactoryFixture.java) and [Create fixture](../../../tools/forge-1.12.2/create/src/main/java/dev/nstut/questweft/MillFixture.java) verify the target chunk is initially unloaded. They explicitly load it, verify the restored binding and count physical machine stacks independently of FTB task totals. Team 41 owns the machine and team 42 must stay at zero. These are FTB server teams without connected clients. The only quest credit comes through normal mod hooks.

The uninterrupted run removes the output obstruction and finishes without an intervening shutdown. The clean run saves active work and requests normal shutdown. The forced run saves and flushes the world and waits for queued disk IO, then calls Forge's abortive exit with code 72. This tests persisted checkpoints across process termination. It does not test unsaved rollback, partial writes or power failure.

For Mekanism, the fixture supplies energy to a basic smelting factory every tick. Each lane starts with two iron ore. A full stack of dirt obstructs the first output. After 250 ticks the expected counts are two iron ingots, four pending ore, team credit two and lane work 0/50/50. At tick 660 the expected totals are six iron ingots, no ore and team credit six. The fixture resets the empty-server entity idle counter to keep machines running beyond 300 ticks. A preliminary run reproduced that vanilla pause at five ingots and five credits. The final matrix uses the counter reset in all modes.

For Create, the fixture turns a real hand crank every five ticks at 16 RPM. Two wool enter the millstone. A full stack of dirt blocks the output for the first 15 ticks. After removing it, the fixture checks for one committed operation and active work on the remaining wool. Two string correspond to one milling operation. The final expected totals are four string in slot 1, no wool and two operations. This early fixture omitted secondary slots. See the [three-slot test](https://github.com/UpperMoon0/Questweft-Create/blob/d35ccc0/docs/evidence/1.12.2/README.md) for all committed outputs.

## Observed restarts

| Machine | At stop and at reload | Final physical output in each run | Final team 41 / 42 |
| --- | --- | --- | --- |
| Mekanism basic smelting factory | Four ore pending, two ingots, two credits, lanes 0/50/50 | Six iron ingots | 6 / 0 |
| Create Legacy millstone | One wool pending, two string, one credit, 16 work units | Four string | 2 / 0 |

Both stop modes matched their independent uninterrupted controls. No pending input earned premature credit. The mill reloaded with zero RPM and retained its work. Turning the crank again restored 16 RPM. The two factories ran in separate packs. These results do not establish storage order recovery or network uptime.

The [Mekanism trace](mekanism-restart.txt) and [Create trace](create-restart.txt) contain the fixture reports. The Mekanism restart fixture JAR used SHA-256 `9d5cc95a1116472f8e92118559898beca9ba34cd5253f4341d8f3634e99a0fad`. A subsequent correction to the separate load test's last polling tick changed only the test JAR digest in the hash list. The restart behavior was unchanged.

Run these checks from the core repository root.

```bash
python3 tools/forge-1.12.2/factory/audit.py restart docs/evidence/1.12.2/mekanism-restart.txt
python3 tools/forge-1.12.2/factory/audit.py create docs/evidence/1.12.2/create-restart.txt
```

## Load comparison protocol

Each separate JVM starts from a copy of the stopped Mekanism seed. The fixture clears the obstruction and installs a second identical factory two blocks east in the same chunk before warmup. No other factory integration is active in these trials. Two Forge fake players use offline UUIDs for WeftA and WeftB. They drive task submissions directly at the start of each overworld tick. The server has no connected clients. This exercises Questweft sampling and real machine ticks but omits network delivery and native player scheduling.

* With tracking off, the fixture removes the original binding before supplying power. Both machines run.
* With one tracking team, team 41 observes the first factory. With two, team 42 owns the second factory. Their 16-block radius scans overlap while ownership keeps each team's credit separate.
* Each tracking team also observes the same local energy through eight sustained objectives with thresholds 1 through 8 J and a duration of 1,000 ticks. The fixture checks for the published 240-tick streak after 250 samples. Legacy progress publishes at 20-tick intervals.
* After 50 warmup ticks, the fixture reads 200 consecutive entries from the server's tick time array in nanoseconds. Minecraft records these before the Forge end-of-server-tick callbacks. The measurements include the overworld sampling event, machines and vanilla work. They exclude the end-of-tick cleanup, setup, explicit saves and heap probes.
* After the samples, the fixture requests full GC, reads used heap, then times a world save including chunk flush and queued IO. It removes both bindings, stops submitting tasks and queues an unload. Ten ticks later it checks the subscription count, poll counter, chunk residency and forced chunks, then repeats the heap probe. The fixture keeps Java references to the machines and fake players throughout, so the cleanup assertion covers only Questweft subscriptions and chunk state.

The run order is 0, 1, 1, 0, 2, 2 tracking teams. The series excludes a preliminary two-team run concurrent with a separate test JVM. For the measured series, the Cloud machine ran one Minecraft process at a time. The off mode keeps Questweft and its event hooks installed. No packets were measured. No CPU, scheduler or GC profile was captured, so the timing differences cannot be attributed to a particular mod. This short test cannot establish live multiplayer limits or capacity for the four-integration pack.

## Observed load

All six runs produced six ingots each. Team credits were 0/0 with tracking off, 3/0 for one team and 3/3 for two teams. Each tracked team made 2,000 measurement calls including warmup. All 8 or 16 active subscriptions expired, polling stopped, the target chunk unloaded and no forced chunks remained. No measured tick exceeded 50 ms. The longest measured tick was 35.544 ms. Save and flush times ranged from 36.587 to 59.779 ms outside the measured ticks.

| Tracking teams | Trial | Median ms | p95 ms | p99 ms | Worst ms |
| --- | --- | --- | --- | --- | --- |
| 0 | 1 | 0.531 | 1.529 | 23.893 | 25.064 |
| 0 | 2 | 0.411 | 0.626 | 1.884 | 4.277 |
| 1 | 1 | 0.594 | 1.041 | 4.490 | 9.514 |
| 1 | 2 | 0.515 | 1.019 | 1.720 | 8.127 |
| 2 | 1 | 0.622 | 1.656 | 11.380 | 29.929 |
| 2 | 2 | 0.692 | 4.285 | 17.882 | 35.544 |

The [raw trace](factory-load.txt) contains 1,200 steady tick measurements. The [CSV](factory-load.csv) includes heap bytes before and after idle cleanup and save durations. Use the following from the core root to reproduce the summary and check the ledger and cleanup assertions.

```bash
python3 tools/forge-1.12.2/factory/audit.py load docs/evidence/1.12.2/factory-load.txt
```
