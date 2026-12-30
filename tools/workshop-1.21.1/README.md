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

[Recorded results](results.txt) cover native chapter import, the physical ingot, the surrender API with a two-item test stack, the custom detector and restart. The first boot had neither script dependency. The same world then reopened with both. Owner progress was 40, 40, 1, 2, 4, 1 on both boots. The rival always had zero. The script’s conversion and token methods ran. The post-commit JavaScript helper was not invoked. The recorded core is 57b8dff plus the KubeEvents additions in this example commit. The empty test configuration lets FTB create its defaults. On 26.1.2 FTB logs missing data.json5 on first creation and writes version 13. Both chapters loaded on both boots.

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

To rebuild, run `python3 tools/workshop-1.21.1/import_adapters.py 1.21.1 /path/to/sibling/checkouts` and redirect stdout to the chapter. Run `bash tools/workshop-1.21.1/check_import.sh 1.21.1 BASE PACK NEW_DIRECTORY` with the matching NeoForge distribution and accepted EULA in BASE and a complete flat mods directory as PACK. The disposable server checks [task IDs, types and goals](../../docs/evidence/1.21.1/review/import.txt), saves and then compares the reopened results. [Input hashes](../../docs/evidence/1.21.1/review/import.sha256) identify this test. This validates import and persistence. Completing every machine objective is a separate gameplay check.
