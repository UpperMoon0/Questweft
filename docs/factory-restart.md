# Disposable server restarts for issue #12

[The controller](../tools/factory_restart.py) copies a **stopped**, trusted NeoForge 1.21.1 installation with a prepared `world/level.dat`. It starts one JVM at a time with Java 21, a 3 GiB maximum heap, two active processors and the installed NeoForge 21.1.x Unix argument file. Use Linux and Python 3.11 or newer. The controller ignores `run.sh` and `user_jvm_args.txt`. Keep the source self-contained, free of symlinks and external save paths, and allow space for three complete copies. Use a fresh output directory outside the source.

Only accept the [Minecraft EULA](https://aka.ms/MinecraftEULA) if authorized. The flag writes acceptance into the disposable copies only. Each copy sets the Minecraft listener to `127.0.0.1:25675`, offline mode, no secure profile requirement, no query and no RCON. Use `--port` to choose another unused local port. Disable any additional mod listeners in the source. Do not expose offline servers to other machines. No paid accounts, login sessions or access tokens are needed.

## Controller checks

```sh
python3 -B tools/test_factory_restart.py -v
python3 -B tools/factory_restart.py /data/stopped-server /data/results/smoke --smoke --accept-eula
```

The tests use a Python process with fixture snapshots. Smoke mode uses Minecraft's `say` command to verify readiness and stdin before each transition. It checks startup, listener connectivity, process exit and listener closure. No inventory or quest assertions run in smoke mode.

The three copies are named `control`, `clean` and `forced`. Control stays in one process. Clean receives `stop` after the first marker and restarts in place. Forced receives SIGKILL after that marker with no implicit save and also restarts in place. All final stops must exit successfully. The controller retains copies, console logs and `results.json` with JAR and initial level metadata hashes, JVM command, exit statuses and reported snapshots. A partial report can remain after failure. Require exit zero and the final success line. Use `--timeout` for the seconds allowed per marker or shutdown and `--java` for an absolute Java path.

## Instrumented factory runs

```sh
python3 -B tools/factory_restart.py /data/stopped-ae2-full /data/results/ae2-full --accept-eula
```

This mode **requires a prepared factory and server-side instrumentation**. The controller does not build machines, supply player activity, extract FTB data from disk or install functions. For each target prepare separate full-destination and unloaded-chunk scenarios. Include Create processing and a Mekanism factory. Run AE2 and Refined Storage separately, then expose the same destination through both. Record build commits, mod pins, world generation steps, player inputs and deterministic offline UUIDs. Use independent physical output counts. For the shared destination count each committed unit once. Preserve upstream job records to check cancellations.

Supply three server functions. Each must eventually emit exactly one line ending in the marker, phase name and compact JSON. A fixture can emit the marker via a server log or a `say` command. These are illustrative values only.

```text
QUESTWEFT_RESTART before {"committed":2,"pending":3,"task":2,"team":2,"rival":0,"uptime":100,"cancelled":0}
QUESTWEFT_RESTART resume {"committed":2,"pending":2,"task":2,"team":2,"rival":0,"uptime":0,"cancelled":1}
QUESTWEFT_RESTART finish {"committed":5,"pending":0,"task":5,"team":5,"rival":0,"uptime":80,"cancelled":1}
```

* `function questweft:before` must reach a reproducible blocked checkpoint with committed and pending work. Keep the blockage in place. If a durable checkpoint is part of the fixture, record when the server saved it.
* `function questweft:resume` must inspect the blocked state before reconnecting, including in the uninterrupted run. Report cancelled **units** from upstream records separately. The controller checks that pending plus cancelled equals the original pending work and committed inventory is unchanged.
* `function questweft:finish` must reload the target or clear the destination, reconnect, retry only cancelled work and wait for completion. Report elapsed network uptime in ticks and remaining pending units. Uptime must advance from the resume sample. All original work must now be committed once.

Use nonnegative integer counts from the same observation interval and a one-unit-per-item unbounded objective. Report `task` from saved or live objective progress, `team` from team accounting and `rival` from the competing team's delta. At every checkpoint both owner values must match committed units and the rival must gain zero. Save per-machine observations separately when a single aggregate would obscure divergent results.

## Packaged mill and smelting fixture

[LiveFactory](../tools/factory-server/LiveFactory.java) runs in its own disposable mod. It leaves the five packaged JARs unchanged. Use a fresh NeoForge 21.1.240 server directory with the 0.0.1 NeoForge 1.21.1 core and all four adapters, FTB Library 2101.1.41, Teams 2101.1.12, Quests 2101.1.42 and Architectury 13.0.11. Install Create 6.0.10-280 slim, Ponder 1.0.82+mc1.21.1, Flywheel 1.0.6, Registrate MC1.21-1.3.0+67, Mekanism 10.7.20.86, AE2 19.2.20, GuideME 21.1.1 and Refined Storage 2.0.13. Use the exact builds pinned in each adapter's `neoforge-1.21.1/upstream.gradle`.

In the new directory set `eula=true` in eula.txt after acceptance. Use these server.properties entries before generating the world.

```properties
server-ip=127.0.0.1
server-port=25781
online-mode=false
enforce-secure-profile=false
level-type=minecraft\:flat
level-seed=751321
view-distance=3
simulation-distance=3
spawn-protection=0
```

With JDK 21 on PATH run from the Questweft checkout. The first start loads the data pack and creates the stopped seed. The controller copies this seed for each case. Never install the fixture on a gameplay server.

```sh
bash tools/factory-server/prepare.sh /data/new-server
(cd /data/new-server && printf 'list\nstop\n' | java -XX:ActiveProcessorCount=2 -XX:TieredStopAtLevel=1 -Xmx2800m @libraries/net/neoforged/neoforge/21.1.240/unix_args.txt nogui)
python3 -B tools/factory_restart.py /data/new-server /data/factory-results --accept-eula
```

The fixture supplies a creative motor and refills the factory energy buffer every tick. Four cobblestone enter a millstone. Two basic smelting lanes each receive two raw iron. The fixture links both machines to one synthetic team and reads a second team's progress on the same tasks. It saves FTB and the world after the first gravel and two ingots. Both machines still have work pending. The controller compares uninterrupted operation, a normal stop, and a forced exit immediately after that save. It does not test an interrupted world write.

The physical counters are the actual gravel and ingot stacks. The test requires one operation per output, eight final outputs, no pending input and zero rival progress. Both task and team fields report the sum of the owner's two FTB task counters. The individual counters are checked separately. The uptime field tracks consecutive rotating mill ticks in this process. It is independent of storage network uptime. The fixture removes its forced chunk ticket when finished.

A preliminary run used wheat. Create can produce extra flour, so that input cannot support a one-output-per-operation assertion. The fixture uses the deterministic cobblestone recipe instead. Keep failed logs separate from passing results.

## Observed checkpoint results

[Raw machine snapshots, launch flags, exit statuses and SHA-256 hashes](evidence/1.21.1/machine-restarts.json) cover all three paths on 1.21.1. The core was built from the working tree leading to 7bd6c90 before the final editor layout adjustment. The exact binary hash starts with a09e810a. The packaged integrations came from [Create a7023af](https://github.com/UpperMoon0/Questweft-Create/commit/a7023af87c6eed4606245cfc96421301a6f954bd), [Mekanism 89bad32](https://github.com/UpperMoon0/Questweft-Mekanism/commit/89bad3243e8206b5d2e3b7f0622301001458abdb), [AE2 4a522f3](https://github.com/UpperMoon0/Questweft-AE2/commit/4a522f35deb8a16013c1f5a3227ffd21bc4f5439) and [Refined Storage b8610de](https://github.com/UpperMoon0/Questweft-Refined-Storage/commit/b8610de23e3cf69c5890f2f17d7dd45e7fe89f1b).

| Path | Gravel / iron at checkpoint | On resume | Final | Final pending | Rival |
| --- | --- | --- | --- | --- | --- |
| Uninterrupted | 1 / 2 | 1 / 2 | 4 / 4 | 0 | 0 |
| Clean stop | 1 / 2 | 1 / 2 | 4 / 4 | 0 | 0 |
| SIGKILL after save | 1 / 2 | 1 / 2 | 4 / 4 | 0 | 0 |

The expected and observed physical counts and task credits matched at every checkpoint. Five units remained pending through both reloads. This run predates the optional storage instrumentation. It contains no active storage orders, blocked destination or chunk unload. Other supported versions remain untested in this comparison.

Related evidence requests are [Create #3](https://github.com/UpperMoon0/Questweft-Create/issues/3), [Mekanism #3](https://github.com/UpperMoon0/Questweft-Mekanism/issues/3), [AE2 #3](https://github.com/UpperMoon0/Questweft-AE2/issues/3) and [Refined Storage #3](https://github.com/UpperMoon0/Questweft-Refined-Storage/issues/3).
