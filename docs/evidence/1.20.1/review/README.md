# Forge 1.20.1 review regressions

Use the [pinned stack](../README.md) and Java 17. From the repository root run
`./gradlew -p forge-1.20.1 build`. The build passed 61 JVM tests including malformed filenames and unguarded EOF. For the [four server tests](game.txt), copy [the bakery](../examples/weft_bakery.snbt) into the disposable run's config/ftbquests/quests/chapters and run
`./gradlew -p forge-1.20.1 -Pacceptance runGameTestServer` after EULA acceptance. This capture preceded the final directory error hardening. [Packaged checks](replay.txt) used tools/replay-hand-ins.sh and tools/replay-jar.sh with --uuid-only for the latter.

* Use a single operation object across callbacks in a tick. The first progress transition can unlock a started dependency. Completing can unlock another. Both paths snapshot eligibility before mutation. In each case an already-open task counted 7 then 14 while its dependent counted 0 then 7. Replaying the batch gave no extra credit.
* ResourceEvents.fluidProduced resolves the fluid registry before token reservation. Empty, malformed and missing fluids failed. Correcting to water gave 500 mB once. Hand-in previews require a canonical registered item other than air, with the later nonempty item picker taking precedence.
* [Automatic team XP](../auto-repeat/README.md) must have durable payout proof, no outstanding auto rewards, zero remaining task progress and exactly one completion increment on disk and in memory to settle a reset payment.
* Sided inventory wrappers resolve to the same underlying container via the inv field. Forge 47.4.21 sources under net/minecraftforge/items/wrapper show that SidedInvWrapper holds one Container while CombinedInvWrapper concatenates multiple handlers. A union may partially overlap another view, so ambiguous unions are refused. Integrations must expose reliable identities for their own proxies.

## Restart cost

Run `bash tools/forge-1.20.1/receipts/run.sh` with Java 17. Each size starts with a separate seed JVM, checksummed guard and receipt pairs, 95% settled, and a new JVM with a 512 MiB heap and one active processor. To repeat on those files use the printed directory as D and run for each N:

```sh
java -Xmx512m -XX:ActiveProcessorCount=1 -cp "$D" dev.nstut.questweft.ReceiptLoad restart "$D/$N" "$N"
```

Use the current harness with random operation IDs for retries. The initial [fresh run](fresh.txt) used sequential new IDs. The [saved directory run](restart.txt) used random IDs on those same files with two extra settled operations per directory, under concurrent Forge load. These measurements preceded the filename check. They measure journal calls alone, including forced durable writes, excluding player and team saves.

| Input | Pairs | Startup s | First XP lookup ms | XP total ms | Hand-in lookup ms | Hand-in total ms |
|---|---:|---:|---:|---:|---:|---:|
| Fresh | 10k | 2.54 | 0.079 | 236 | 0.011 | 28 |
| Fresh | 100k | 18.55 | 0.054 | 2803 | 0.008 | 173 |
| Saved | 10k | 11.73 | 0.022 | 20 | 0.004 | 52 |
| Saved | 100k | 116.71 | 0.031 | 38 | 0.005 | 30 |

ServerAboutToStartEvent prepares the index before gameplay. Only unresolved fences remain in the lookup maps. The subsequent operator listing change uses the in-memory unresolved entries, including provider credits that no longer fence an order. Use `/questweft receipts page 2` for the next 20. Start again at page one after resolving entries. Settlement always checks the receipt on disk. Never edit receipt files on a running server. Allow startup time proportional to receipt history. Synchronous durability can still exceed a tick under storage pressure. Preserve all receipts. A verified guard isolates damage to that transaction. If identity is unknowable, hand-ins and native reward claims pause globally with a server error and player notice. Stop the server, restore a consistent backup and restart. Never remove a receipt to bypass a fence.

The [paged journal rerun](pages.txt) used the saved directories with four additional terminal receipts each. The updated build passed 62 JVM tests. The first 20-row page took 13.17 ms with 500 open operations and 4.00 ms with 5,000. The test also verifies the second page has no overlap. The second run had a 139-second startup with 100k pairs under load. Durable writes remain significant. The 10k-directory run took 189 ms for the first XP transaction. These synthetic timings do not include FTB saves.

