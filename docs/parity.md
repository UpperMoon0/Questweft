# Core parity and limits

Each row describes implementation availability. [Validation](validation.md) records the narrower set of scenarios exercised in a game. [Compatibility](compatibility.md) records upstream pins. A Java provider must be compiled separately for its loader and Minecraft version.

| Capability | Forge 1.12.2 | Forge 1.16.5 | Forge 1.20.1 | NeoForge 1.21.1 | NeoForge 26.1.2 |
|---|---|---|---|---|---|
| Item stock, inventory scopes | Yes | Yes | Yes | Yes | Yes |
| Fluid stock | Forge fluid name | Registry ID | Registry ID | Registry ID | Registry ID |
| Stored FE, loaded infrastructure | Yes | Yes | Yes | Yes | Yes |
| Explicit stock face | Yes | Yes | Yes | Yes | Yes |
| Minimum, maximum, exact, duration and grace | Yes | Yes | Yes | Yes | Yes |
| Compound milestones | 8-digit IDs | 16-digit IDs | 16-digit IDs | 16-digit IDs | 16-digit IDs |
| Processing windows and batches | Provider | Provider | Provider | Provider | Provider |
| Persisted rolling buckets | Yes | Yes | Yes | Yes | Yes |
| Renewable orders | FTB | Team payout option | FTB | FTB | FTB |
| Claims | FTB Utilities | FTB Chunks | FTB Chunks | FTB Chunks | FTB Chunks |
| Linker metal | Iron | Iron | Copper | Copper | Copper |
| Dimension filter | Numeric | Resource ID | Resource ID | Resource ID | Resource ID |

**Provider** requires a registered operation hook from another mod. The five built-in task types are items, fluid, energy, infrastructure and compound. A PLAYER check still contributes to the FTB team.

## Remaining boundaries

- The core can read exposed stock and accept processing callbacks. It cannot infer generation, consumption, net delivery, efficiency or verified manufacturing from inventory deltas.
- A rolling window counts operations in a trailing interval. A peak or a sustained rate across successive intervals needs a separate evaluator.
- Personal reward ledgers, a dedicated KubeJS binding, universal ownership of arbitrary storage proxies and custom live diagnostic panels are pending.
- The dependency review found no supported 26.2 FTB stack. The 26.1.2 integrations currently include Refined Storage only. Review new upstream releases before changing support.

See the [pack guide](pack-guide.md) for recipes, configuration, server tuning and upgrades.
