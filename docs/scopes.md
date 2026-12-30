# Choose what a task watches

The instructions below use NeoForge 1.21.1. On Forge 1.12.2 use the [legacy guide](../forge-1.12.2/README.md) for numeric dimension IDs, legacy commands and placement attribution. On Forge 1.16.5 use iron in the linker recipe. Inventory scopes apply only to **Item stock**.

## Players

Craft a **Quest Linker** with a compass, copper ingot and redstone dust in any arrangement. Hold it in your main hand and use it on a machine or container. The action bar confirms the change. Use it again to remove the link. Run `/questweft links` to see your team's ordered list. A check mark means a matching block is loaded there. The first link is primary. Removing the first promotes the next one.

You can link blocks placed by your team since Questweft was installed, or blocks inside your team's FTB Chunks claim. A different team's claim prevents credit. For an older build outside claims, ask an operator to use `/questweft add Alex 120 64 -40` in its dimension. Replace Alex with an online member. Teams can hold 256 links. One link can serve multiple quests.

## Pack authors

Open the task editor and choose **Detection scope**. Existing quests default to the first link. Add a quest description telling players which devices to link, where to build and how long to keep them running. The same controls apply to the four integrations. Stock tasks also support inventory scopes.

| Editor choice | SNBT scope | What counts |
|---|---|---|
| Primary link | SINGLE | First team link. A network-wide task on one active endpoint reads its connected network. |
| All team links | LINKED | Linked targets within the dimension filter. Measurements wait for every selected link to load and match its bound block type. |
| Around primary link | RADIUS | Eligible blocks in the primary link's dimension within 0–256 blocks of its coordinates, including the spherical boundary. |
| Fixed area | AREA | Eligible blocks within two inclusive corners. Set dimension and enter six integer coordinates, for example `-10 60 -10 10 72 10`. |
| Team claims | CLAIMED | Loaded block entities in chunks claimed by this team. Requires FTB Utilities on 1.12.2 or FTB Chunks on later ports. Allies' claims are excluded. |
| Whole dimension | DIMENSION | Eligible blocks in the specified dimension, such as `minecraft:overworld`. |
| Any one online member | PLAYER | One member must independently meet the item goal. A change of qualifying player breaks a streak. |
| Online team inventory | TEAM | Combine online members' item readings. |

Radius, area and dimension include explicit links, indexed team placements and team claims. Only loaded targets count. Unloading a chunk can lower the total in these three scopes and in claims. Prefer explicit links for exact or maximum stock checks. An empty selection never counts as zero. The optional dimension field also limits players and links. Inventory scopes exclude spectators, armor, offhand, ender chests and nested inventories. Progress belongs to the FTB team.

Choose **Total** for additive quantities such as bread, **Highest reading** for a goal like one mixer reaching 128 RPM, or **Lowest reading** for a lower bound on every available reading. Unavailable probes and nonmatching machines are skipped. Use a specific block filter where supported. Any one member compares individual inventories directly. Processing tasks count eligible committed operations, independent of the measurement combiner. A team does not need every linked machine loaded for a processing event.

For a double chest, link both halves to count all slots. Each half contributes its own slots. Unopened loot containers are skipped. Network probes share a live identity where supplied by the adapter. Two equivalent views with a shared handler or [registered backing](api.md#shared-stock-endpoints) count once per stock goal. Inconsistent views of the same backing invalidate the reading. A registered remote block must also be attributed to the same team. Unregistered proxies can expose different capability wrappers for the same backing storage. Use a single endpoint or the dedicated network task for those systems. Attribution follows the observed endpoint. It cannot prove exclusive ownership of every connected resource.

## Example

Use this task fragment to require a stack of bread across multiple barrels for one minute at 20 TPS.

```snbt
{
  id: "180A010000000002"
  type: "questweft:items"
  scope: "LINKED"
  aggregation: "SUM"
  filter: "minecraft:bread"
  threshold: 64L
  comparison: "MINIMUM"
  duration: 1200
}
```

## Administration

`/questweft bind Alex 120 64 -40` **replaces all** team links. Use `add` to preserve existing links, `release 120 64 -40` to free an individual position in the current dimension and `unbind Alex` to clear all. Verify authorization before granting links. Link and placement ownership use FTB team IDs. After joining a different party, the original placer can use the linker on their unclaimed block to move it to the new party. The current claim owner can reclaim a stale link. Recheck assignments with `/questweft links`. Saved data schema 2 reads legacy single bindings. Back up the world before upgrading. Install matching builds on client and server because task synchronization includes the new fields.

## Example chapter for a farming pack

The [scope examples](../examples/scopes.snbt) give four task fragments for the modern editor. Choose one task at a time or assign fresh task IDs when reusing them. Match the fields in the editor. The file is a list of tasks and does not include a complete chapter.

| Player objective | Author setup | Why progress might pause |
|---|---|---|
| Keep a stack of bread in the bakery for a minute | Link the bakery containers and sum their contents | A missing or unloaded link pauses measurement and interrupts a streak |
| Fill a single granary with 128 wheat | Use Highest within 16 blocks of the primary link | Spreading the wheat across several barrels cannot meet this condition |
| Gather 12 apples together | Use online team inventory and Total | Apples in offhands, chests and offline inventories do not count |
| Keep 32 carrots in the farm for 30 seconds | Enter the farm's inclusive corners and dimension | A qualifying container must be loaded and attributable to the team |

For a quest to feed villagers, avoid using stock alone as proof of delivery. The bread example only verifies a reserve. Likewise, placing items into a storage network never establishes that a recipe ran.

## Find a linked block on NeoForge

Use `/questweft links` to get the team list, then `/questweft highlight 1` to locate the primary link. Substitute the number of another link to locate it. Stand less than 30 blocks away in the same dimension. The target must be loaded and accessible to your team. The command does not load a remote chunk.
