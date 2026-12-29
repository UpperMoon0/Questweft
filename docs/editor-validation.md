# Measurement editor checks on NeoForge 1.21.1

Start in an empty FTB Quests chapter. Add a quest and an **Items in stock** task. Choose bread and enter a target of `010`. The target should be ten. Empty input, a lone sign, negative numbers and overflow should leave the previous value in place. Scroll up at the largest accepted integer and check the value stays unchanged. Set a duration of 1200 ticks and grace of 40. Check the preview, cancel, reopen, then save and reopen again.

Each adapter can register a filter rule with `EditorRules.register` alongside its metric. A rule defines the kind of resource, whether a blank filter is allowed, whether a face is supported and a predicate on the registry ID. Providers that accept no filter can call `EditorRules.noFilter`. Registered resource rules accept a face only when supported. Unregistered custom filters and opaque text retain literal `@` characters. Item and fluid stock accept vanilla shorthand such as `bread` or `water`. Block filters require the full namespaced ID. A selected stack replaces the typed ID and retains any suffix. Clear an unsupported suffix in the filter field. Empty picker selections leave text intact.

In the full pack, try these edits with a target of 33. On each invalid attempt press Shift+Enter. The editor should show the problem and preserve the draft. Dismiss the message and correct the filter. Search using the resource's display name where a picker is available.

| Task | Rejected filter | Accepted correction |
| --- | --- | --- |
| Items in stock | `minecraft:bread@invalid` | Bread |
| Infrastructure | `minecraft:stone@north` | Stone |
| AE2 online | `minecraft:bread` | Clear the filter |
| Refined Storage disk percentage | `minecraft:bread` | 1k storage disk |
| Create RPM | `create:millstone@north` | Millstone |
| Mekanism machine active | `mekanism:basic_smelting_factory@north` | Basic smelting factory |

For a repeatable client check, use a disposable workspace with JDK 21. Put the four adapter JARs and their supported dependencies in `neoforge-1.21.1/build/editor-test/mods`, excluding core, FTB and Architectury. Set `onboardAccessibility:false` in that profile's `options.txt` for unattended runs. Run under a display or Xvfb.

```sh
QUESTWEFT_EDITOR_PACK=1 QUESTWEFT_CAPTURE_EDITOR=1 ./gradlew -PeditorTest :neoforge-1.21.1:runClient
```

The fixture creates an empty local chapter. Each check calls the registered FTB task type's creation GUI with an ID-zero quest in that chapter, just as the chapter context menu does. A local return screen and callback stand in for quest-tree navigation and network dispatch. It supplies registry stacks for the native search mode because the title screen has no player's creative inventory. It drives the native text overlay, FTB search results, selection button and Shift+Enter handlers. It verifies that invalid input blocks the callback and that the saved task yields the previewed title after reload. The separate stock and rate examples test cancellation and temporary-file reload. Screenshots of the stock editor appear in `build/editor-test/screenshots` under the module. Without `QUESTWEFT_EDITOR_PACK` the fixture omits adapter checks. These are scripted native screen interactions. They do not verify quest-tree placement by mouse, operator permissions or remote packet handling. Provider rules improve editor feedback. Imported data and server-side acceptance still require independent validation.

## Recorded run

The [client log and hashes](evidence/1.21.1/editor-interaction.txt) show six successful native creation callbacks. Each attempted an invalid unit suffix and duration, then saved a target of 33 and 1,200 consecutive ticks after correcting the filter. This common numeric input tests editing and serialization. For gameplay, choose a target that fits the linked hardware, such as one online network.

The reopened stock example shows a separate 128-item target, north face, 1,200 ticks and 40 ticks of grace at [GUI scale 2](evidence/1.21.1/objective-2.png) and [GUI scale 3](evidence/1.21.1/objective-3.png). Both captures use a 1280 × 800 window. The disabled preview row is dimmer than the editable fields. Legacy layouts, missing-provider behavior and second-client restart checks remain outside this run.
