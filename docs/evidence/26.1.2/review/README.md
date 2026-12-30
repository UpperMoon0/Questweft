# NeoForge 26.1.2 review checks

Run the module's build, then runGameTestServer with -Pacceptance. With the installed
adapter pack and software rendering, set QUESTWEFT_EDITOR_PACK=1 and QUESTWEFT_CAPTURE_EDITOR=1
and run the module's runClient with -PeditorTest. Use JDK 21 for 1.21.1 and JDK 25 for 26.1.2.

[Server checks](server.txt) include changes from 3cbfe00. An empty string, malformed ID,
missing registry entry and minecraft:empty all precede 500 mB of water with the same
operation object. The canonical duplicate is ignored. Final credit is 500 mB. Simultaneous
delivery and job reports satisfy two already open goals. The dependent job waits for a second operation.

[Editor checks](editor.txt) include the blank chapter interaction plus direct FTB draft
checks for both payment types. Blank, air, malformed, shorthand and missing payment IDs
are rejected. The item selection overrides typed air and saves minecraft:bread. The compound
selector rejects blank and repeated members, discards a cancelled change and saves two members.
These are isolated client checks. They do not establish network propagation of these particular edits.

## Two linked machines and mixed output batches

[Build and runtime checks](chain.txt) use the same profiles above. The public API
matches the CommittedChain convention on Forge 1.12.2. The trusted caller must
carry the handle with the exact batch. Example inside a server callback after the
first commit, followed by the actual second commit in the same tick:

```java
var chain = CommittedChain.begin(firstMachine, operation, rawInput, intermediate);
// The caller transfers and consumes the whole intermediate before reporting the final result.
if (chain != null && secondCommitted) chain.finish(secondMachine, consumed, finalOutput);
```

Use questweft:chain_production with the first input and final output filters.
Bind both machines explicitly to one team and include the final machine in scope.
The handle is single-use and expires next tick. Do not persist it, infer provenance
from equal stacks, or combine unrelated operations. The GameTest supplies controlled
callbacks on a real furnace and hopper. Two ingots in the intermediate gave 18
nuggets once. A partial intermediate, self, unlinked destination, generic Processing.record
and replay were rejected. This does not trace arbitrary automation across ticks.

For a registered item quantity metric call Processing.recordBatch(source, type,
operation, stacks) once with all accepted drops. The test adds 2 and 4 bread with
coal and an empty slot twice under one token. Only 6 matching units are added to
the previous 90. The fluid and job controls remain unchanged.

The client selector uses synced recipe names and retains the manual ID field.
The editor test injects one label at the title screen and checks cancel and save.
NeoForge 26.1.2.76 RecipesReceivedEvent.getRecipeMap supplies only requested types.
OnDatapackSyncEvent.sendRecipes requests smelting, blasting and smoking. Other types
need an upstream sync request or the typed ID. See the matching NeoForge source jar,
net/neoforged/neoforge/client/event/RecipesReceivedEvent.java and event/OnDatapackSyncEvent.java.

## Link location and component matching

Use `/questweft links`, then `/questweft highlight 1` for the first entry, or substitute
another index. The server sends particles to the requesting player only, for an authorized
loaded link in the same dimension less than 30 blocks away. The GameTest checks selection,
foreign team, invalid index and distance. Rendering the particles needs a visual check.

An unsided item metric can call EditorRules.itemComponents after registering its item rule.
The bare item passes registry and applicability checks before the provider validates the
complete text. StackFilter.parse uses the built-in registry and vanilla component parser.
It limits input to 512 characters and 16 opening delimiters and caches at most 128 results.
A bare item matches all its stacks. A specified component must match exactly. Additional
unmentioned components are permitted. A test with bread and minecraft:custom_data={tier:3}
rejects missing data, tier 4 and an unknown component. It accepts a bare bread filter.

## Connected recipe selection

The [network fixture](../../../../tools/packet-load-26.1.2/) can also verify the
client catalog. Use the [RS inputs](sync-pack.sha256), prepare the profile and
set `JAVA_TOOL_OPTIONS=-Dquestweft.checkRecipes=true` for the Python launch.
The [connected client](recipes.txt) received 1,952 entries and selected
minecraft:iron_ingot_from_smelting_raw_iron through a new task's FTB enum.
The local draft retained that recipe on save. This test does not send the draft
to the server. The separate author and observer profile tests server persistence.
The same session passed all six [traffic and ownership checks](connected.txt).
[Packet counts](packets.csv) cover the steady windows after login and recipe sync.

## First progress and typed reports

[GameTest results](first-progress.txt) cover completed, one_started and all_started
prerequisites. One token covers both delivery and completion. A first increment
of 200 out of 500 unlocked both started modes. A sibling job advanced, while
the newly eligible job waited for a second token. A generic Processing.record
call with the original token could neither contribute to the quantity and job
metrics nor prevent the subsequent typed callback.

Use Processing.registerWithoutRecipe when the caller knows input and output but
cannot identify a recipe. Use registerOutput and recordQuantity or recordFluid for
quantities. Jobs use amount 1. Built-in production and transfer require ResourceEvents.
For a MultiProbe, readUnique receives one shared set for a sum, and separate sets per
view for extrema. Return -2 for an entirely duplicate view and -1 if unable to measure.
Disk IDs must be stable even when two blocks contain copies of a storage device.

### Migration

