# Integration development

See [ResourceEvents](resources.md) for quantity events, deduplication and filtering.

For NeoForge 1.21.1 use JDK 21 and run `./gradlew :neoforge-1.21.1:build`. The four integrations resolve `dev.nstut.questweft:questweft-neoforge-1.21.1:0.0.1` from `https://nstut.cloud/maven`. Replace the loader and Minecraft suffix for each target. An unpublished candidate requires explicit staging. A normal consumer has no sibling core source requirement.

For the release check, keep all five checkouts as siblings. From their parent directory run `python3 Questweft/tools/verify-consumers.py /absolute/path/to/new-stage`. Use a fresh directory for each candidate. Keep the five release core JARs and their digests together. For an individual downstream rerun against that stage, append `-PquestweftMaven=file:///absolute/path/to/new-stage -Pcore_version=0.0.1`. ForgeGradle remaps the runtime binary for development. Install the original reobfuscated JAR in a normal Forge pack.

Use Python 3.11 or newer with `javap` from JDK 25 on PATH. Set `JAVA_HOME_8`, `JAVA_HOME_17`, `JAVA_HOME_21` and `JAVA_HOME_25` for the wrappers and ensure Gradle can discover JDKs 8 and 17 as compile toolchains. Use `--existing-core` when the five release builds already produced their binary JARs and `generatePomFileForModPublication` outputs. The verifier stages those exact files, records current checkout revisions and binary hashes, checks both classpaths and inspects all 22 runtime JARs. With `--existing-core`, checkout revisions identify the verification workspace only. Keep the original build receipt for binary provenance. The verifier never uploads files. Run `python3 Questweft/tools/check-chapters.py` separately for structural checks.

For a candidate with its own Maven coordinate, pass the exact version, using `-Pcore_version=0.0.1-candidate.<full-Core-SHA>` with the complete 40-character Core commit ID. Its repository directory, POM version and filenames must agree. This changes the Core dependency only. The loader still expects mod version 0.0.1. Use a clean checkout and a fresh stage for each candidate.

Register the following in common setup using `event.enqueueWork`. Use a unique namespace and supply the translation key `ftbquests.task.example.lit` and corresponding field labels.

```java
Metrics.register("example:lit", "minecraft:block/furnace_front", (target, filter) -> {
    var state = target.getBlockState();
    if (!filter.isEmpty() || !state.hasProperty(BlockStateProperties.LIT)) return -1;
    return state.getValue(BlockStateProperties.LIT) ? 1 : 0;
});
```

Import Metrics and Processing from `dev.nstut.questweft.api`. Read a server snapshot without side effects, loading chunks or retaining the target. Use -1 for unavailable information. An observed zero is meaningful.

Use `Processing.register("example:pressed", "minecraft:item/iron_ingot")` for an operation counter. After the server commits a recipe, call `Processing.record(machine, "example:pressed", operation, recipeId, input, output)`. Send one event per completed operation and use the same operation object if several callbacks report that operation in the same tick. Use empty stacks for ambiguous inputs or outputs. The editor accepts optional exact recipe, input and output IDs and a count. Cross-tick retries require deduplication in the producer. Keep simulations, partial operations and transfers out of this API.

This preview API may change before release. Test both a dedicated server and a client with your integration, then test the core without it.

## Typed quantities on Forge 1.20.1

Use `Processing.registerUnits(id, icon)` for items and `Processing.registerFluid(id, icon)` for mB. Keep separate IDs for operations, production and transport. Report only completed changes with `Processing.recordUnits(source, id, token, recipe, input, output)` or `Processing.recordFluid(source, id, token, recipe, fluidId, millibuckets)`. The output stack count supplies the item amount. See the [bakery and provider checks](evidence/1.20.1/examples/README.md).

For a completed fluid order with a recipe filter, use `Processing.registerFluidJobs(id, icon)` and pass exactly 1 to the six-argument `recordFluid` call after the final delivery. For example, two returns of 400 and 600 mB for one order earn one job. Partial returns earn none.

## Conditions and secondary products on Forge 1.20.1 and NeoForge

On 1.20.1, 1.21.1 and 26.1.2 use `Metrics.registerCondition(id, icon, identity, detector, filterRule)` during common setup. Return the same live identity for shared endpoints and null for unsupported blocks. A false detector returns a measured zero. Register `Metrics.present(id, new Metrics.Presentation(5, n -> Component.translatable("example.running", n)))` once after registration and ship the translation. Snapshot intervals accept 1–20 ticks. Positive duration still samples every tick.

The built-in `questweft:furnace_lit` example accepts furnace block entities with the lit property. Leave the filter empty. Link two furnaces, use SUM and minimum two, then keep both burning. Fuel can burn while output is blocked. Require a production task if the output matters.

