# NeoForge 26.1.2 acceptance

Questweft 0.0.1 supports **core and Refined Storage** on this target. The [master tracker](https://github.com/UpperMoon0/Questweft/issues/10) lists the reasons Create, Mekanism and AE2 lack supported builds here. Their machine, multiblock and shared-network cases belong on other supported targets. The checks below apply only to Minecraft 26.1.2.

## Builds and reproduction

Use JDK 25, Gradle 9.8.0, NeoForge 26.1.2.76, FTB Library 26.1.2.13, Teams 26.1.2.5, Quests 26.1.2.10 and Refined Storage 3.5.0 (`l1fy4PmE`). The [server record](evidence/26.1.2/server.txt) gives the artifact hashes and pass markers. The development GameTest runs passed **3/3 required tests in core** and **2/2 with the adapter**. The record pairs core [0f61c95](https://github.com/UpperMoon0/Questweft/commit/0f61c95) with adapter [d9247da](https://github.com/UpperMoon0/Questweft-Refined-Storage/commit/d9247da). A later time-unit correction in core [20d309e](https://github.com/UpperMoon0/Questweft/commit/20d309e) passed 51 JVM tests. The [adapter verification](https://github.com/UpperMoon0/Questweft-Refined-Storage/blob/d9247da/neoforge-26.1.2/README.md#verification) reports 21 JVM tests. These counts describe separate runs.

In a disposable core checkout, start at the repository root. Retain the first GameTest profile for the second invocation so it can read the earlier JSON5 snapshot.

```sh
cd neoforge-26.1.2
bash gradlew --max-workers=1 build
bash ../tools/replay-hand-ins.sh build/libs/questweft-neoforge-26.1.2-0.0.1.jar
bash gradlew --max-workers=1 -Pacceptance runGameTestServer
bash gradlew --max-workers=1 -Pacceptance runGameTestServer
```

Use the [adapter's separate GameTest setup](https://github.com/UpperMoon0/Questweft-Refined-Storage/blob/d9247da/docs/upstreams.md#physical-transfer-acceptance) with matching core and FTB dependencies. The [client setup](../neoforge-26.1.2/README.md#scripted-editor-check) uses a separate profile. The GameTest and editor profiles load test classes and disable packaging.

## [#11](https://github.com/UpperMoon0/Questweft/issues/11) · Interrupted hand-ins

**Verified.** The [core server fixture](../neoforge-26.1.2/src/acceptance/java/dev/nstut/questweft/QuestweftGameTest.java) removed an item in a failing external callback. The order received zero credit, a reconstructed operation was refused, and the pending receipt survived inspection. The test denied unauthorized resolution, restored the item manually and voided the receipt. It also rejected two incomplete JSON5 team records.

A survival FakePlayer with the deterministic offline identity `Weft26` started with eight bread. Paying three and replaying the settled operation left five in hand, three saved team units and seven XP. Two explicit claims of a shared seven-XP reward left **14 saved XP, one FTB claim and a settled receipt**. Automatic claiming was disabled. The test checked the held stack in memory and read back XP, the claim marker and the saved team state.

The [packaged journal driver](../tools/HandInReplay.java), run by [replay-hand-ins.sh](../tools/replay-hand-ins.sh), ran in three JVMs. The first halted with exit 71 after writing receipts at several stages. The next two reconciled and verified operation, payer, team, quest, task, item, amount and prior progress. Replays and repeated resolutions were refused, and a fresh offer succeeded after settlement. Damaged receipts and an orphan guard blocked affected requests while allowing unrelated work. These tests use journal records and simulated changes of team ID.

**Still open.** Run a packaged dedicated server through separate exits before debit, after removal, after credit and inside the native reward claim. Compare the same player's inventory, team progress and XP with an independent ledger through reconnect, replay, fresh payment and a second recovery. Exercise real offline team reassignment, automatic claims, a competing teammate and a non-operator using the reconciliation commands. The [operator procedure](orders.md) and [26.1.2 save locations](../neoforge-26.1.2/README.md#receipt-recovery) describe recovery. The journal's authorization flag alone cannot establish in-game permissions. Parent issues [#2](https://github.com/UpperMoon0/Questweft/issues/2) and [#6](https://github.com/UpperMoon0/Questweft/issues/6) remain relevant.

## [#12](https://github.com/UpperMoon0/Questweft/issues/12) · Active orders across restart

**Verified.** The core barrel fixture recovered a previous process's JSON5 snapshot at 32 units and reloaded the objective at 64. The team codec kept readings of 32 and zero separate. Two aliased barrel views counted once. A furnace credited one smelt with seven ingots already present. Returning three loaves through the hopper produced six transfers without new delivery credit.

The [RS controller fixture](https://github.com/UpperMoon0/Questweft-Refined-Storage/blob/d9247da/neoforge-26.1.2/src/acceptance/java/dev/nstut/questweft/refined_storage/ControllerGameTest.java) exercised full and partially available barrel destinations, retries, circulation and removal. Gross traffic measured three in each direction and cleared after removal. A separate simulated sink accepted seven of 32, leaving 25 in storage. With one cancelled plan and one successful two-stage plan, the bound team recorded **81 nuggets, nine final operations and one root job**. The cancelled plan, intermediate order and rival team earned no order credit. The fixture supplied the plan and used in-memory network storage. The [upstream task snapshot tests](https://github.com/UpperMoon0/Questweft-Refined-Storage/blob/d9247da/neoforge-26.1.2/src/test/java/dev/nstut/questweft/refined_storage/CraftingLifecycleTest.java) separately restored pending output in a JVM. See the [adapter results](https://github.com/UpperMoon0/Questweft-Refined-Storage/blob/d9247da/docs/acceptance.md) for the transfer checks.

**Dedicated restart verified.** The [nine-process RS replay](../tools/rs-restart-26.1.2/README.md) used the same stopped seed, real disk and full barrel for all three paths. At the active checkpoint the disk held 18 nuggets, the original order held seven ingots and FTB showed two operations and zero job credits. The clean restart and forced halt after a flushed save both resumed the original task ID without resubmission. No upstream cancellations occurred. Each path rejected 15 delivery attempts before the obstruction was cleared. Each finished with 81 nuggets in the barrel, nine operations, one job and no rival credit. A further restart checked the result for 25 samples on each path. The [trace summary](../tools/rs-restart-26.1.2/results/summary.json) separates observed uptime by process.

The fixture submits a plan directly and tests a full destination. Arbitrary failures during file writes, upstream cancellation during downtime and simultaneous AE2 access are outside this evidence. See [RS #3](https://github.com/UpperMoon0/Questweft-Refined-Storage/issues/3), [core #6](https://github.com/UpperMoon0/Questweft/issues/6) and the [other three adapters' 1.21.1 coverage](storage-restart.md#observed-concurrent-storage-jobs).

## [#13](https://github.com/UpperMoon0/Questweft/issues/13) · Timed objectives in the editor

**Verified.** The [native client log](evidence/26.1.2/editor-interaction.txt) records four blank-chapter creation callbacks. Corrected objectives reopened with 33 bread, one barrel, one online network and 33% usage for a 1k storage disk, each for 1,200 ticks. The fixture drove display-name search and selection where applicable, numeric input and Shift+Enter. It rejected stone as infrastructure, bread as a disk, invalid faces, incompatible rate modes, overflowing totals and a single-source flag target of 33. A separate [stock edit](../neoforge-26.1.2/src/editorTest/java/dev/nstut/questweft/EditorFixture.java) preserved 64 on cancel, distinguished a one-time reading from a sustained preview and reloaded 128 bread on the north face with 40 ticks of grace. See [scale 2](evidence/26.1.2/objective-2.png), [scale 3](evidence/26.1.2/objective-3.png) and the [numeric range error](evidence/26.1.2/invalid-number-3.png) at 1280 × 800.

**Still open.** The offline title screen used local item holders, omitted the networked title setter and intercepted creation before dispatch. Verify full mouse placement, a missing provider in an existing pack, field-level feedback and draft retention with the actual catalog. The capture predates the missing-resource translation and `absent_provider:bread` assertion. Save to a server, restart, compare a second client's objective and measure progress below and above target. Narrow legacy layouts require their own port. See [#4](https://github.com/UpperMoon0/Questweft/issues/4).

## [#14](https://github.com/UpperMoon0/Questweft/issues/14) · Player diagnostics

**Verified.** [Hover tests](../neoforge-26.1.2/src/test/java/dev/nstut/questweft/HoverTest.java) cover request throttling, watch expiry, rejection of stale and wrong-team replies, and the wire representation of progress and grace. [Condition tests](../neoforge-26.1.2/src/test/java/dev/nstut/questweft/ConditionTest.java) distinguish unavailable readings from zero. [Window tests](../neoforge-26.1.2/src/test/java/dev/nstut/questweft/WindowTest.java) exercise grace, reset and elapsed time. The editor checked that only a minimum comparison gives low-value advice.

**Still open.** With the quest screen open, trigger and repair a missing link, denied access, unloaded target, offline RS network and blocked prerequisite. Check that each message explains the next step. Verify a slow machine's current value, target, units, rolling window and remaining time, including the difference between zero and unavailable. Capture before and after repairs and after reconnect for two teams and a non-operator. Check grace, stale messages, private data and chunk loading. The editor screenshots above show authoring only. A broken Mekanism multiblock requires another supported version. See [#4](https://github.com/UpperMoon0/Questweft/issues/4).

## [#15](https://github.com/UpperMoon0/Questweft/issues/15) · Live factory cost

The [capacity tracker](https://github.com/UpperMoon0/Questweft/issues/7) calls for repeated matched runs. The supported modules on 26.1.2 are core and Refined Storage. The [four-adapter measurements](../tools/factory-load-live/README.md) apply to 1.21.1 only.

**Verified workload.** The [six isolated GameTest servers](../tools/load-26.1.2/README.md) ran with two furnaces and two independently powered RS networks. Both furnaces smelted one ingot in every run. Off, one-team and two-team modes had 0, 16 and 32 sustained subscriptions respectively. Each active team earned one production credit and the 16 sustained counters reached 260 ticks. The [1,650 samples and saved FTB records](../tools/load-26.1.2/results/) passed the independent audit. Both subscription maps, cached readings, searches, owners and links returned to zero after removal.

Over 219 steady ticks per run, the two off medians were 0.183 and 0.461 ms. One team measured 0.467 and 0.518 ms, and overlapping areas measured 0.722 and 0.755 ms. Two of 1,314 steady ticks exceeded 50 ms, one off and one with a single team. Synchronous saves took 923–1,925 ms and were excluded. The runs shared Cloud hardware with other work. The results do not isolate the cause of either outlier or establish sustained server capacity.

**Verified traffic.** A separate [one-client TCP run](../tools/packet-load-26.1.2/README.md) measured encoded packet IDs and bodies for six 260-tick windows. The two off windows carried no FTB or Questweft payloads. With 16 advancing objectives, FTB sent 246 and 243 payloads (14,960 and 14,801 bytes). With the online tooltip active, Questweft also returned 14 and 13 readings. This verifies transport for the live online reading. The fault and repair scenarios in #14 remain open.

**Still open.** Repeat on identical copies of a stopped dedicated save with fixed chunk tickets and deterministic connected players for off, one and overlapping teams. The six timing worlds shared a seed and setup with different placement coordinates. Their teardown removed machines. Check natural chunk unload, forced tickets and polling after departure. Measure resource reload separately and profile outliers before attributing them. The packet windows used a single network and player in another process. Active RS jobs and a longer soak remain untested. No supported four-adapter workload exists on 26.1.2.
