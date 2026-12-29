# Active storage orders on Forge 1.12.2

The [disposable fixture](../../../tools/forge-1.12.2/storage) checks [Questweft #12](https://github.com/UpperMoon0/Questweft/issues/12), [AE2 #3](https://github.com/UpperMoon0/Questweft-AE2/issues/3) and [Refined Storage #3](https://github.com/UpperMoon0/Questweft-Refined-Storage/issues/3). Each scenario uses a separate server save. All five production mods run alongside a test-only server mod.

## Setup

Use the [factory environment](factory.md#environment) with core 6290e64, Create c04514f, Mekanism c506517, AE2 8d708ea and Refined Storage 452e8c3. Add Applied Energistics 2 rv6-stable-7 (2747063) and Refined Storage 1.6.16 (KDvYkUg3/wEzhu0F6). Build all five Forge 1.12.2 modules with reobfuscation. The fixture compiler reads the AE2 and RS module build classpaths. Set JAVA_HOME to Zulu 8u514.

From the core checkout run these commands. Replace the server path with the root of a private, newly installed Forge 14.23.5.2864 server containing the pinned production mods and dependencies. Use an accepted EULA, loopback IP 127.0.0.1, port 25586, online-mode=false, level-type=FLAT and level-seed=1122. No clients connect. Team 51 owns the linked machine and team 52 acts as the rival.

```bash
cd tools/forge-1.12.2
tools=$PWD
server=/data/disposable-storage
export JAVA_TOOL_OPTIONS=-XX:ActiveProcessorCount=2
bash compile-fixture.sh storage
cp storage.jar "$server/mods/"
cd "$server"
PROVIDER=rs bash "$tools/storage/run.sh" > rs.log
PROVIDER=ae2 bash "$tools/storage/run.sh" > ae2.log
PROVIDER=shared bash "$tools/storage/run.sh" force clean baseline > shared.log
```

The controller creates a stopped seed, then runs uninterrupted, clean-stop and abortive-exit copies sequentially. Force mode flushes world files and queued I/O before Forge exits with code 72. Each restart explicitly loads the previously unloaded target chunk and checks its binding. Only the original process submits an order. The script compares the provider job IDs before and after each restart and requires zero rival progress. Online ticks are consecutive within a process and reset on restart.

## Expected behavior

* Refined Storage uses a creative controller, storage block, crafter and exporter. The fixture builder uses the offline UUID for WeftRS. The crafter converts four iron ingots into 36 nuggets. The full destination chest must stay blocked through the restart, with no credit while the job is pending. Once crafting finishes the network should hold 36 nuggets and the owner should have one completed job. Clearing a single chest slot should move all 36 nuggets to the chest without another credit.
* Applied Energistics 2 uses a creative energy cell, drive with a 1k cell, single-block 1k crafting CPU, interface and molecular assembler. A standalone job should consume four iron ingots and deliver 36 nuggets into ME storage. The CPU should earn one completed job.

* Shared mode connects a real AE2 export bus and an RS exporter to two faces of one chest. The two concurrent jobs convert four gold ingots on AE2 and four iron ingots on RS. Each task should credit the linked team once for its own completed job. After both networks hold the full 36 nuggets of their respective metal, the fixture opens two slots. The chest should receive all 72 items with both networks empty.

The separate runs used the fixture in `1adf08f`. The shared run adds LINKED scope, two independently identified tasks and a chest served by both grids. The production JARs are unchanged. No scenario forces an unsaved crash or retries a cancelled order. The two server teams do not establish connected multiplayer behavior.

## Refined Storage observations

[Raw process results and hashes](storage-rs.txt) record the successful run in force, clean, baseline order. The first development seed rejected an encoded pattern lacking the required Processing flag. The final fixture sets Processing to false and builds a new controlled seed with four ingots.

| Run | Exit codes | Active job before and after shutdown | RS online ticks at checkpoint / restart / finish | Final chest | Owner / rival |
| --- | --- | --- | --- | --- | --- |
| Uninterrupted | 0 | ee4a0b59-bc13-4c33-9fb7-000cadee56e2 | 30 / n.a. / 121 | 36 | 1 / 0 |
| Clean | 0, 0 | e34ba8d9-807f-41e1-8b5e-02b7f032f9cf | 30 / 5 / 121 | 36 | 1 / 0 |
| Forced after flush | 72, 0 | a995a780-9985-4cdb-9586-7d75104c7375 | 30 / 5 / 121 | 36 | 1 / 0 |

Each pending order reported 0% complete with all 27 chest slots full, zero available ingots or nuggets, and no team progress. Each finished order reported 36 stored nuggets, an empty job queue and one owner credit while the chest was full. Clearing one slot moved all 36 into the chest and left the counters unchanged. Both restarted orders retained their original IDs. No cancellations occurred. Online ticks measure the creative controller's canRun condition.

## Applied Energistics 2 observations

[Raw process results and hashes](storage-ae2.txt) record the force, clean and baseline runs. Uptime counts active CPU grid node ticks with an assembled cluster. Each order was busy with zero output and zero credits at the checkpoint. After each restart the same crafting link was still busy with zero output and zero credits. No cancellations occurred.

| Run | Exit codes | Craft ID | Online ticks at checkpoint / restart / finish | Final ME nuggets | Owner / rival |
| --- | --- | --- | --- | --- | --- |
| Uninterrupted | 0 | my8smcbz-dz759u-9y5f | 31 / n.a. / 72 | 36 | 1 / 0 |
| Clean | 0, 0 | my8slc2o-kf8nt0-9y5f | 31 / 1 / 31 | 36 | 1 / 0 |
| Forced after flush | 72, 0 | my8skcsa-fbnzsh-9y5f | 31 / 1 / 41 | 36 | 1 / 0 |

## Shared chest observations

[Raw process results and hashes](storage-shared.txt) cover concurrent orders on both grids. The checkpoint captured one busy AE2 CPU and a 0% RS job. Both teams had zero progress and all 27 chest slots were full. On each restart the fixture waited for the first active CPU tick before sampling both networks. By then RS had run for 32 ticks, reached 75% with 27 available iron nuggets, and still awarded zero credit. Both upstream IDs matched their pre-shutdown values. Neither job was cancelled or resubmitted.

| Run | Exit codes | Online ticks at checkpoint / restart / finish (AE2, RS) | Chest gold / iron | Owner AE2 / RS | Rival AE2 / RS |
| --- | --- | --- | --- | --- | --- |
| Uninterrupted | 0 | 32, 63 / n.a. / 104, 135 | 36 / 36 | 1 / 1 | 0 / 0 |
| Clean | 0, 0 | 32, 63 / 1, 32 / 104, 135 | 36 / 36 | 1 / 1 | 0 / 0 |
| Forced after flush | 72, 0 | 32, 63 / 1, 32 / 104, 135 | 36 / 36 | 1 / 1 | 0 / 0 |

The destination is a downstream chest served by two exporters. This check does not cover two external-storage mounts exposing the same inventory to stock probes.