For several real results from one operation call `ResourceEvents.producedBatch(source, token, recipe, input, accepted)` once with a list of committed stacks. Repeated item IDs add together. An unfiltered goal sees the total. Skip failed rolls and never submit the same operation separately per slot.

## Output-only providers on Forge 1.20.1 and NeoForge 1.21.1 and 26.1.2

Register a distinct ID in common setup for each kind of evidence. For example, `Processing.registerOutput("example:water_jobs", "minecraft:item/water_bucket", true, true)` uses a fluid output filter and counts jobs. Call `Processing.recordFluid(machine, "example:water_jobs", token, "minecraft:water", 1L)` once when a root order finishes. A 4,000 mB delivery completes one job. A separate volume objective registered with the last flag set to false takes the actual committed mB.

For items, set the first flag to false and use `Processing.recordQuantity(machine, id, token, resultStack, amount)`. The stack identifies the item. The amount supplies the count. Job amounts must be one, quantity amounts must be positive and the resource must exist. Leave recipe and input blank. Output-only registration supplies an editor and counting API. A provider must still send the server callback. Check its own evidence before using a task in a pack.

On NeoForge 1.21.1 use `Processing.registerChemical(id, icon, options)` for native chemical quantities in mB. Supply a map of chemical IDs to display components through the options supplier. Pass a fourth argument of `true` to enable a consumed item filter. Keep chemical IDs separate from fluid registry IDs.

## Operations and shared storage on NeoForge

On 1.21.1 and 26.1.2 use `Processing.registerWithoutRecipe(id, icon)` for a committed item operation whose recipe ID cannot be observed. The task can filter on input and output. Do not invent a recipe ID.

When linked endpoints expose overlapping storage, implement `Metrics.MultiProbe.readUnique(target, filter, seen)`. For each measured backing store add a stable equality key to the supplied set. Sum only newly added stores. Return -2 for a duplicate view and -1 for unknown data. A measured empty store contributes zero. For example, if two endpoints both expose the same disk, its capacity contributes once.

## Optional component filters on NeoForge

On 1.21.1 and 26.1.2 providers can opt into `StackFilter.parse(filter)`. Reject a null result. Call `matches(stack)` on a valid filter to compare the item and only the specified component assignments or removals. Plain IDs match any components. The parser accepts up to 512 characters and 16 opening delimiters with built-in registries. Core stock tasks still compare registry IDs.

## Linked production on NeoForge

On 1.21.1 and 26.1.2 call `CommittedChain.begin(first, token, input, produced)` after the first machine commits. Stop if it returns null. Carry that handle with the actual batch. After the second machine consumes the entire batch and commits its output, call `handle.finish(second, consumed, output)` on the server thread in the same tick. Never pair unrelated inventory observations. An attempted finish spends the handle even on a mismatch. A true result means the evidence passed validation. The quest must still be eligible at the second machine.

## Acceptance fixtures

Use separate runs for each fixture. The test source sets are excluded from normal mod JARs.

* `./gradlew -Pacceptance :neoforge-1.21.1:runGameTestServer` creates a barrel, assigns an FTB team, checks item filtering and rejects a competing team. The fixture removes the stock and verifies that the objective reacts.
* Add `-PpackDirectory=/absolute/path` to the server command for a coexistence check. Supply the four built integration JARs, their target mods and required runtime libraries in a clean directory. The run already includes the core, FTB dependencies and Architectury. It checks task registration and construction for each integration.
* `./gradlew -PeditorTest :neoforge-1.21.1:runClient` opens a transient task in FTB's native editor after the title screen appears. Check the resource filter, threshold, comparison, duration and title. Use a normal game to check saving and multiplayer synchronization.

## Shared storage and networks

Use the four-argument overload `Metrics.register(id, icon, probe, identity)` for a network-wide reading. The final argument maps an endpoint to the canonical live grid, frequency or multiblock object. Return null if disconnected. Reference identity is compared across successful readings in the same selection. Local metrics use the three-argument overload. Re-evaluate topology on every lookup. Never return a freshly allocated wrapper or a display name. See [scope semantics](scopes.md).

## Legacy processing providers

On Forge 1.12.2 register with `Processing.register(event, id, icon)` from the Forge task type registry event. Report a real server-side completion with `Processing.record(tile, id, token, recipe, input, output)`. Pass a unique token per operation. Reuse the same token for duplicate notifications within a server tick. Every version counts operations, so stack sizes never multiply credit. See the [contract guide](contracts.md) for the supported filters, rate units and reset behavior.

## Regression checks

Use the version's development toolchain and its own project directory. Keep test profiles separate from publication. Run a normal build after a fixture run.