## Independent extension

The [standalone Forge provider](../../../../tools/forge-1.20.1/workshop/Workshop.java) uses only public API calls. It was compiled against the packaged core by a separate javac invocation, loaded through its own mods.toml and tested in the development runtime. The [first server run](workshop.txt) passed four tests including one occupied barrel for the owner, zero for the rival and the registered interval of ten ticks. Its missing resource pack metadata warning led to including pack.mcmeta in the subsequent jar.

Use Java 17 on Linux. Run from a clean build directory after accepting the EULA. The demo uses development mappings.

```bash
set -eu
./gradlew -p forge-1.20.1 build
./gradlew -p forge-1.20.1 -Pacceptance -x downloadAssets prepareRunGameTestServer
provider=$(bash tools/forge-1.20.1/workshop/compile.sh)
dir=forge-1.20.1/build/run-gameTestServer-core
test ! -e "$dir/world"
mkdir -p "$dir/mods" "$dir/config/ftbquests/quests/chapters"
echo eula=true >"$dir/eula.txt"
cp "$provider" "$dir/mods/weftworkshop.jar"
cp docs/evidence/1.20.1/examples/weft_bakery.snbt "$dir/config/ftbquests/quests/chapters/"
set -o pipefail
./gradlew -p forge-1.20.1 -Pacceptance -x downloadAssets runGameTestServer | tee "$dir/workshop-test.log"
grep 'independent workshop jar occupied barrel' "$dir/workshop-test.log"
```

## Combined verification

All [eight combined tests](combined.txt) passed with the same independently compiled demo. Use the [adapter staging procedure](../clients.md), the all-integrations profile and run-gameTestServer-all instead of the core-only directory. [Candidate jar hashes](candidates.sha256) identify the four staged binary inputs and the core used to compile the demo. ForgeGradle's remapper input hashes matched the four staged adapters. The server ran core development classes with the pagination change. The later manual reward fence and click-coordinate fixes postdate this capture.

[Dedicated restart measurements](dedicated.md) cover the real FTB claim and command dispatcher. The first hand-in took 128 ms with 10k receipts and 165 ms with 100k. Both exceeded one 50 ms tick even with the index ready. Native reward claims took 41 and 35 ms respectively. These operations preserve synchronous debit, payout and player-save verification.

## Second review

The [updated core server run](round2.txt) passed four required tests. The normal build passed 64 JVM tests and the packaged journal and 10,000-pair UUID replays passed. Run the same commands above with the current source.

* Before the first positive increment, the operation captures which tasks are locked. The STARTED regression uses an incomplete prerequisite and an already open task. The first batch leaves the dependent at zero. A second operation adds seven. The open task receives both batches.
* Generic Processing.record calls cannot substitute a single operation count for item, fluid, FE, efficiency, typed output or route evidence. The test submits a wrong-type report on each of eight built-in resource types and then uses the same object for a valid 123 FE report. It also checks the typed quantity providers.
* A reduced manual team XP grant can clear FTB progress even though the receipt remains pending. Hand-ins and restored milestones now check the original quest and reward IDs before mutation. The original team, including a provider without a payer, stays fenced. The original payer also stays fenced after changing teams. Replacing a reward ID cannot discard the quest fence. The journal test verifies that unrelated teams and quests remain available and that settlement releases the fence.
* The server dispatcher listed 21 temporary entries across two pages. The current index stores an array of unresolved entries and an operation-to-slot map. Closing an entry moves the tail into its slot. A request copies at most 20 entries regardless of page number. Recheck page one after resolving an entry. Looking up a late page does not iterate over earlier entries.
* The [final journal rerun](indexed.txt) measured page one and the last page on the same directories with six additional settled operations. With 5,000 unresolved entries, the first page took 0.455 ms and page 250 took 0.078 ms. With 500 unresolved entries those times were 0.752 ms and 0.034 ms. The 100k startup took 86.93 seconds and the first durable XP operation 52.97 ms. These are single measurements on shared storage.

