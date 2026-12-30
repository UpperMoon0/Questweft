# Workshop · NeoForge 1.21.1

## Play the five core quests

Install NeoForge 21.1.240, FTB Library, Teams, Quests and Questweft 0.0.1 on both sides. See [exact inputs](results.txt). Use Java 21. Start a new world once and stop it. Back up the world and the server’s quest configuration together. Copy only [workshop.snbt](chapters/workshop.snbt) to `config/ftbquests/quests/chapters/` before restarting. Leave the optional chapter out unless the example mod is installed. This pack uses IDs in the 051AD, 051AE and 051AF ranges. Check for collisions in an existing book.

1. Place a barrel and an ordinary furnace. Have the operator run `/questweft bind Artisan X Y Z` on the barrel and `/questweft add Artisan X Y Z` on the furnace. Substitute the actual player name and coordinates in their dimension. The first command replaces the team’s current links. Inspect them first with `/questweft links`. A different team’s claim can prevent measurement.
2. Put four bread in the barrel for 40 consecutive ticks. Five misses are allowed by grace. The stock goal sums distinct linked views. A second face is not another stockpile.
3. Smelt one raw iron with coal. The second goal checks 40 lit ticks. Fuel can keep a furnace lit even when it stops processing. The third requires a committed iron ingot. Moving an ingot into the inventory cannot complete it.
4. Hold two bread in survival and run `/questweft deliver 2`. The barrel is the primary terminal. This takes the bread from your hand once. A competing eligible order can prevent the payment. Inspect pending receipts before retrying a failed payment.
5. The compound goal checks all four task IDs on other quests. Its progress reaches four when every task is complete. These examples have no automatic payouts.

Keep the exact task IDs when upgrading. To change terms deliberately, archive the old definitions, inspect unsettled orders and create a new task ID for a fresh contract. A changed output, scope or quota changes rolling history keys. Already completed FTB tasks retain their completion until reset. Restore both backups together to roll back. Do not copy data between the SNBT and JSON5 ports.

## Java and KubeJS extensions

[Workshop.java](provider/Workshop.java) is a separate, optional MIT mod. Compile it against the matching packaged core and dependencies. Package its class, [metadata](provider/neoforge.mods.toml) under META-INF and [translations](provider/en_us.json) under assets/weftworkshop/lang. Install on both sides before importing [the sixth quest](chapters/optional_workshop.snbt). A nonempty linked barrel completes it. The example excludes unresolved loot. The test-only Check class creates blocks in a disposable world and must stay out of a playable installation.

Register providers on both sides via common setup enqueueWork. A condition returns zero or one per canonical identity. Resolve a single stable live object per machine, structure or network and return null for inapplicable endpoints. Use Metrics.absent with a public reason for a missing structure or offline grid. Resolve without loading chunks. Read on the server thread without mutating the world. Binding and claim checks cover the selected endpoint. Integrations must independently authorize any private backing data. Replace the identity on a network split or rebuild. Instant checks support intervals of 1–20 ticks via Metrics.present. Timed goals still sample every tick. Four recent authorized readings can appear in a tooltip. Denial, editing and team changes clear the history.

Use EditorRules for a typed filter or a custom text field. Metrics.present formats client quantities using translation keys. Processing.registerOutput takes the type, icon, fluid flag and optional job flag. Call recordQuantity for accepted item units and recordFluid for mB, or exactly one per finished job in job mode. Use ResourceEvents.producedBatch for actual accepted primary and secondary outputs from one recipe. It totals matching units before any progress update. Reuse the same operation object for repeat callbacks in one server tick. Never reconstruct production from a stock increase. Preserve durable UUIDs separately for payments. Old Metrics.register and Processing.register signatures still work.

For KubeJS 2101.7.2-build.382 with Rhino 2101.2.7-build.81, put [workshop.js](workshop.js) in kubejs/server_scripts. The loaded event prints a unit check and credits nothing. The helper illustrates a trusted recipe callback with real output stacks. Script events must supply their own proof. No KubeJS or Rhino dependency is required by the chapter.

## Dedicated replay

Use an EULA-accepted installed server with the listed FTB jars. Run in this directory with an unused destination and absolute paths. The shell script creates a fresh world on loopback port 25743. It compiles the external provider against the unmodified core jar. Check uses reflection only to emulate operator links. The test uses two deterministic server-side player identities and submits the active player’s measurements explicitly. The furnace runs on normal server ticks.

~~~sh
bash run.sh /path/server /path/core.jar /path/new-run /path/kubejs.jar /path/rhino.jar
~~~

[Recorded results](results.txt) cover native chapter import, the physical ingot, the surrender API with a two-item test stack, the custom detector and restart. The first boot had neither script dependency. The same world then reopened with both. Owner progress was 40, 40, 1, 2, 4, 1 on both boots. The rival always had zero. The script’s conversion and token methods ran. That initial run omitted the recipe callback. The later recipe replay below covers it. The recorded core is 57b8dff plus the KubeEvents additions in this example commit. The empty test configuration lets FTB create its defaults. On 26.1.2 FTB logs missing data.json5 on first creation and writes version 13. Both chapters loaded on both boots.

## Optional transfer and script replay

[Candidate replay](transfer-results.txt) used core a951ea7 and the two scripts in this
directory. Import optional_transfer only for a pack with a trusted host for item transfers.
It targets eight bread moved at the primary barrel. The disposable driver populates a new
barrel west of the source after the six original tasks have survived a restart. It removes
two of the four loaves and verifies the two stacks before invoking the script. The
[test callback](test-transfer.js) deliberately reports that one transfer twice with
the same token. The owner advanced by two, the rival by zero. No manufacturing was claimed.

