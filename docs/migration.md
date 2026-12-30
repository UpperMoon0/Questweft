# Port a workshop chapter

Use the [workshop files](../examples/README.md) in a disposable instance. Start with the [pinned dependencies](compatibility.md) and read the [validation report](validation.md). The [task catalog](task-index.md) counts labels, including read-only placeholders. Check each integration's registration conditions and tests before promising a goal. Treat any uncited scenario as untested. No 26.1.2 workshop exists for Create, Mekanism or AE2. Their upstream release limitations are independent of test coverage.

With all five checkouts side by side, run `python3 -B tools/check-chapters.py` from the Core root to check workshop IDs, references, labels and contract values across 22 targets. The check reads only the subset of SNBT and JSON5 used by these examples. Test the import with the target FTB version separately.

## Check the files with the matching readers

Run `python3 -B tools/read-chapters.py` from Core with the five sibling checkouts, Python 3.11+, the [build JDKs](api.md) and access to the pinned Gradle dependencies. It reads the 22 stock workshop chapters in a temporary directory through each target’s own FTB libraries. The 1.12.2 check covers the index, chapter and quest files. The other ports read the single chapter file. The tool compares task types and hexadecimal IDs with the parsed data. Run `python3 -B tools/test_chapters.py` for malformed examples.

| Target | Reader | Result |
|---|---|---|
| Forge 1.12.2 | FTB Quests 1202.9.0.15 SNBT | 5 chapters, 17 files |
| Forge 1.16.5 | FTB Library 1605.3.5-build.724 SNBT | 5 chapters |
| Forge 1.20.1 | FTB Library 2001.2.13 SNBT | 5 chapters |
| NeoForge 1.21.1 | FTB Library 2101.1.41 SNBT | 5 chapters |
| NeoForge 26.1.2 | FTB Library 26.1.2.13 Json5Util | 2 chapters |