* Run `tools/factory-load.sh` from the repository root with a JDK on PATH. The script checks that all five ports have the same window algorithm. It exercises 10,000 simulated machines across 100 team counters for 3,600 ticks on a 64 MiB heap. The oracle independently sums a circular array at checkpoints, then checks every team after an idle period. Timings include the event generator and oracle writes. This does not simulate Minecraft chunk traversal, packet broadcasts or a whole server.
* On Forge 1.20.1 and NeoForge 1.21.1 run the acceptance server twice in the same build directory. The processing fixture writes a team snapshot beside the GameTest world. The next launch must print `Questweft cross-process team snapshot restored`. NeoForge 26.1.2 uses JSON5 and a barrel objective. Its second launch prints `Questweft cross-process JSON5 team snapshot restored`. These files contain synthetic test data. To start from scratch remove only the generated `questweft-team-fixture-v1.*` files in the test directory.
* Use `-PeditorTest runClient` in a separate test environment. The Forge 1.16.5 fixture additionally requires the mapped AE2 and Refined Storage adapters and dependencies in the test client's mods directory. On a first launch dismiss the vanilla accessibility prompt. Modern fixtures call the actual FTB configuration callbacks to exercise Cancel and Save, serialize the edited task to a temporary file, load a fresh task and display it. The offline 26.1.2 fixture omits the title setter because FTB sends a server packet even for an unchanged title. The 1.12.2 and 1.16.5 fixtures use the legacy editor API and also round-trip task packets. Close the screen without sending it to a game server.

## Contract and inventory regressions

- The second Forge 1.20.1 or NeoForge 1.21.1 server run checks both FTB progress and the world data. The first run leaves a marker in the test world. A repeat within 72,000 game ticks must print `Questweft cross-process rolling history restored`. A missing bucket within this period fails the fixture. A later run must show no stale credit. Reproduce with the same profile and world. The rolling test uses a fixed diagnostic order alongside the independent team snapshot.
- The persistence load test in `tools/factory-load.sh` simulates 100 teams with a reference ring, checks every tick and reloads serialized orders every 300 ticks. The timed segment includes the reference counters, periodic eviction and generated events with precomputed keys. It excludes persistence time, world traversal and network traffic.
- Run `python3 tools/catalog.py` with all five independent repositories checked out as siblings to generate the pack task index. This optional documentation check rejects duplicate task IDs across modules and missing expected targets. The build does not need other source checkouts.
- Run `tools/replay-jar.sh path/to/core.jar` with the matching JDK on PATH to check the packaged counter. The proposed central Jenkins runner archives a digest and replay evidence for each core binary. Each downstream integration still consumes a pinned binary.
- Give a test team a barrel and use the item filter `minecraft:bread@north`. Confirm an invalid face such as `@inside` never passes even at an exact zero threshold. Repeat with a machine exposing only one side. An explicit face chooses one handler. A stale face must never fall back to another side or to a sum of all handlers.

NeoForge 1.21.1 GameTestServer constructs fresh PrimaryLevelData for an existing directory. The acceptance-only WorldClockFixture reads the previous level.dat Time before the server loads the world. It never reads or writes order buckets. The second run must log both the restored clock and restored rolling history. Production uses the normal Minecraft world clock. Rolling history is discarded if the clock moves backwards.

## Resource regression checks

Run `python3 tools/check-resources.py` and `node tools/check-kubejs.cjs` from the repository root. The first checks that task registration, translation keys, method names and documentation cover all five versions. The second checks the optional script against both loader shapes. Neither requires KubeJS to build the mod.

Run the game server with `-Pacceptance` on 1.20.1, 1.21.1 and 26.1.2. A real furnace consumes one raw iron. The fixture checks the resulting inventory and a separate team production counter. A manually populated output slot, duplicate energy event, mismatched fluid ID and second lower conversion efficiency have their own assertions. Legacy Forge 1.12.2 uses a client fixture to exercise the transformed method on a detached furnace.

## Reporting several events from a single operation