### Combined verification after the second review

The [eight-test rerun](combined-round2.txt) used core 549e0a7 and adapter sources from Create 503363c, Mekanism 4068744, AE2 7cbb671 and Refined Storage 999af1d. Follow the standalone provider procedure above in the all-integrations directory with the bakery chapter and staged artifacts. Use the following command after substituting your local Maven directory.

```sh
./gradlew -p forge-1.20.1 -Pacceptance -PstoragePack -PallIntegrations -PquestweftMaven="$staged" -x downloadAssets runGameTestServer
```

The adapter remapper inputs matched the four packaged jars. The [installed rerun](installed-round2.txt) lists hashes for the production stack. It ran on a fresh dedicated loopback server with all five jars, listed zero pending receipts, read back a score of 33, saved and stopped cleanly. To repeat just that profile, prepare the candidates and environment from the [installed test instructions](../packaged/README.md), then run from tools/forge-1.20.1/packaged with CANDIDATES set to an absolute path.

```sh
python3 -B -c 'from dedicated import run, Path, os;run(Path(os.environ["CANDIDATES"]), "all","all")'
python3 -B summarize.py "$CANDIDATES/all"
```

This rerun covers server installation. The isolated client and missing-provider runs retain their original builds. The [reduced grant restart](reduced.md) tests the pending receipt fence independently.

## Shared parts and edited goals

The [server regression](migration.txt) ran the core-only procedure above with the earlier standalone Workshop binary (SHA-256 3f96b7fb948883d6789974e31a20eacbeee36136392f21a13edf3ca66220a4d8). Its occupied barrel still read one for the owner and zero for the rival. All four required tests passed. A second provider exposed four shared units and one private unit per barrel. The linked sum was six, highest and lowest five, rival zero. This fixture tests the aggregation API separately from actual network devices.

Four parallel 20-tick streaks were edited before tick 21. Changing scope or filter while still matching restarted each at one. A higher threshold cleared the third and resetting FTB progress restarted the fourth at one. The existing unedited streak survived its measured miss. The [route test](migration.txt) uses two distinct linked machines and one provider-attested handoff. A partial, reversed, unrelated or rival handoff earns nothing.

### Provider compatibility on Forge 1.20.1

Register from enqueued common setup on both sides before worlds load. Preserve resource IDs, quantity units and existing filter meanings for saved quests. Existing Metrics.Probe, Rule constructors and Processing registration methods remain available. New adapters using the following additions require the matching core build even though the preview version remains 0.0.1. Deploy the five tested jars as a set. No old entry point was removed. For future incompatible semantics register a new ID and retain the old handler until existing chapters have been migrated.

* A Metrics.MultiProbe receives a fresh set for each sum. Use stable equality keys for physical parts and add only successfully observed parts. Return -2 for an entirely duplicate source or -1 for unavailable. Highest and lowest consider each source independently. Never retain the set, team, level or machine references beyond the read.
* EditorRules.itemFilter keeps the native picker. The provider validates the whole typed value including registry, allowed item and bounded tags. A side before the first tag is rejected. A literal @ inside a tag reaches the validator. EditorRules.textFilter handles a provider's own grammar. Both take the optional flag and an error translation key. Validate independently on the server because saved files may bypass the picker.
* EditorRules.noInput preserves observable recipe keys while suppressing input. Use noRecipe with the input flag when no stable recipe key exists. Rules apply on disk and wire reads. Register presentation per metric, with localized quantity formatting and an interval in ticks. Avoid world access in validators and presentation functions.

## Typed output and shared parts

The [four-test server run](round3.txt) includes [FTB claim transitions](claims.md). Use the same procedure and pinned development runtime. Three additions preserve existing registrations.