All 34 file reads passed. The separate structural checker verifies the stock tasks, thresholds, filters, aggregation, smelting contract and compound references. These checks do not register tasks in a running game. The [recorded client and server runs](editor-validation.md#coverage-by-port) use different chapters. A live import of the shared pantry and adapter examples against the packaged matrix remains unverified.

### Separate NeoForge adapter imports

Run `python3 -B tools/check-imports.py` to regenerate each combined adapter chapter in memory, compare the file, and check task IDs and types against the recorded server import. The check also verifies a binary hash entry for each expected module. Use the recorded manifests to identify those builds. The results do not imply that every task was completed.

| Version | Chapter | Recorded tasks | Binaries |
|---|---|---:|---|
| 1.21.1 | [SNBT](../tools/workshop-1.21.1/adapters/adapter_workshop.snbt) | [23](evidence/1.21.1/review/import.txt) | [Five modules](evidence/1.21.1/review/import.sha256) |
| 26.1.2 | [JSON5](../tools/workshop-26.1.2/adapters/adapter_workshop.json5) | [7](evidence/26.1.2/review/import.txt) | [Core and Refined Storage](evidence/26.1.2/review/import.sha256) |

Before upgrading either NeoForge port, review [selector migration](evidence/1.21.1/review/README.md#migration). Output-only tasks can drop obsolete recipe and input filters while preserving progress. An impossible objective might then start earning credit. Narrow the output or disable the quest before upgrade if those restrictions matter. A recipe-less operation may still retain an observed input.

## Rebuild the pantry and smelting contract

1. Stop the server. Archive the world, player files, quest definitions, scripts and matching client and server JARs. Record SHA-256 digests. Preview builds share the same version. Use a fresh destination instance for a cross-version port.
2. Open the source and destination chapters side by side. Forge 1.12.2 identifies the chapter and each quest by folder and file name. Newer versions put chapter, quest and task IDs in one file. Use quoted hexadecimal strings even for values made entirely of digits. SNBT uses long quantities such as `64L`. JSON5 uses `64`.
3. Recreate the tasks first. Record the actual IDs from the destination editor. Map **task** IDs in the compound, commands and scripts. The example mapping below applies only to these files. Regenerate IDs on collision. Never rename a progress save to convert it.
4. Recheck all filters in the destination registry. Legacy water is `water`, modern water is `minecraft:water`. Change dimension `0` to `minecraft:overworld`. Before 1.20.1 use `minecraft:iron_ore` for the [furnace fragment](../examples/furnace.snbt) on our supported targets. Leave recipe blank on 1.12.2. The workshop accepts any input yielding iron ingots.
5. Recreate the links as a member of the intended team. Check claims and both teams' results with the [playthrough](../examples/README.md). Restart with a partial order and again after completion. Test reward claims separately. Follow the [rollback procedure](pack-guide.md#upgrade-or-roll-back) if an old claim, receipt or window appears under the wrong task.

| Objective | 1.12.2 task uid | Later task id |
|---|---|---|
| Pantry | `61100011` | `6110000000000011` |
| Four ingots | `61100012` | `6110000000000012` |
| Both milestones | `61100013` | `6110000000000013` |

The compound's `members` changes from `61100011,61100012` to `6110000000000011,6110000000000012`. It keeps `required` at 2. For an independent seasonal personal order, generate a fresh ID. Existing receipts follow the player across teams and survive shared resets.

## Field checklist

| Saved fields | Meaning and failure checks |
|---|---|
| `type`, `id` or `uid` | Use a registered namespaced task type and a unique nonzero task identifier. Restore missing providers before saving. Recovery depends on the port. |
| `scope`, `dimension`, `radius`, `corners` | Use the [scope table](scopes.md). Default SINGLE uses the first link. Radius accepts 0–256 blocks and defaults to 16. AREA needs six inclusive integer coordinates and a dimension. DIMENSION also needs a dimension. Inventory scopes apply to core item stock. |
| `aggregation` | SUM, HIGHEST or LOWEST over available readings. Use HIGHEST for one sufficiently fast device. Do not sum RPM to measure one shaft. Events count actual commits. |
| `filter`, `comparison`, `threshold` | See [stock faces](pack-guide.md#select-one-face) and the adapter tables for resource IDs and units. MINIMUM and MAXIMUM include equality. EXACT requires equality. Use a nonnegative whole threshold. A missing reading fails even at zero. |
| `interval` | Forge 1.12.2 snapshot interval only. Enter 1–20 ticks. Missing or out-of-range values use 20. A positive duration samples every tick regardless of this setting. |
| `duration`, `grace` | Server ticks. Zero duration checks snapshots. Positive duration requires consecutive qualifying ticks. Up to 72,000 consecutive observed misses can pause a streak. Missing observation or a restart breaks an unfinished streak. |
| `input`, `output`, `recipe` | Exact event identifiers. Leave unsupported fields empty. A required field missing from an event prevents credit. Check [provider units](resources.md) and use the exact payment item for hand-ins. |
| `count`, `batches` | Positive whole units or operations per batch and a positive multiplier. Product must fit a signed 64-bit integer. Efficiency uses one batch of 1–10,000 basis points and no time window. |
| `window`, `sustain`, `consecutive`, `best` | Window 0 accumulates. A rolling window is 1–72,000 ticks. Choose at most one of positive sustain ticks, consecutive intervals (maximum 36,000 ticks each) or retaining the best rolling quantity. Disable all for hand-ins. [Contract rules](contracts.md) describe expiry, resets and reward timing. |
| `renew`, `personal_xp` | Forge 1.16.5 supports renewal after a team payout for eligible single-task orders. Personal hand-ins instead issue 0–1,000,000 XP points once per player. Read [payment and save rules](orders.md) before changing terms. |
| `members`, `required` | Up to 64 distinct comma- or whitespace-separated hexadecimal task IDs in at most 2,048 characters. Use at most 8 digits each on 1.12.2 or 16 later. Zero requires all, one requires any. Missing, nested, duplicate or same-quest references invalidate the objective. |

## Diagnose a failed migration

Test with a fresh team before copying progress. These are fault-isolation steps. See the [port evidence table](editor-validation.md#coverage-by-port) for the narrower set of recorded client runs.

| Symptom | Check | Recovery and control |
|---|---|---|
| Chapter missing or another quest changed | Check the chapter path, legacy index, file name and all IDs for collisions. | Restore the backup. Reassign colliding IDs and update compound references before loading. Confirm that the original quest is unchanged. |
| A preserved task is unavailable | Check the server and client provider set and loader versions. | Restore the matching adapter before editing. Reopen the saved definition and verify the filter survived. |
| Task ignores a second machine | Check SINGLE versus LINKED, dimension, claim ownership and loaded block types. | Link both endpoints to the same team. Remove one link temporarily and compare SUM with HIGHEST. Use an unrelated team as the negative control. |
| Area task shows no reading | Check dimension, six corner coordinates, radius, loaded chunks and ownership. | Start with a one-block area around an owned barrel. Test the boundary with one more barrel outside it. |
| Stock passes too early or never passes | Check item identity, direction suffix, empty filter, units and comparison. | For a minimum of 64, try 63 then 64. A missing capability must remain unavailable at zero. A genuine empty reading can satisfy EXACT 0. |
| Timer resets despite grace | Separate observed misses from unloaded targets and missing players. | With grace 2, miss twice then recover. Three consecutive observed misses should reset. Test restart independently. |
| Finished work earns nothing | Verify that the provider observes a real commit and that the task was open before it began. | Clear unsupported recipe and ingredient selectors. Try one known recipe. Repeat a simulated transfer and a cancelled job and check for zero extra credit. |
| A rate spikes or expires | Check batch multiplication, window, sustained duration, best and consecutive settings. | Use one mode. Submit one batch, stop production and wait beyond the window. A retained best and a live rate have different expiry rules. |
| A reward appears unpaid | Check team or personal scope, held stack, existing receipt and FTB claim state. | Freeze retries. Follow [receipt recovery](orders.md#duplicate-notifications-and-recovery) before placing a new order. Never clear an uncertain debit to force another payout. |
| A compound stays at zero | Check the member list against the saved task IDs and required count. | Use two tasks on other quests. Verify one completion with required 1 and both with required 2. Replace dangling IDs after import. |

Run `python3 -B tools/check-fields.py` to compare the table with the fields written by the four Core task and scope classes on each port. This checks field coverage. It cannot verify the behavior of every adapter or FTB reward type.

## Providers and editor checks

Use the [KubeJS binding example](resources.md#optional-kubejs-binding) from a trusted server completion handler. The optional startup script requires Java access and targets 1.16.5 onward. Remove duplicate hooks before enabling a script. Never report vanilla smelting or hopper pushes twice. For a custom machine, follow the [Java registration example](api.md) and return an unavailable reading when the capability is absent.

Check the [editor walkthrough](editor-validation.md), [1.20.1 saved chapter](evidence/1.20.1/submission/factory_goals.snbt) and [26.1.2 editor captures](../tools/client-26.1.2/README.md). These cover specific fixtures. Record save, cancel, reopen, reconnect and missing-provider behavior separately for each new task family. For large packs, start with explicit links and short lists. See [server guidance](pack-guide.md) before enabling broad searches.