Create one token per committed operation. Pass that same object to each processing and resource event for the operation during the server tick. Keep different operations distinct even if they produce the same result. The core rejects duplicate kinds from one token and remembers which processing tasks were locked immediately before completion. This prevents a later event kind from the same operation advancing a newly unlocked task. Progress and eligibility checks still run on each submission. The first attributable report reserves the token for that team. Payments reserve the entire token across all event types. Tokens have no cross-tick identity. See [duplicate notifications and recovery](orders.md#duplicate-notifications-and-recovery).

## Two-client synchronization test

Use JDK 21, Python 3 and a graphical display on a disposable development machine. Run from the repository root. The Gradle profile exports the launch arguments for both processes under the ignored build directory. It disables packaging. Never redistribute the exported commands. They include local paths and launch settings.

```sh
./gradlew -PmultiplayerTest :neoforge-1.21.1:runClient :neoforge-1.21.1:runGameTestServer
python3 tools/loopback.py
```

For software rendering on Linux, run the second command under Xvfb with `LIBGL_ALWAYS_SOFTWARE=1`. Reserve local port 25674. Only the test process listens on 127.0.0.1. It uses two Minecraft development profiles and separate client directories. A test-only mixin increases the GameTest player limit. The disposable server grants the first test profile operator level two for a single editor change. The second client must see the new target of 96 before the server revokes permission. The first player disconnects after both clients observe their own progress. Reconnecting must restore the same team, preserve production and deliver the new stock values to both clients. The returning client must also see the edited threshold. The server checks the live and best quantities, rejects excess payment and requires two survival hand-ins and two FTB XP payouts. The players then join one FTB party and explicitly bind a hopper to the party. Three loaves must move to the barrel, both clients must observe three transfers and neither former team can receive credit. Each client sends two competing payments for one order and two reward claims. Confirm exactly one debit, one XP payout and one reset. The second player then leaves. A command against the previous terminal must fail, followed by separate payments of two and one on the new teams. Only the remaining party may receive two further transfers. The departing player must see the newly bound stock on their personal team. Check the printed run directory for individual logs. Remove disposable worlds when done. Run a normal build without the profile to restore standard outputs.

## Verify preview bundles

Keep the five repositories as sibling checkouts. After building the target jars, run `python3 tools/catalog.py > docs/task-index.md` in the core checkout to regenerate the task table. Run `python3 tools/check-preview.py /path/to/bundles` to check the ZIP manifests, matching local and bundled Maven binaries, task translations, mod metadata and fixture exclusions. This checks packaging integrity. Use the game fixtures separately to validate behavior.

## Consuming an order

Use `Processing.registerSurrender("example:order", "minecraft:item/bread")` when one physical delivery must pay exactly one order. On Forge 1.12.2 pass the registry event as the first argument to registerSurrender. Configure an exact item ID and a primary or linked source. The item match checks the registry ID. Validate components or NBT separately in your provider. Rolling windows, recipe and input filters are unsupported for these orders.

```java
boolean paid = Processing.surrender(source, "example:order", transaction, offer,
        () -> terminal.removeExactlyIfUnchanged(offer));
```

Here the terminal method belongs to your mod. It must check and remove the entire offer synchronously on the server thread, or leave it intact and return false. Never submit another event, edit quest state or change bindings during the callback. The API refuses an ambiguous order, an excess offer, a duplicate operation and an ineligible source. Do not also report the same payment through a second hook. This API does not provide crash-atomic storage across mods.

## Shared stock endpoints

Register an exact block entity class once during common setup. Use the live object that owns the measured slots, tanks or energy reserve. The callback receives the endpoint and the exposed capability, or the chest itself for a vanilla chest half.

```java
import dev.nstut.questweft.api.StockIdentity;

// ExampleRelay is a block entity in the integrating mod.
StockIdentity.register(ExampleRelay.class, (relay, view) -> {
    if (!relay.forwards(view)) return view;
    return relay.loadedBacking(view);
});
```

Here `forwards` and `loadedBacking` belong to the integrating mod. The latter must never load a chunk. Return null to reject an ambiguous view. Return the same object reference for equivalent views. Keep distinct partitions separate. The registration applies to all three stock metrics, so pass unrelated capabilities through unchanged.

For a remote block entity the sampler requires a loaded instance attributed to the same team. On 1.12.2 explicitly link or claim the backing block. A plain handler identity can deduplicate readings but cannot prove ownership. When storage is shared across teams without an authoritative owner, return null or use a dedicated provider. A resolver must be read-only and must never construct a replacement identity on each call.

The sample uses a single capability lookup for authorization and quantity. The first successful reading of an identity contributes to the aggregate. Inconsistent amounts for the same backing invalidate that aggregate. Goal filters are evaluated independently. Avoid relying on equal contents to identify shared inventories.

### Account-free multiplayer checks

Run the short check against a normal core JAR with the JDK listed in the [version table](compatibility.md).

```sh
sh tools/replay-jar.sh path/to/questweft.jar --uuid-only
```

This exercises the JAR's operation ledger and personal payment rules with deterministic offline UUIDs. It submits the same operation under a rival owner, a party and a recreated UUID. It also checks exclusive payment replay, insufficient stock, overpayment and completed receipts. The two paid totals are inputs to the payment rules. The check does not start a server or serialize Minecraft player data. Omit the flag to include the longer rolling-window replay.

Use the 1.21.1 loopback profile above for actual player saves, client packets and FTB Teams. Its local development clients use the offline UUIDs derived from `OfflinePlayer:WeftA` and `OfflinePlayer:WeftB`. It verifies both UUIDs on the server, including after WeftA reconnects. No external login is required. Keep the test server isolated on loopback.
