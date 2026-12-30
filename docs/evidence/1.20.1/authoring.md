# Forge 1.20.1 authoring and extension guide

Start with the [bakery walkthrough](examples/README.md). Use the same 0.0.1 jars, dependency versions and chapters on a test copy before updating a pack. Install the core on both sides. Add an adapter only with its host mod. [Combined client setup](clients.md) and [recovery](README.md) include the tested dependency and persistence details.

## Choosing an objective

| Question | Task and unit | Evidence needed |
| --- | --- | --- |
| Is a resource present? | items, fluid (mB), energy (FE), infrastructure (blocks) | Current authorized stock or loaded matching blocks |
| Is a furnace hot? | furnace_lit (one per lit furnace) | Lit state, sampled every five ticks for an ordinary reading |
| What did it make or use? | item_production, ingredient_consumed (items) | Successful smelt and consumed ingredient, excluding a failed attempt |
| Is material moving? | item_throughput (items) | Committed gross movement. A loop can move the same stack twice |
| Has it left circulation? | item_delivery (items) | Trusted final surrender. Use a hand-in for an exclusive, debited payment |
| How much energy or fluid was produced or consumed? | energy_generation, energy_consumption (FE), fluid_production (mB) | A provider reporting executed amounts. Stored balances cannot establish production |
| How efficient was a conversion? | efficiency (basis points, 10000 = 100%) | Useful and supplied energy for one operation |
| Did multiple objectives finish? | compound | Up to 64 distinct nonzero task IDs in hexadecimal, separated by spaces or commas. Set required to zero for all. Use other quests' noncompound tasks and a nonrepeatable parent |

## Fields and resets

* **scope** selects SINGLE for the primary target, LINKED for linked targets, RADIUS around a center, AREA for two inclusive corners, CLAIMED for eligible claims or DIMENSION for the selected dimension. Use PLAYER and TEAM only with supported inventory stock. Use SINGLE or LINKED for an exclusive order. Set **dimension** to a full ID such as minecraft:overworld, **radius** in blocks (0–256) and **corners** to six integers in x y z x y z order. Inspect links with `/questweft links`. Operators can bind, add, release or unbind targets. A configured area gives no right to a foreign machine.
* **filter** selects the resource. Use full lowercase registry IDs. Sided tasks support a suffix such as @north. Blank is a wildcard only for optional filters. Leave unfiltered flags blank. **aggregation** selects SUM, HIGHEST or LOWEST. **comparison** selects MINIMUM, MAXIMUM or EXACT against **threshold**. Use **duration** in ticks for a sustained reading and **grace** for the permitted gap. Duration zero checks once. Sustained tasks require per-tick observations. A missing, unauthorized or unloaded source cannot be treated as a measured zero.
* **recipe**, **input** and **output** narrow an event. A task counting completed operations can share a pattern with another counting actual output units. **count** times **batches** sets the target. Use positive values within signed long range. Use canonical registered payment items, never air. A nonempty item picker overrides typed text. **personal_xp** applies to personal hand-ins, in XP points. Use a unique saved UUID for each purchase and reuse it for retries. Follow [the recovery procedure](README.md) on ambiguity.
* **window** zero accumulates events. A positive width counts the trailing interval excluding its left boundary, up to 72000 ticks. **sustain** asks for a maintained rate. **consecutive** selects fixed intervals, with width capped at 36000. The editor supplies 1200 ticks if duration or fixed intervals need a width. **best** requires a rolling window with neither duration nor fixed intervals. A nominal second is 20 ticks. Use game ticks for calculations during lag.
* Stage changes on a stopped copy. Keep task IDs stable for unchanged contracts. Changed targets, batches, widths, scopes, dimensions, corners, radii and event filters can change the rolling history key. Existing FTB completions, claims and pending debits require separate review. For a new economic contract use a new task ID, reconcile old receipts first and retain the original save. Do not reuse a deleted ID as a reset. Import 1.20.1 hex IDs as strings. Remap references together when migrating numeric legacy IDs.

If progress stalls, check prerequisites and task order, run `/questweft status <task-hex>`, then inspect ownership, loaded chunks, power, network availability, structure formation and filters. A server without an adapter cannot evaluate its objectives. See [missing provider restore](provider/README.md). Keep monitored regions small and loaded during tests. Prefer a linked machine to repeating large overlapping area queries.

## Provider contract

Register on both sides during common setup via enqueueWork. Give each new task type a unique namespaced ID. [Workshop](../../../tools/forge-1.20.1/workshop/Workshop.java) registers a binary detector, rejects loot-bearing barrels before inventory reads, supplies a blank filter rule and translates progress. For a network or multiblock return one stable identity shared by all its live endpoints. Recompute the identity after replacement, split or merge. Return null if unavailable. Use Metrics.unavailable for an unreadable probe. Never retain unloaded entities in a static cache, load chunks from a probe or mutate inventories during inspection. Metrics.Presentation accepts 1–20 ticks.

Use the logical server thread. Report only committed operations. Reuse the same object token across callbacks for one completion in one tick. Publish the whole rolled batch once, excluding containers and failed rolls. For an operation count use Processing.record. For units use separately registered recordUnits or recordFluid tasks. A provider may registerOutput and report recordQuantity or recordFluid when it knows the amount independently of the identifying stack. Use registerFluidJobs for completed orders. Supply registered nonempty fluids. For a linked two-stage route capture committedStage at each endpoint with the same handoff object. The first output and second input must match entirely in the same tick, level and linked ownership. Call recordRoute once. Do not infer chains from nearby machines. Use Processing.surrender with a persistent UUID and synchronous exact debit for exclusive transfers.

The added methods coexist with the original register, record and probe signatures. Existing job counts stay in jobs. Add a distinct task type to switch to units. The long factory run exercises earlier integration binaries. Rebuild providers against the pinned game and mappings when changing loader or Minecraft version. Do not distribute the development workshop jar in an installed pack.

### Processing API review changes

* Reserve `Processing.record` for a committed operation registered with `Processing.register`. Generic reports cannot advance typed item, fluid, job, route, surrender or built-in resource tasks. Use `ResourceEvents` for the built-in reports. A failed report must leave the operation available to a corrected typed callback.
* A provider without a recipe identity can register `EditorRules.noRecipe("example:transfer", false)` in common setup. This hides both recipe and input and removes stale values during NBT and network reads. Pass true only when a real consumed item exists. The input picker stays available in that case. Other providers retain their existing recipe behavior. Back up chapters before saving the normalized version.
* The first nonzero increment can satisfy a STARTED prerequisite before the objective finishes. Reuse the operation token for all same-tick evidence, even for secondary products and energy. Newly opened tasks wait for another operation.
* A pending native team XP grant can block another payment even after FTB resets the quest. Review every outstanding operation before changing a reward. If an ID was changed, restore the original quest and reward when verifying the old payout. See [manual grant recovery](review/reduced.md).
