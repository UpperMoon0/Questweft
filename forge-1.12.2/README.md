# Questweft for Forge 1.12.2

This experimental core port uses Forge 14.23.5.2864, FTB Quests 1202.9.0.15, FTBLib 5.4.7.2 and Item Filters 1.0.4.2. Install all four alongside Questweft on both sides. Team identity comes from FTBLib on this release.

## Author a stock objective

1. Place a chest and right-click it with the linker described below. For an existing chest, an operator can run `/questweft bind Alex 10 65 20` using the chest's coordinates in the command sender's dimension. The link belongs to Alex's FTB team. A team can link 256 targets. A second team cannot bind the same position.
2. In the FTB Quests editor, add **Item stock**. Set the filter to `minecraft:iron_ingot`, comparison to `MINIMUM`, threshold to `64` and duration to `200`.
3. Maintain at least 64 iron ingots for 200 consecutive server ticks while an eligible teammate is online. Removing one ingot resets the streak. Use `/questweft unbind Alex` to release the location.

## Inventory scopes

For **Item stock**, choose PLAYER for one qualifying online teammate or TEAM to combine readings. Only the main inventory and hotbar count. Spectators are excluded. PLAYER keeps the same qualifying member during a streak. A new qualifying member starts a new streak. These scopes need no linker. Use dimension 0 for the Overworld or leave it empty to include all dimensions.

## Links and scopes

Use `/questweft links` to inspect your team list and `/questweft links 2` to view the next page. The first position is primary. A plus sign means loaded, a question mark means missing or unloaded, and an exclamation mark flags a conflicting claim. An operator can clear a stale position with `/questweft release x y z` in the target dimension without loading the chunk.

Combine a compass, iron ingot and redstone in any crafting layout. Right-click a tile entity with the **Questweft Linker** in your main hand to add or remove your team's link. The placement event records the placing player's UUID on the tile. Outside claims, a member can link an unbound team placement. The original placer can move their unclaimed machine to a new team by using the linker again. Existing machines can instead be authorized by an operator. Use `/questweft bind Alex x y z` to replace the team's list, `/questweft add Alex x y z` to append or `/questweft unbind Alex` to clear it. Breaking or replacing a machine through normal Forge player events removes its link.

SINGLE and LINKED use the ordered team list. The first remaining link is primary. RADIUS, AREA and DIMENSION also include loaded team placements recorded by Questweft. This index is populated at placement and chunk load. Explicit links take priority over placement attribution. Optional FTB Utilities 5.4.1.131 (file 3157548) enables claim discovery. Current claim ownership overrides placement and links. A claim by another team prevents credit.

| Scope | Selection |
| --- | --- |
| SINGLE | Primary link |
| LINKED | All links |
| CLAIMED | Loaded tiles in current team claims, optional numeric dimension. Requires active FTB Utilities chunk claiming. |
| RADIUS | Within 0–256 blocks of the primary in its dimension, including the boundary |
| DIMENSION | Loaded targets in the specified numeric dimension, such as `-1` |
| AREA | Loaded targets in the specified dimension and inclusive box, such as `0 60 0 15 80 15` |

Use SUM, LOWEST or HIGHEST to combine selected readings. For SINGLE and LINKED every selected position must resolve to a loaded block of the bound type. Unsupported probes are skipped, and an empty set of valid readings is unavailable. Shared capability instances count once per task. Vanilla double chests expose only the linked half. For networks exposing distinct wrappers around the same inventory, link one endpoint to avoid duplicate totals.

## Task reference

| Native task | Quantity | Optional filter |
| --- | --- | --- |
| Item stock | Sum of stack sizes across exposed slots | Namespaced item ID, ignores metadata and NBT |
| Fluid stock | Sum of tank contents in mB | Forge fluid name such as `water` |
| Stored energy | FE | Leave blank |
| Loaded infrastructure | 1 for a matching loaded tile entity | Namespaced block ID |

Blank filters select all exposed resources. These readings describe stored quantities or presence. They cannot establish manufacturing, generation or consumption. Item, energy and fluid tasks use unsided Forge capabilities by default. Use a filter like `water@up` for a sided tank. An unavailable reading cannot satisfy even an exact zero target.