Back up the chapter before upgrading. Item and fluid output-only tasks discard
old recipe and input IDs from the earlier editor on load and network read. This
can make a formerly impossible objective earn progress. Select a narrower supported
output filter or disable the objective before upgrading if the old ingredient or
recipe restriction matters. A recipe-less operation keeps its input. SPS and
chemical tasks drop unsupported recipe IDs and retain input only when their provider
declares an observed item input. Existing counts and output filters are retained.
A plain storage job completion cannot prove the manufacturing recipe.

## Editor checks after the review

[Connected run](editor-sync.txt) and [menu capture](menu.png) record an author and a separate reader after restart. Reproduce using tools/editor-network-1.21.1 or tools/client-26.1.2 for the matching port. The hashes at the top are the connected adapter pack. The separate title-screen migration checks used the newer registration builds in the import manifest. On 26.1.2 the title screen cannot construct FTB FluidStack before binding world components, so its fluid case checks stored terms only.

The [follow-up reader](fluid-reader.txt) checked completed_fluid_job in a connected world. It verified cancellation and saving water in an unsent draft with no input or recipe controls. The four author-created objectives were reread from the earlier saved chapter.

## Third review

[Runtime and editor excerpts](round3.txt) come from the matching module's `-Pacceptance runGameTestServer` and the `-PeditorTest runClient` development runs. The latter used a separate profile with the pinned adapter pack. The title-screen test uses FTB editable values. It checks instant sampling preview, rejection of a sparse timed goal and cancellation. The server test serializes the seven-tick override, reads a following packet marker, reloads a legacy task and verifies every-tick sampling for durations. A custom TEXT condition accepts ore@1 and rejects ore@2 after importing the filter. Only stock filters parse a block face.

The saw fixture provides two inputs and multiple actual outputs. It checks a secondary matching input and secondary result, one-operation versus unit credit, a rejected all-empty report followed by a corrected report using the same token, an output edit, a progress reset and a fluid-only side. The dedicated script and earlier provider binary evidence live with the matching workshop.

Two proxy endpoints read the same authorized hopper twice each. The test checks stock 32, rival zero, denial outside an authorized read, invalidation of a partial total and a resolver returning its own authorized canonical identity. A missing adapter preserves the shared external-target definition. The probe checks the identity, authority and loaded status of the backing before reading it. Recursive scans, unverified network interfaces and paired chests are rejected. A reported total below the measured mounted contribution is rejected. A provider must independently rule out stale high totals because the core cannot infer how much of the aggregate was stored internally.

The scoped API adds methods to existing classes. Existing scalar event calls retain their signatures. Keep one token per committed operation. For an operation with only a fluid input or only a fluid output, send an empty item list on that side. A filtered item objective cannot match an absent side. A pure fluid operation can use the scalar operation callback with empty stacks. Actual fluid quantities use the dedicated fluid API. See the matching workshop README for sampling, script compatibility and configuration guidance.

### Effective filters and conversions

The final section of [round3.txt](round3.txt) records the module build, dedicated GameTests and software-rendered native config tests separately. The preview uses unsaved values, including a rolling 1,200-tick window and 6,000-tick duration displayed as 60 and 300 seconds. The fixture checks that an unknown input blocks saving until corrected. Item and fluid IDs must be canonical, registered and nonempty when specified. A populated picker takes precedence over typed text. Optional blank filters still match any resource. The preview also formats mB as buckets, FE as kFE and efficiency basis points as percentages. Only time conversion was asserted in the rolling preview test.

## Rechecking the NeoForge 26.1.2 audit

These runs span several snapshots. Use each run's recorded pack or source hashes when comparing results. The latest module build did not rerun every historical scenario.

| Issue | Evidence and boundary |
| --- | --- |
| #2 | [Team changes](../../../../tools/transitions-26.1.2/results.txt) include transfer of ownership, a new party ID, offline membership and separate personal balances. [Repeatable claims](../../../../tools/repeat-26.1.2/results.txt) and [interrupted provider payments](../../../../tools/provider-recovery-26.1.2/) cover different failure points. A complete cold restore cannot reconstruct transactions after the backup. |
| #3 | [Two-machine chain](chain.txt) and [batch, reset and cadence checks](round3.txt) use committed operations. A script or Java integration remains responsible for observing a real commit before reporting its quantities. |
| #4 | [Original synchronized objectives](editor-sync.txt) use saved server chapters. [Reader controls](provider-controls.txt) add a detached draft and a server command check. Programmatic config checks do not establish that every field is reachable by mouse. |
| #5 | [Workshop](../../../../tools/workshop-26.1.2/) covers custom configuration, binary compatibility and optional Rhino handoff. Earlier consumer binaries are separate from current integration packs. |
| #6 | [Installed profiles](../installed/) include server switching, upgrade and host recovery. The host test injects a previously guarded pending receipt into a stopped copy. The provider payment test exits during the live callback. |
| #7 | [Active orders](../../../../tools/profile-26.1.2/) include encoded packets with timed checks enabled and disabled. The synthetic workload and the live client runs are different tests. |
| #8 | [Chapter contents](adapter-current.txt) and [pack hashes](adapter-current.sha256) establish persistence across two starts. The checked goals are import assertions, with actual machine operation covered separately by adapter fixtures. |

The [second packaged run](adapter-recheck.sha256) used Core 3c6627f. Both the first load and the cold restart produced the same [task IDs, types and thresholds](adapter-current.txt) as the previous pack. The comparison covers the full recorded output of ImportCheck, including its final task count.
