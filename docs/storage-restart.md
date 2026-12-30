# Active storage orders on NeoForge 1.21.1

[StorageOrders](../tools/factory-server/StorageOrders.java) adds real crafting jobs to the disposable [factory controller](factory-restart.md). It runs inside a separate test mod. Never install the fixture in a production world.

Use Java 21, NeoForge 21.1.240, all five 0.0.1 runtime JARs and their dependencies. The fixture targets AE2 19.2.20, Refined Storage 2.0.13, Create 6.0.10-280, Mekanism 10.7.20.86, FTB Quests 2101.1.42, FTB Teams 2101.1.12, FTB Library 2101.1.41 and Architectury 13.0.11. Keep the same JAR set throughout the experiment. The controller records SHA-256 hashes.

Prepare a fresh local-only server with a flat world configuration, `server-ip=127.0.0.1`, `online-mode=false` and the EULA accepted. Install [the fixture](../tools/factory-server/prepare.sh) before world generation. Start the server once, wait for startup, then issue `stop` without invoking any fixture functions. Keep that stopped seed unchanged. Run one workload at a time from the repository root.

```sh
bash tools/factory-server/prepare.sh /data/new-server
# Start and stop this prepared server once before the following commands.
for mode in ae2 rs both
do
    JAVA_TOOL_OPTIONS="-Dweft.storage=$mode" python3 -B tools/factory_restart.py \
        /data/new-server "/data/results/$mode" --accept-eula --port 25676 --timeout 420
done
```

The default without the JVM property is the two-machine test. The selectors above choose only AE2, only Refined Storage, or both with independent destinations. Each selection runs the control, clean restart and forced exit scenarios. A fresh controller output directory is required for each invocation.

* AE2 uses a real drive with a 1k cell, energy cell, crafting storage, pattern provider and molecular assembler. The CPU calculates and submits a two-stage job for 64 sticks using eight logs. A simulated extraction counts stored sticks without consuming them.
* Refined Storage uses a creative controller, autocrafter, encoded crafting pattern and 1k storage block. The fixture enqueues an upstream internal crafting task for 81 nuggets from nine iron ingots. It reads the result through the network storage component.
* Each completed root job should increment its own linked task once. The other team should receive zero. The tasks use a target of ten to expose duplicate credit. Team UUIDs are fixed fixture identities. These checks exercise no client UI.

Inspect `QUESTWEFT_STORAGE` lines in each console log alongside `QUESTWEFT_RESTART`. Before saving, both enabled jobs must be busy with zero outputs and zero credit. The fixture makes no fresh submission on resume. Continuous online ticks are sampled separately for each network in each process. The counters reset after downtime or a process exit. At finish, compare physical output, provider activity and team progress. Missing upstream output is reported separately from missing credit after completed output. A missing task alone cannot establish whether an upstream cancellation occurred. Inspect each provider's log and saved state.

## Full downstream destination

Use `-Dweft.destination=barrel` alongside the storage selector to attach a real AE2 export bus and Refined Storage exporter to opposite sides of one barrel. Each network keeps its own crafting storage. The shared destination is downstream of both grids. It does not act as an external storage mount. With only one order selected, the other network sends a single control item, a diamond from Refined Storage or an emerald from AE2.

```sh
for mode in ae2 rs
do
    JAVA_TOOL_OPTIONS="-Dweft.storage=$mode -Dweft.destination=barrel" nice -n 1 python3 -B tools/factory_restart.py \
        /data/new-server "/data/results/barrel-$mode" --accept-eula --port 25676 --timeout 900
done
```

The fixture fills every slot with stone before starting either order. It checks the barrel on both sides of the restart and waits for completed output in internal storage. Then it opens three slots and drives the two exporters again. `aeDelivered` and `rsDelivered` report the two item counts in the barrel. Each exporter must drain its selected item from internal storage. The output totals include both storage and barrel to detect duplication. The quest tasks count completed crafting orders. They do not award a second credit for the delivery.

An initial AE2 clean restart stopped because the CPU became active before the export bus. The fixture now waits for both exporters to be online before any submission or checkpoint. It stops on timeout if the exporters remain unavailable.

The forced exit follows an explicit server save. This fixture does not exercise arbitrary mid-save crashes, unloaded targets, or retry after upstream cancellation.

## Observed concurrent storage jobs

[Raw checkpoint results and binary hashes](evidence/1.21.1/storage-restarts.json) cover the `both` mode with independent destinations, using the [same five gameplay binaries as the two-machine run](factory-restart.md#observed-checkpoint-results) and the fixture in `be84ba4`. The fixture JAR hash starts with `f4be5753`. All three runs started with one active CPU job, one active autocrafter order and zero storage credits. Both orders were still active at the resume checkpoint. Each completed once without resubmission. No rival credit or upstream cancellation was observed.

| Path | JVM exit codes | AE2 / RS online ticks on resume | AE2 / RS online ticks at finish | Sticks / nuggets | Completed jobs credited |
| --- | --- | --- | --- | --- | --- |
| Uninterrupted | 0 | 251 / 252 | 1002 / 1003 | 64 / 81 | 1 / 1 |
| Clean restart | 0, 0 | 0 / 0 | 750 / 750 | 64 / 81 | 1 / 1 |
| SIGKILL after save | -9, 0 | 0 / 0 | 750 / 750 | 64 / 81 | 1 / 1 |

Create and Mekanism each finished four operations per run. The machines had one gravel and two ingots before and after the restart with five inputs still pending. Zero online ticks at restart is the initial sample before the uptime counter advances in the new process. Each checkpoint includes physical item counts and the owning team's corresponding FTB counters.

Related follow-ups are [Create #3](https://github.com/UpperMoon0/Questweft-Create/issues/3), [Mekanism #3](https://github.com/UpperMoon0/Questweft-Mekanism/issues/3), [AE2 #3](https://github.com/UpperMoon0/Questweft-AE2/issues/3) and [Refined Storage #3](https://github.com/UpperMoon0/Questweft-Refined-Storage/issues/3).

## Observed shared barrel deliveries

The [AE2 order snapshots](evidence/1.21.1/storage-barrel-ae2.json) use the same five gameplay binaries and initial level metadata as the concurrent test. The downstream delivery fixture JAR hash starts with `07daf21a`. All three AE2 runs retained a full barrel and zero credits while the stick job was active. After three slots opened, the barrel received 64 sticks from AE2 and one control diamond from Refined Storage. The AE2 task received one credit. The other task and the rival team each stayed at zero. The clean and forced paths resumed at one tick of network uptime. Both networks remained online through delivery at 813 and 814 ticks respectively.

The [Refined Storage order snapshots](evidence/1.21.1/storage-barrel-rs.json) use the same seed, gameplay JARs and delivery fixture as the AE2 runs in `276866a`. All three trials reported zero credit while the order was pending. The barrel received 81 nuggets from Refined Storage and one control emerald from AE2 after the obstruction was cleared. Each trial ended with one Refined Storage credit, zero AE2 credits and zero rival credits. The clean restart completed delivery at 824 online ticks and the forced restart at 825. Neither needed a new crafting request.