* Use Processing.registerChemical alongside EditorRules.chemicalOutput with a registry validator. Provide choices with EditorRules.choices. Processing.recordChemical takes a chemical ID and positive committed amount. Supply the consumed ItemStack as the final parameter only when observable. The provider can declare noRecipe with or without an input. Chemical outputs use the typed selector and no item picker. Generic operation reports, item batches and invalid resources gave zero. A corrected chemical report using that same token credited 64 exactly once.
* EditorRules.recipeOnly preserves a stable recipe ID while suppressing and clearing unsupported input and output. The fixture loaded a recipe plus stale bread and apple fields. Only the recipe survived and a callback with empty item evidence counted once.
* Use Processing.recordBatch for the accepted stacks of one item operation. Never pass the original offer when only part was accepted. The fixture credited nine units from stacks of seven and two despite repeating the callback. For linked measurements needing a combined ratio, MultiProbe.finish receives the shared part set and sum once after successful collection. Its default returns the sum. It is never called for an empty or failed evaluation.

The core test uses fixture IDs. See the independent integration repositories for machine-specific checks. These new provider calls require a matching core JAR, including during development with preview version 0.0.1.

## Combined binaries and earlier provider

[All eight tests](combined-round3.txt) passed on Forge 47.4.21 with the updated Core development classes, AE2 aff3205, Create a2210f5, Mekanism 8675e34 and Refined Storage eb805ce. The transcript contains the release JAR hashes and ForgeGradle's four adapter input digests. The normal Core build produced cedf036f… and passed 65 JVM tests. Optional Generators was absent and its optional mixin targets logged class warnings. The server also logged the offline key request failure and default flat-world settings diagnostic.

The team checks used the existing Workshop JAR from the earlier combined6 run, SHA-256 59b165f4bddff4d19b3aab7ecbe86d987fa42eb969a0b074681c42ab56bb90d8, without recompilation. The original occupied-barrel condition still returned owner 1, rival 0 and interval 10. This verifies the extension calls made by that binary. It gives no guarantee for private methods or unrelated providers. Use the [combined procedure](#combined-verification) with the original provider artifact in the new game directory. The provider fixture remains in development mappings. Rebuilding its source verifies source compatibility separately.

The [automatic payment evidence](items.md) includes partial delivery when a random bonus spills out of a full inventory. The [selector test](../menu/README.md#recipe-only-basins-and-chemical-selectors) supplies the exact task tag used in the native Mekanism reaction.

### Adapter regressions on the reviewed branches

| Forge 1.20.1 check | Recorded observation |
| --- | --- |
| [Mekanism miner batch and chemical type](https://github.com/UpperMoon0/Questweft-Mekanism/blob/8675e34262a0037e25d24ce40450c199edc69514/docs/evidence/1.20.1/energy.log.txt) | Two drops gave open/dependent 2/0 then 4/2. Partial acceptance credited one of five. SPS rejected pellet and generic evidence. The saved editor tag recorded 1/1000 after a native reaction. |
| [Generators optional removal](https://github.com/UpperMoon0/Questweft-Mekanism/blob/a377aea828372440ecbca5585d1e4fac3781cc4d/docs/evidence/1.20.1/generator-restore.md) | Three installed boots retained task 63402 and progress 73. The unrelated objective moved from 4 to 6 during absence. |
| [Create mixing and compacting](https://github.com/UpperMoon0/Questweft-Create/blob/a2210f5492c546cef5fa297dc5d53cd03fb6c80f/docs/evidence/1.20.1/assembly9.log.txt) | Reopened and completed both powered basin tasks after clearing unsupported item filters. Wrong recipe and rival credit stayed zero. |
| [Refined Storage percentage](https://github.com/UpperMoon0/Questweft-Refined-Storage/blob/eb805ce4d7b4433b030679dcb97c8773d3109cab/docs/evidence/1.20.1/Weighted01.txt) | Full X, copied X and empty Y gave 50% in both orders for local and network sums. |
| [AE2 processing and topology](https://github.com/UpperMoon0/Questweft-AE2/blob/aff3205273103f0771ff4a405e04774a8eac9be1/docs/evidence/1.20.1/Mounted04.txt) | Two same-owner crafts credited the dependent CPU objective once. Manually supplied item and fluid outputs added no assembly credit. P2P outputs and channels were 1/0. |