Keep test-transfer.js with the disposable driver. Its example.Check class belongs to
that driver. For a pack script, register the callback with the mod that owns the transfer
and pass only the actual accepted stack. Reuse the same operation token across sibling
reports for the current tick. If a Java integration receives a set of drops at once,
use Processing.recordBatch for a registered item quantity type. For two committed machines,
see the [chain contract](../../docs/evidence/1.21.1/review/).

## Optional adapter chapter

Copy the single file in [adapters](adapters/) to config/ftbquests/quests/chapters in a fresh instance with the corresponding adapters installed. Restart the server. The chapter uses fixed IDs, so avoid installing the individual fragments alongside it. Each quest groups the tasks from one integration example. Use that integration's examples and machine instructions to construct the line and link the endpoints.

To rebuild, run `python3 tools/workshop-1.21.1/import_adapters.py 1.21.1 /path/to/sibling/checkouts` and redirect stdout to the chapter. Run `bash tools/workshop-1.21.1/check_import.sh 1.21.1 BASE PACK NEW_DIRECTORY` with the matching NeoForge distribution and accepted EULA in BASE and a complete flat mods directory as PACK. The disposable server checks [task IDs, types and goals](../../docs/evidence/1.21.1/review/adapter-current.txt), saves and then compares the reopened results. [Input hashes](../../docs/evidence/1.21.1/review/adapter-current.sha256) identify this test. This validates import and persistence. Completing every machine objective is a separate gameplay check.


## Committed recipes and resources

The optional_processing chapter tracks six quantities. On a disposable server the [provider fixture](Check.java) commits one log to two stacks of two planks, replaces a water bucket with an empty bucket and consumes the delivered bread. It supplies a conversion of 100 FE into 80 useful FE as a test value. The [script](test-transfer.js) submits the same operation twice. The [replay](recipe-results.txt) requires exactly 4 planks, 1000 mB of water, 100 generated FE, 100 consumed FE, 8000 basis points and two delivered items. The other team must receive zero. This tests the callback contract. The FE numbers are fixture inputs and do not measure a generator.

In Rhino, build a JavaScript array of actual result stacks before calling workshopResults. On the 1.21.1 pin passing the raw Java array to the wrapper caused it to try to parse the array itself as a single stack. Keep the same token for every callback from one operation and never report simulated output. The replay runs without either script dependency first, then loads the scripts in the same world on the next boot.

## Provider compatibility

Keep an existing type ID, meaning, unit and identity stable across upgrades. Leave a deprecated registration readable when replacing it, introduce a distinct ID for incompatible terms and migrate explicitly with a backed-up world. Install matching core and providers on both sides. Keep provider classes isolated from optional mods until those mods are present. No API removal is planned by this change. To test an earlier consumer, set OLD_PROVIDER to an absolute path to a previous workshop jar containing example/Workshop.class before running the command above. Only the fixture driver recompiles.

Use Processing.recordRecipeBatch for one operation with several consumed stacks and accepted results. ResourceEvents.producedRecipeBatch instead sums units of accepted matching outputs. A matching input enables the batch once. Match by actual registry IDs and pass the same operation token to both calls. A recipe without an observable ID must leave that selector unavailable. Use EditorRules.textSyntax after registering a TEXT rule to validate complete nonempty values. Optionality still controls blank values. Keep validators independent of world state and expose errors as translation keys. For a catalog, register EditorRules.choices on the client with stable keys mapped to display components.

The instant check interval defaults to 0, which follows the provider's cadence. Pick 1–20 ticks to override it. Timed conditions always measure every tick. The editor rejects a nonzero override with a duration. Legacy data without sampling keeps its existing cadence. A matching reader uses negative durations on the wire only for instant checks with an explicit interval. Earlier readers clamp these to instant and cannot preserve this setting through an edit. Disk duration stays nonnegative. Changing the terms of an existing rolling goal isolates new events by task, filters and selection. Reset progress when replacing a goal or assign a new ID.

Register Metrics.externalTargets during common setup for shared physical target counts. Read the backing through ExternalStock during the server probe. A backing needs its own team authorization. The endpoint alone grants no access. MultiProbe returns -1 for inapplicable, -2 for duplicate and -3 for invalid aggregate. Never sum a partial scan after that last result. Do not cache authorization between players or ticks. Drop provider caches when a level unloads or a network changes, without loading absent chunks.

The [binary replay](binary-results.txt) reuses the untouched provider class from the a951ea7 workshop against the newer core. The class hash and each loaded jar hash identify the run. Both boots passed and the six scripted totals matched the recompiled run.

### Provider controls and link permissions

Build the workshop provider above and include its jar on both sides when running the author and observer workflow in [the client fixture](../editor-network-1.21.1/). Select Occupied barrel slot and a numbered slot from 1 through 27. A loaded barrel without an unresolved loot table qualifies when that slot contains an item. The catalog supplies translated choices and the syntax rule rejects blank or out-of-range slot numbers. The provider requests checks every ten ticks by default.

[Reader results and pack hashes](../../docs/evidence/1.21.1/review/provider-controls.txt) use the previously saved author chapter after restart. On the connected reader the fixture opens a separate draft using FTB config values, rejects blank, cancels back to ten ticks, then saves slot 27 with seven ticks and reads that serialized draft back. The draft stays on the client. Only the original chapter was synchronized from disk. The command check runs through the server dispatcher with player sources. A reader can list and highlight the second link but cannot release it. After operator release only the primary still highlights. This checks command results without evaluating particle appearance.