Choose `MINIMUM`, `MAXIMUM` or `EXACT`. Duration zero samples once per 20 world ticks during automatic submission. Positive durations sample on each eligible player tick, deduplicated per team task and server tick. Long streaks update the display every 20 ticks and immediately on start, reset and completion. A gap, replacement, new binding, restart or unloaded target breaks continuity. A replacement of the original block type at the linked location can start a new streak. Different block types require rebinding. FTB Quests persists and synchronizes progress. Bindings use schema 2 in overworld saved data and load the original single-link schema. Completed tasks stay complete until reset.

## Development

Use JDK 8 and run `./gradlew --max-workers=1 build` from this directory. This independent build uses Gradle 5.6.4, ForgeGradle 3.0.197 and MCP stable 39. The main jar under `build/libs` must pass reobfuscation before distribution. Do not use a sources jar at runtime.

The legacy implementation follows the task registry, `TaskData.submitTask`, `FTBQuestsEventHandler.onPlayerTick`, `ConfigGroup` and `ForgeTeamDeletedEvent` in the pinned legacy dependencies. Four separately packaged adapters register measurements using the legacy API. Both player inventory modes and the optional FTB Utilities claim scope are available. The legacy Processing and ResourceEvents APIs support committed operations. A Forge core plugin wraps vanilla smelting. Filter by input or output because the legacy furnace supplies no recipe ID. The [bakery trial](../docs/evidence/1.12.2/workshop/README.md) checks a cold furnace, ignition, real smelting, a lit restart and return to cold.

## Register a legacy measurement

Install the matching Questweft artifact on the development classpath with `implementation fg.deobf('dev.nstut.questweft:questweft-forge-1.12.2:0.0.1')`. Resolve FTBLib, Item Filters and FTB Quests separately, as in this build. The production jar is reobfuscated. Use a Forge event subscriber in your own mod on both physical sides.

```java
import com.feed_the_beast.ftbquests.quest.task.TaskType;
import dev.nstut.questweft.api.Metrics;
import net.minecraft.tileentity.TileEntityFurnace;
import net.minecraftforge.event.RegistryEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

@Mod.EventBusSubscriber(modid = "example")
public final class FurnaceTasks {
    @SubscribeEvent
    public static void register(RegistryEvent.Register<TaskType> event) {
        Metrics.register(event, "example:burning", "minecraft:items/coal", (tile, filter) -> {
            if (!(tile instanceof TileEntityFurnace) || !filter.isEmpty()) return -1;
            return ((TileEntityFurnace) tile).isBurning() ? 1 : 0;
        });
    }
}
```

Add `ftbquests.task.example.burning=Furnace burning` to your English language file. Fuel burn establishes activity only. Never infer recipe completion from this flag. A probe must run on the server without modifying game state, loading chunks or scanning the world. Return a nonnegative quantity or `-1` for unsupported readings. A fifth argument of type `Function<TileEntity, Object>` supplies a shared identity after a successful reading. Return the same live object for all endpoints of one network and a different object after invalidation. A null identity invalidates the aggregate. Without this argument, tile object identity is used.

## Development client

Run `./gradlew runClient` here with JDK 8. The pinned MergeTool includes a third Side enum value in the joined development jar, while the official Forge 2864 network registry initializes exactly CLIENT and SERVER. The launch tasks put the official 2864 Side class first and assemble metadata and classes in one temporary development folder. Neither development directory enters the distributable jar.

