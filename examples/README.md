# Questweft workshop

Use a disposable world with the [matching dependencies](../README.md). These chapters are preview fixtures awaiting in-game import checks. The loose SNBT files beside this guide are task fragments for manual editing.

## Install one chapter

Start once to create the quest book, stop the server and back up the world and configuration. Copy only the entry for your version into the server instance. In single-player use the instance's config folder. Check the existing book for IDs starting with `6110` before copying. Never overwrite quests or reuse IDs already assigned to other tasks.

| Target | Copy | Destination |
|---|---|---|
| Forge 1.12.2 | [Entire 61100000 folder](legacy/61100000) | `config/ftbquests/normal/chapters/` |
| Forge 1.16.5, 1.20.1 and NeoForge 1.21.1 | [6110000000000000.snbt](snbt/6110000000000000.snbt) | `config/ftbquests/quests/chapters/` |
| NeoForge 26.1.2 | [6110000000000000.json5](json5/6110000000000000.json5) | `config/ftbquests/quests/chapters/` |

On Forge 1.12.2 also add `"61100000"` exactly once to the `index` list in `config/ftbquests/normal/chapters/index.snbt`. Preserve the other chapter IDs. If your pack uses another quest mode, replace `normal` with its active folder in both paths. In a fresh instance with no existing chapters, copy the [sample index](legacy/index.snbt) alongside the chapter folder or create it with `{ index: ["61100000"] }`. The chapter folder itself contains `chapter.snbt` and one file per quest. Individual quests need no separate index.

Restart and open the chapter in edit mode. Check the task type `questweft:items`, scope `LINKED`, aggregation `SUM`, minimum 64, duration 100 and zero grace. Give the chapter a display title in the editor if your version uses separate localization. Stop if a task is missing or the server logs a load error. Check dependencies and restore the backup before retrying.

## Play through

Use the Quest Linker on both team placements. Confirm both appear in `/questweft links`. Keep one member online. At 20 TPS, 100 ticks take five seconds.

Place two separate chests. Split 64 bread evenly and keep both linked chests loaded for 100 ticks. Take a loaf out before completion and watch the timer reset.

Smelt four iron ingots across two linked vanilla furnaces inside 1,200 ticks. Two batches of two share the same rolling window. Moving ingots into a chest gives no production credit. After both the pantry and furnace tasks complete, the compound quest should complete on its next poll.

Before completion, unload one linked chunk and check that the timed streak breaks. A rival team without links should get no credit. Repeat with a fresh team after a restart to check that the definitions persisted. Record the build hashes, upstream versions, logs and actual results before adopting the chapter.

## Move between versions

The first task uses legacy `uid` **61100011** and modern `id` **6110000000000011**. Recreate the objective in the destination editor and map references to the saved task IDs. See [fields and migration](../docs/migration.md) for conversion examples and [ownership](../docs/scopes.md) for link failures.

## More on Forge 1.20.1

The [village bakery](../docs/evidence/1.20.1/examples/README.md) is a separate import tested with the FTB disk loader. It combines two linked barrels, a compound milestone and a four-apple hand-in. The server trial used the surrender API for payment.
