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