FTB Utilities 5.4.1.131 is a compile-only dependency. The adapter uses ClaimedChunks.isActive, getAllChunks and getChunkTeam from the [5.4.1 source](https://github.com/FTBTeam/FTB-Utilities/tree/1e1f208fd8cd7136a0e9005eaa77c806e84643d9). Each active claim selection indexes team claims once per server tick, reads only loaded chunks, and checks ownership again before credit.

In a ForgeGradle client or server launch the FTBLib access transformer is read from the pinned upstream artifact. This lets FTBLib parse formatted text in the development environment. Use the normal upstream mods on both sides of an installed pack.

## Operation counters

Processing providers register during the Forge task type registry event. They report committed machine events with the tile, operation token and available filters. Use the [contract guide](../docs/contracts.md) for batch and rolling settings, or combine milestones from other quests with the compound task. On this version use eight-digit hexadecimal task IDs.

See the [pack guide](../docs/pack-guide.md) for sided storage, grace periods and migration. See [contracts](../docs/contracts.md) for processing windows, repeatable orders and compound milestones.

See [resource contracts](../docs/resources.md) for furnace credit and provider-dependent tasks.

## Play the village bakery

For a new test pack copy [the example config](../tools/forge-1.12.2/workshop/core/config) into the server root while stopped. For an existing pack back up the save and configuration, check that IDs 00771000, 00771101–00771106 and 00771201–00771206 are unused, then copy only the chapter directory into `config/ftbquests/normal/chapters/` and append `"00771000"` to the existing index list. Keep the pack's existing file settings. The sibling extension folder contains fixture-only goals.

1. Place two separate chests, a furnace and a hopper. Link the chests first, then the furnace and hopper. Keep the chunks loaded. Check the team and positions with `/questweft links`.
2. Keep three bread in each chest. The combined stock goal samples every five ticks. Smelt an iron ore using one plank. Keep a teammate online for 100 consecutive ticks of fuel burn. Stock and smelting together unlock the compound milestone.
3. Feed four bread through the hopper into a chest. Gross throughput counts each accepted push, including repeated circulation. It provides no evidence of delivery or baking.
4. Hold bread in survival mode. Each player can pay three in total using `/questweft personal 00771204 1` followed by `/questweft personal 00771204 2`. Each earns seven XP once. The shared milestone shows the largest individual contribution. Use `/questweft status 00771204` for your receipt. Personal payments cannot repeat. Use a shared hand-in for a [repeatable team contract](../docs/evidence/1.12.2/traffic/repeat.md).

## Edits, recovery and extension points

* Snapshot `interval` accepts 1–20 server ticks and defaults to 20. A positive `duration` forces one sample per tick. `grace` counts tolerated misses. Interrupted observation or a changed source starts a fresh hold. Hover history retains six distinct successive readings and clears after two seconds without a reply, team changes or loss of a reading.
* In-place edits to measurement or ordinary processing terms discard incomplete work. A completed milestone stays complete at the new maximum without another payout. Renaming does not reset it. Live payment terms stay fixed while a team has progress. For offline changes to paid objectives, reconcile receipts before replacing the quest and use a fresh task ID. Never reuse an old payment ID for a new contract.
* During startup a background worker verifies receipts. Wait for the prepared-index line before accepting payments. Rejoin to retry automatic claims if you logged in during verification. If told to seek review, record the operation UUID and stop retrying. Operators can inspect 20 entries at a time with `/questweft receipts`, following the continuation command. Verify player, inventory, team, XP and provider state before [manual resolution](../docs/evidence/1.12.2/hand-ins.md). An [unreadable unguarded receipt](../docs/evidence/1.12.2/damage/README.md) blocks claims until restoration and restart.
* Register providers on both sides at the Forge task registry event. [HotOven](../tools/forge-1.12.2/workshop/HotOven.java) demonstrates a condition, named choices and translated progress. `Objective.choices` supplies stable keys and client search labels. `Objective.presentation` formats authorized readings. Existing probe and processing entry points remain. Update core before using the new integration binaries.
* Call `ResourceEvents.producedBatch` once on the server thread with the committed delta of each output slot. Reuse that operation object for processing callbacks in the same tick. Equal item IDs sum and a blank output counts all units. Reject simulations and later retries at the provider. For two linked stages, call `CommittedChain.begin` after stage one, pass that handle with the batch and call `finish` after the second commit in the same tick. The input, intermediate count, damage and NBT must reflect the actual transaction. The final tile determines scope. A changed source link, missing tile, different team, expired handle, mismatch or replay earns no chain credit.
* Use a registered Forge fluid name such as `water` in mB. Invalid fluid reports leave the operation available for correction. The [legacy KubeJS example](../tools/forge-1.12.2/workshop/bakery.js) checks integer units, recipe names and basis points. Install it under the server's `kubejs/` directory only with the pinned KubeJS build.
