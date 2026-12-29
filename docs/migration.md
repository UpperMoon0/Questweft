# Port a workshop chapter

Use the [workshop files](../examples/README.md) in a disposable instance. Start with the [pinned dependencies](compatibility.md) and read the [validation report](validation.md). The [task catalog](task-index.md) counts labels, including read-only placeholders. Check each integration's registration conditions and tests before promising a goal. Treat any uncited scenario as untested. No 26.1.2 workshop exists for Create, Mekanism or AE2. Their upstream release limitations are independent of test coverage.

With all five checkouts side by side, run `python3 -B tools/check-chapters.py` from the Core root to check workshop IDs, references, labels and contract values across 22 targets. The check reads only the subset of SNBT and JSON5 used by these examples. Test the import with the target FTB version separately.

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
| `duration`, `grace` | Server ticks. Zero duration checks snapshots. Positive duration requires consecutive qualifying ticks. Up to 72,000 consecutive observed misses can pause a streak. Missing observation or a restart breaks an unfinished streak. |
| `input`, `output`, `recipe` | Exact event identifiers. Leave unsupported fields empty. A required field missing from an event prevents credit. Check [provider units](resources.md) and use the exact payment item for hand-ins. |
| `count`, `batches` | Positive whole units or operations per batch and a positive multiplier. Product must fit a signed 64-bit integer. Efficiency uses one batch of 1–10,000 basis points and no time window. |
| `window`, `sustain`, `consecutive`, `best` | Window 0 accumulates. A rolling window is 1–72,000 ticks. Choose at most one of positive sustain ticks, consecutive intervals (maximum 36,000 ticks each) or retaining the best rolling quantity. Disable all for hand-ins. [Contract rules](contracts.md) describe expiry, resets and reward timing. |
| `renew`, `personal_xp` | Forge 1.16.5 supports renewal after a team payout for eligible single-task orders. Personal hand-ins instead issue 0–1,000,000 XP points once per player. Read [payment and save rules](orders.md) before changing terms. |
| `members`, `required` | Up to 64 distinct comma- or whitespace-separated hexadecimal task IDs in at most 2,048 characters. Use at most 8 digits each on 1.12.2 or 16 later. Zero requires all, one requires any. Missing, nested, duplicate or same-quest references invalidate the objective. |

## Providers and editor checks

Use the [KubeJS binding example](resources.md#optional-kubejs-binding) from a trusted server completion handler. The optional startup script requires Java access and targets 1.16.5 onward. Remove duplicate hooks before enabling a script. Never report vanilla smelting or hopper pushes twice. For a custom machine, follow the [Java registration example](api.md) and return an unavailable reading when the capability is absent.

Check the [editor walkthrough](editor-validation.md), [1.20.1 saved chapter](evidence/1.20.1/submission/factory_goals.snbt) and [26.1.2 editor captures](../tools/client-26.1.2/README.md). These cover specific fixtures. Record save, cancel, reopen, reconnect and missing-provider behavior separately for each new task family. For large packs, start with explicit links and short lists. See [server guidance](pack-guide.md) before enabling broad searches.
