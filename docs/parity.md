# Core parity and limits

Each row describes implementation availability. [Validation](validation.md) records the narrower set of scenarios exercised in a game. [Compatibility](compatibility.md) records upstream pins. A Java provider must be compiled separately for its loader and Minecraft version.

| Capability | Forge 1.12.2 | Forge 1.16.5 | Forge 1.20.1 | NeoForge 1.21.1 | NeoForge 26.1.2 |
|---|---|---|---|---|---|
| Item stock, inventory scopes | Yes | Yes | Yes | Yes | Yes |
| Fluid stock | Forge fluid name | Registry ID | Registry ID | Registry ID | Registry ID |
| Stored FE, loaded infrastructure | Yes | Yes | Yes | Yes | Yes |
| Linked two-stage production | Yes | — | — | Yes | Yes |
| Furnace activity | Burning fuel | Cooking progress | Lit | Lit | Lit |
| Recipe ingredients consumed | — | — | Yes | — | — |
| Typed output API | — | — | Units, fluids and jobs | Output quantities and jobs | Output quantities and jobs |
| Committed production batch API | Yes | — | Yes | Yes | Yes |
| Native item and block pickers | Yes | Yes | Yes | Yes | Yes |
| Fluid stock picker | GuiSelectFluid | FluidConfig | Yes | Yes | Yes |
| Duration display | Legacy ticks | Minutes and seconds | Minutes and seconds | Minutes and seconds | Minutes and seconds |
| KubeJS binding | Event | Plugin | Plugin | Plugin | Plugin |
| Exclusive surrender API | Yes | Yes | Yes | Yes | Yes |
| [Player hand-ins and order status](orders.md) | Yes | Yes | Yes | Yes | Yes |
| Best rolling quantity | Yes | Yes | Yes | Yes | Yes |
| Explicit stock face | Yes | Yes | Yes | Yes | Yes |
| Minimum, maximum, exact, duration and grace | Yes | Yes | Yes | Yes | Yes |
| Compound milestones | 8-digit IDs | 16-digit IDs | 16-digit IDs | 16-digit IDs | 16-digit IDs |
| Furnace output, quantity windows and batches | Input and output only | Yes | Yes | Yes | Yes |
| Vanilla hopper push throughput | Yes | Yes | Yes | Yes | Yes |
| Fluid production, FE generation and use, delivery, efficiency | Provider | Provider | Provider | Provider | Provider |
| Consecutive interval quotas | Yes | Yes | Yes | Yes | Yes |
| [Sustained sliding rates](sustained.md) | Yes | Yes | Yes | Yes | Yes |
| Persisted rolling buckets | Yes | Yes | Yes | Yes | Yes |
| Renewable orders | FTB | Team payout option | FTB | FTB | FTB |
| Claims | FTB Utilities | FTB Chunks | FTB Chunks | FTB Chunks | FTB Chunks |
| Linker metal | Iron | Iron | Copper | Copper | Copper |
| Dimension filter | Numeric | Resource ID | Resource ID | Resource ID | Resource ID |

**Provider** requires a registered operation hook from another mod. See [resource contracts](resources.md) for the seven additional task types and their units. A PLAYER check still contributes to the FTB team. The [task index](task-index.md) compares task labels across all five modules.

## Remaining boundaries

- The core can read exposed stock, verify furnace production, measure hopper pushes and accept processing callbacks. It cannot infer generation, consumption, net delivery, efficiency or verified manufacturing from inventory deltas.
- Choose sustained rolling rates for a sliding minimum, or consecutive periods for separate quotas. On Forge 1.16.5, hover arrows compare up to six recent readings. On NeoForge, hover over a measurement to compare up to four recent readings. The client clears stale or unavailable samples. Historical peak-rate charts are unavailable.
- Personal hand-ins support independent XP and progress on all five ports. General individual quest rewards, universal ownership of arbitrary storage proxies and custom live diagnostic panels are pending.
- The 26.1.2 integrations currently include Refined Storage only. See the [version and loader counts](compatibility.md#neoforge-2612-dependency-review) before changing support.

See the [pack guide](pack-guide.md) for recipes, configuration, server tuning and upgrades.

## Linked production on NeoForge

Use `questweft:chain_production` for final items made across two explicitly linked machines owned by the same team. Set the input filter to the original ingredient and the output filter to the final product. Leave the recipe blank. A trusted provider must track the entire intermediate batch through both commits in one server tick. Moving matching stacks through a chest gives no credit. See the [provider contract](api.md#linked-production-on-neoforge).

## Forge 1.12.2 workshop

Use [furnace_active](../tools/forge-1.12.2/workshop/core/config/ftbquests/normal/chapters/00771000/00771102.snbt) with an empty filter, a minimum of one and a duration of 100 ticks for five seconds of burning at 20 TPS. Fuel can burn while output is blocked. Use a production task to count smelted items.

[chain_production](../tools/forge-1.12.2/workshop/extension/00771108.snbt) counts final output items. A provider must explicitly connect two committed steps using the [chain API](../forge-1.12.2/src/main/java/dev/nstut/questweft/ChainLinks.java). Link both distinct machines to the same team. The handle is single-use, must finish in the same server tick and requires the exact intermediate stack. The wheat-to-bread example needs the [workshop extension](../tools/forge-1.12.2/workshop/Bakery.java). Placing a hopper between unrelated machines does not create a chain.

## Forge 1.16.5 cooking

Use `questweft:cooking` for a furnace, blast furnace or smoker that is actually advancing. An empty filter accepts any of these. Enter a block ID such as `minecraft:smoker` to select one type. In [First Workshop](../forge-1.16.5/examples/README.md#first-workshop), link the furnace and hold a minimum of one for 100 ticks. An incompatible item in the output breaks the hold. A lit but idle furnace gives no cooking credit. Keep the production task separate to count ingots.
