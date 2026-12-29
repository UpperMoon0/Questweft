# Measurement editor checks on NeoForge 1.21.1

Start in an empty FTB Quests chapter. Add a quest and an **Items in stock** task. Choose bread and enter a target of `010`. The target should be ten. Empty input, a lone sign, negative numbers and overflow should leave the previous value in place. The active field shows its whole-number range in red while the entry is invalid. Scroll up at the largest accepted integer and check the value stays unchanged. Set a duration of 1200 ticks and grace of 40. Check the preview, cancel, reopen, then save and reopen again.

Each adapter can register a filter rule with `EditorRules.register` alongside its metric. A rule defines the kind of resource, whether a blank filter is allowed, whether a face is supported and a predicate on the registry ID. Providers that accept no filter can call `EditorRules.noFilter`. Registered resource rules accept a face only when supported. Unregistered custom filters and opaque text retain literal `@` characters. Item and fluid stock accept vanilla shorthand such as `bread` or `water`. Block filters require the full namespaced ID. A selected stack replaces the typed ID and retains any suffix. Clear an unsupported suffix in the filter field. Empty picker selections leave text intact.

Use `EditorRules.flag` for a metric that can contribute only zero or one per source. With a single link or a highest or lowest aggregation, enter 0 or 1. To count several active machines, choose multiple links and a sum. Infrastructure accepts a block with a block entity, such as a barrel. Player and team inventory filters use item IDs without a face. Dimension and area scopes require a namespaced dimension ID. Area also requires six integer coordinates such as `-5 1 2 3 4 5`.

When editing processing goals, use a positive rolling window for best mode. Disable sustained and consecutive modes before selecting best. The editor rejects a target when multiplying the units by the number of batches would overflow a signed 64-bit integer.

In the full pack, start with a target of 33. For infrastructure, online networks and active machines, try saving 33 on a single source and verify the warning. Correct the target to 1 before testing the filter. On each invalid attempt press Shift+Enter. The editor should show the problem and preserve the draft. Dismiss the message and correct the filter. Search using the resource's display name where a picker is available.

| Task | Rejected filter | Accepted correction |
| --- | --- | --- |
| Items in stock | `absent_provider:bread` or `minecraft:bread@invalid` | Bread |
| Infrastructure | `minecraft:stone` | Barrel |
| AE2 or Refined Storage online | `minecraft:bread` | Clear the filter |
| Refined Storage disk percentage | `minecraft:bread` | 1k storage disk |
| Create RPM | `create:millstone@north` | Millstone |
| Mekanism machine active | `mekanism:basic_smelting_factory@north` | Basic smelting factory |

For a repeatable client check, use a disposable workspace with JDK 21. Put the four adapter JARs and their supported dependencies in `neoforge-1.21.1/build/editor-test/mods`, excluding core, FTB and Architectury. Set `onboardAccessibility:false` in that profile's `options.txt` for unattended runs. Run under a display or Xvfb.

```sh
QUESTWEFT_EDITOR_PACK=1 QUESTWEFT_CAPTURE_EDITOR=1 ./gradlew -PeditorTest :neoforge-1.21.1:runClient
```

The fixture creates an empty local chapter. Each check calls the registered FTB task type's creation GUI with an ID-zero quest in that chapter, just as the chapter context menu does. A local return screen and callback stand in for quest-tree navigation and network dispatch. It supplies registry stacks for the native search mode because the title screen has no player's creative inventory. It drives the native text overlay, FTB search results, selection button and Shift+Enter handlers. It verifies that invalid input blocks the callback and that the saved task yields the previewed title after reload. The separate stock and rate examples test cancellation and temporary-file reload. Screenshots of the stock editor appear in `build/editor-test/screenshots` under the module. Without `QUESTWEFT_EDITOR_PACK` the fixture omits adapter checks. These are scripted native screen interactions. They do not verify quest-tree placement by mouse, operator permissions or remote packet handling. Provider rules improve editor feedback. Imported data and server-side acceptance still require independent validation.

## Recorded run

The [client log and hashes](evidence/1.21.1/editor-interaction.txt) show seven successful native creation callbacks. A target of 33 was rejected for a single source in infrastructure, both online network tasks and machine activity. Those drafts accepted a linked sum of 33 and saved a single-source target of 1. The other three tasks saved 33. All seven saved 1,200 consecutive ticks. A missing registry key, `absent_provider:bread`, produced a localized warning while the filter, target and duration remained in the draft. The fixture also checked inventory faces, dimension IDs, area corners, conflicting best-rate modes and batch overflow.

The [numeric error](evidence/1.21.1/invalid-number-3.png) shows the field's accepted range after entering `33 RPM`. The reopened stock example shows a separate 128-item target, north face, 1,200 ticks and 40 ticks of grace at [GUI scale 2](evidence/1.21.1/objective-2.png) and [GUI scale 3](evidence/1.21.1/objective-3.png). Both captures use a 1280 × 800 window. The disabled preview row is dimmer than the editable fields. The missing-key check uses a deliberately absent registry entry. Removing a provider from an existing world and legacy layouts remain outside this run.

## Reopening the chapter on another client

The [network test](../tools/editor-network-1.21.1/README.md) extends the creation callback with the same placement packet FTB sends from its quest panel. An operator creates the objectives in a blank chapter. A separate server process loads the saved chapter and a non-operator checks it with a fresh client. The [transcript](../tools/editor-network-1.21.1/results.txt) records both clients' previews, progress and hover readings for each pair of target states. Grid placement is scripted. The client checks progress beginning to accrue and does not wait for a full minute of sustained operation.
