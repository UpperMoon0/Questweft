# Questweft

![Project mark](mark.svg)

Questweft connects FTB Quests to the state of a Minecraft world. A quest can ask players to keep a barrel stocked through the night, maintain a reserve of water or keep a particular structure available. Add integrations to measure more systems.

**Development preview · 0.0.1** — The first target is NeoForge 1.21.1. Release acceptance is pending. See [compatibility and source notes](docs/compatibility.md) and [validation scope](docs/validation.md).

## Installation

Install the same versions of NeoForge, Architectury, FTB Library, FTB Teams, FTB Quests and Questweft on the server and every client. Use the runtime JAR from the appropriate build. Keep sources JARs out of the mods directory. No technology mod is required.

| Optional integration | Examples |
|---|---|
| [Create](https://github.com/UpperMoon0/Questweft-Create) | Kinetics and processing |
| [Mekanism](https://github.com/UpperMoon0/Questweft-Mekanism) | Factories and chemicals |
| [Applied Energistics 2](https://github.com/UpperMoon0/Questweft-AE2) | ME network and crafting CPU state |
| [Refined Storage](https://github.com/UpperMoon0/Questweft-Refined-Storage) | Storage networks and jobs |

## Author a stock quest

1. Place a barrel. In its dimension, have an operator run `/questweft bind Alex 120 64 -40` with the name of an online team member and the barrel's coordinates.
2. In the FTB Quests editor, add **Items in stock**. Enter `minecraft:bread` as the filter, choose **At least**, set the target to 64 and set consecutive ticks to 1200.
3. Put a stack of bread in the barrel. At 20 ticks per second, the team needs one minute of uninterrupted stock. Take a loaf out early and the streak resets. See the [task fragment](examples/bread.snbt).

![The native FTB Quests editor configured for a stack of bread over 1,200 ticks](docs/editor.png)

A binding reserves a dimension and position for one FTB team. Rebinding replaces that team's prior target. Use `/questweft unbind Alex` to release it. Deleting an FTB team releases its binding. Operators can also use `/questweft release 120 64 -40` in the original dimension without an online team member. FTB Quests controls how progress is merged when players change parties. The operator is responsible for checking ownership. Only bind trusted locations. A replacement of the same block type resumes monitoring with a new streak. A different block type is unavailable until rebound. Each team currently has one target across all active tasks.

## Task reference

| Task | Filter | Reading |
|---|---|---|
| `questweft:items` | Item ID | Sum of matching stack counts |
| `questweft:fluid` | Fluid ID | Matching stored millibuckets |
| `questweft:energy` | Leave empty | Stored FE |
| `questweft:infrastructure` | Block ID | 1 for a matching loaded block entity |

An empty filter accepts all resources. Item and fluid filters compare registry identity only. The first three tasks read unsided capabilities. They measure stock. Inserting or extracting resources never accrues manufacturing credit.

Minimum, maximum and exact comparisons include equality. Zero duration uses a snapshot every 20 ticks. Positive duration samples every server tick while a member is online. Interrupted observation, a restart or a missing reading breaks an unfinished streak. FTB persists completed tasks and cumulative processing progress. An unavailable target cannot satisfy even a zero threshold.

## Troubleshooting

If progress stalls, check the selected team, block type and dimension. Keep the chunk loaded through normal gameplay. Verify that the target offers the unsided capability and the filter names a registered resource. Compare units carefully. A maximum or exact snapshot shows a pass or fail result. Continuous tasks report ticks and synchronize at the start, once per second, on reset and at completion.

[Develop an integration](docs/api.md) · [Report an issue](https://github.com/UpperMoon0/Questweft/issues) · [NsTut Discord](https://discord.gg/4vD9WuT2As) · [MIT license](LICENSE)
