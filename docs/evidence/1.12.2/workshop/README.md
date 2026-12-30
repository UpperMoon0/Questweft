# Forge 1.12.2 workshop and review results

[Play the chapter](../../../../forge-1.12.2/README.md) or inspect the [fixture sources](../../../../tools/forge-1.12.2/workshop/). These runs use MIT 0.0.1, Forge 14.23.5.2864, stable mappings 39, Java 8u514, FTB Quests 1202.9.0.15 (3156637), FTBLib 5.4.7.2 (2985811) and Item Filters 1.0.4.2 (3003364).

[Final builds](final-builds.txt) passed 139 tests. The four adapters were built sequentially against a local copy of core b20eec6. The SHA-1 of the core input to ForgeGradle matched the built JAR, `58ac395d1c20b7c372e054b0dba75c36edc77be2`. [Earlier builds](builds.txt), the editor and combined runs cover separate checkpoints. The final core was retested in the workshop, recovery and receipt trials. A complete five-mod client and factory rerun on that last binary remains outstanding.

## Play and reload

From the [prepared disposable installation](../corrections/README.md) in `tools/forge-1.12.2`, run `bash workshop/run.sh` with JDK 8 and a built module, optionally setting MODULE to its absolute directory. Repeat with KUBE set to the absolute KubeJS JAR path. The runner uses loopback port 25590. It imports six chapter tasks and ten fixture tasks. The separately compiled HotOven condition supplies choices and translated presentation. The server uses deterministic Forge FakePlayers. See the [plain run](listed-plain.txt) and [script run](verified-script.txt). KubeJS 1.1.0.65 (3052392) loaded one script in both JVMs. Its ScriptManager.newPack uses Nashorn on this pin. No Rhino compatibility is inferred.

* Three readings of a shared chest endpoint gave three units. Conflicting readings of three and four gave zero. Independent chests gave six. Two hoppers moved the same loaf through four gross transfers.
* A cold furnace smelted iron ore using planks. At tick 220 the furnace was lit and the 100-tick target had completed. The same binding survived the lit block substitution and a fresh JVM. The unfinished hold showed 20 at reload tick 20 and zero when cold at tick 115. An unchanged edit preserved progress and a dimension change reset the unfinished task.
* WeftA and WeftC contributed 1+2 and 2+1 individually. Partial payments stayed separate. Both retained two bread and seven XP after reload. A disabled repeat failed before debit and a changed paid output was blocked. Rival progress stayed zero.
* WeftD refused XP after a real debit through the hand-in command. Two bread remained. The warning told the player to avoid retrying and named the receipt. One blocker persisted across restart. The [separate recovery test](../damage/README.md) covers an unguarded truncated receipt.
* Invalid, empty and unknown fluid reports left the token available. Corrected water on the same token advanced to 600, replay stayed at 600 and a fresh 400 reached 1,000. The fixture covers ResourceEvents, ProcessingTask.quantity, Processing.record and surrender.
* Mixed outputs gave open cookie, wildcard and sugar tasks 4, 5 and 1 on the first operation. The newly unlocked task stayed at zero and received four on the second operation. The fixture also checks reverse ordering, duplicate units, proof expiry, wrong counts, same-tile reuse and trusted same-tick chains.

[Repeat trials](../traffic/repeat.md) cover manual and automatic claims across restarts. FTB QuestData.setRewardClaimed calls Quest.checkRepeatableQuests and the immediate RESET path. Timed cooldowns and arbitrary ownership proxies remain unverified.

## Offline client

[Editor events](editor.txt) and [audit](editor-audit.txt) cover the mapped offline client on core hash prefix cc2c5110. The authoring driver used loopback port 25594. From a blank chapter WeftA exercised the native fluid picker, oxygen choices for chemical consumption, a stick crafting recipe and an assigned compound task. Cancelled drafts sent zero creation packets. Five other saves used FTB creation packets. WeftB saw the five saved tasks on a fresh server. Removing RS left an unknown provider and preserved the saved configuration. The first driver attempt hit a Java 8 VerifyError and a subsequent attempt targeted the wrong parent field. Both were corrected before these runs. These selections do not cover every layout or provider combination.

| Search | Selected |
| --- | --- |
| [0](author-search-0.png) | [0](author-selection-0.png) |
| [1](author-search-1.png) | [1](author-selection-1.png) |
| [2](author-search-2.png) | [2](author-selection-2.png) |
| [3](author-search-3.png) | [3](author-selection-3.png) |

## Combined workload and limits

[Server extracts](combined.txt), [measurements](combined.csv) and [disk checks](combined-disk.txt) cover core hash prefix 213d7981 with all adapters. Six fresh trials used the same initial world and 2, 0, 1, 1, 0, 2 simulated active teams. Median ticks ranged from 0.55 to 0.86 ms. The worst of 1,200 samples took 44.17 ms. Separate saves took 51.76 to 58.60 ms. Zero, one and two teams emitted 0, 87 and 170 encoded progress packets with 0, 792 and 1,552 payload bytes respectively. All 0, 8 and 16 subscriptions drained. The four string measurement covers the primary slot only.

Keep the [earlier outliers](../packbench/encoded/README.md) and [two-client run](../traffic/README.md) in view. The latter peaked at 276.88 ms. These runs do not establish prolonged full-factory multiplayer performance or freedom from leaks. [10k and 100k receipt benchmarks](../receipts/README.md) retain the synchronous watchdog failures. Background verification allows ticking while claims and payments wait. Operators should check readiness and rejoin for missed login claims. First durable rewards and hand-ins still exceeded 50 ms at both sizes.

## Adapter checkpoints

* [Create d35ccc0](https://github.com/UpperMoon0/Questweft-Create/commit/d35ccc0) and [Mekanism d3de723](https://github.com/UpperMoon0/Questweft-Mekanism/commit/d3de723) group machine and byproduct callbacks by operation.
* [AE2 44a7ad4](https://github.com/UpperMoon0/Questweft-AE2/commit/44a7ad4) counts a P2P output on the carrier node only. Assembler callbacks share a token. CPU completion is separate.
* [RS f3858b8](https://github.com/UpperMoon0/Questweft-Refined-Storage/commit/f3858b8) rejects invalid disk filters before reads. In the pinned RS CraftingTask.update bytecode the order drain at offset 301 precedes updateCrafting at 303 and the false return at 310–311. Iteration and job completion are separate events.
