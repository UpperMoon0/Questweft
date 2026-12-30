# Questweft

<img src="project-icon.png" alt="Questweft" width="96" align="right">

Questweft connects FTB Quests to the state of a Minecraft world. A quest can ask players to keep a barrel stocked through the night, maintain a reserve of water or keep a particular structure available. Add integrations to measure more systems.

[Hand in items individually or as a team, track your best minute and check order progress](docs/orders.md)

**Development preview · 0.0.1** — All five modules have builds for Forge 1.12.2, 1.16.5 and 1.20.1 and NeoForge 1.21.1. The core and Refined Storage also have NeoForge 26.1.2 builds. Release acceptance is pending. See [compatibility and source notes](docs/compatibility.md) and [validation scope](docs/validation.md).

[All five task catalogs](docs/task-index.md) · [0.0.1 packaged build check](docs/packaged-0.0.1.md) · [Core feature matrix](docs/parity.md) · [Pack cookbook, server tuning and migration](docs/pack-guide.md)

For a continuous production target, follow the [sustained rate example](docs/sustained.md). See [production and resource contracts](docs/resources.md) for furnace objectives, energy units, hopper throughput, delivery and provider requirements.

See [processing contracts and compound objectives](docs/contracts.md) for rolling rates, batch sizes and combining milestones.

[Import a workshop chapter](examples/README.md) · [Changelog](CHANGELOG.md) · [MIT license](LICENSE)

## Minecraft targets

The main guide describes NeoForge 1.21.1. Use the matching loader build on both sides. These experimental ports have separate dependency pins and task lists. Test on a copy of your world.

- [Forge 1.12.2](forge-1.12.2/README.md)
- [Forge 1.16.5](forge-1.16.5/README.md)
- [Forge 1.20.1](forge-1.20.1/README.md)
- [NeoForge 26.1.2](neoforge-26.1.2/README.md)

On 1.12.2 and 1.16.5 craft the linker with iron, a compass and redstone. On newer targets use copper in place of iron. A team can use a primary link, several links or an area of loaded machines. Claim discovery uses FTB Utilities on 1.12.2 and FTB Chunks on later versions. The core item stock task can also read one online member or combine team inventories.

## NeoForge 1.21.1 installation

Install the same versions of NeoForge, Architectury, FTB Library, FTB Teams, FTB Quests and Questweft on the server and every client. Use the runtime JAR from the appropriate build. Keep sources JARs out of the mods directory. No technology mod is required.

| Optional integration | Examples |
|---|---|
| [Create](https://github.com/UpperMoon0/Questweft-Create) | Kinetics and processing |
| [Mekanism](https://github.com/UpperMoon0/Questweft-Mekanism) | Factories and chemicals |
| [Applied Energistics 2](https://github.com/UpperMoon0/Questweft-AE2) | ME network and crafting CPU state |
| [Refined Storage](https://github.com/UpperMoon0/Questweft-Refined-Storage) | Storage networks and jobs |

## Author a stock quest

1. Place a barrel. Craft a **Quest Linker** with a compass, copper ingot and redstone dust. Use it on the barrel and check `/questweft links`.
2. In the FTB Quests editor, add **Items in stock**. Enter `minecraft:bread` as the filter, choose **At least**, set the target to 64 and set consecutive ticks to 1200.
3. Put a stack of bread in the barrel. At 20 ticks per second, the team needs one minute of uninterrupted stock. Take a loaf out early and the streak resets. See the [task fragment](examples/bread.snbt).

![The native FTB Quests editor configured for a stack of bread over 1,200 ticks](docs/editor.png)

See the [player and pack author guide](docs/scopes.md) for multiple links, network measurements, team claims, area and inventory scopes, and administrator commands.

## Stock and milestone tasks

| Task | Filter | Reading |
|---|---|---|
| `questweft:items` | Item ID | Sum of matching stack counts |
| `questweft:fluid` | Fluid ID | Matching stored millibuckets |
| `questweft:energy` | Leave empty | Stored FE |
| `questweft:infrastructure` | Block ID | 1 for a matching loaded block entity |
| `questweft:furnace_lit` | Leave empty | Forge 1.20.1 and both NeoForge builds. Each eligible furnace contributes one while lit, even without a completed smelt |
| `questweft:compound` | Task IDs from other quests | Count of completed milestones toward all, any or a specified threshold |

For core item and fluid stock an empty filter accepts all resources. Item and fluid filters compare registry identity only. The first three tasks use unsided capabilities by default. Append a face such as `@north` to the filter for sided storage. Each face is a separate view. They measure stock. Inserting or extracting resources never accrues manufacturing credit.

Minimum, maximum and exact comparisons include equality. Zero duration normally checks every 20 ticks. Lit furnaces check every five ticks. Positive duration samples every server tick while a member is online. Optional grace pauses a streak on a brief threshold miss for up to the configured number of ticks. The default is zero. Interrupted observation, a restart or a missing reading breaks an unfinished streak. FTB persists completed tasks and cumulative processing progress. An unavailable target cannot satisfy even a zero threshold.

## Troubleshooting

If progress stalls, check the selected team, block type and dimension. Keep the chunk loaded through normal gameplay. Verify that the target offers the selected capability and the filter names a registered resource. Compare units carefully. A maximum or exact snapshot shows a pass or fail result. Continuous tasks report ticks and synchronize at the start, once per second, on reset and at completion.

[Develop an integration](docs/api.md) · [Report an issue](https://github.com/UpperMoon0/Questweft/issues) · [NsTut Discord](https://discord.gg/4vD9WuT2As) · [MIT license](LICENSE)
