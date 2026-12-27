# Questweft for NeoForge 26.1.2

Build this target independently with Java 25. From this directory run `./gradlew build` to produce the mod and sources in `build/libs`. The wrapper pins Gradle 9.8.0. Run `./gradlew -Pacceptance runGameTestServer` separately for the real server test. This profile includes test registrations and disables packaging.

Install the mod on clients and the server. Use these versions to reproduce the development environment.

| Component | Build version |
| --- | --- |
| Minecraft | 26.1.2 |
| NeoForge | 26.1.2.76 |
| FTB Library | 26.1.2.13 |
| FTB Teams | 26.1.2.5 |
| FTB Quests | 26.1.2.10 |
| FTB Chunks (optional) | 26.1.2.11 |

See the [core documentation](../README.md) for objectives and the linking tool. In this version FTB Quests saves task fields using JSON5. Use the editor to author new quests. Java providers use `net.minecraft.resources.Identifier` for recipe IDs. Recompile providers against `dev.nstut.questweft:questweft-neoforge-26.1.2:0.0.1` with Java 25 before using them on this target.

The item, fluid and energy tasks read current quantities through NeoForge transfer handlers. Append a face to the filter for sided handlers, for example `minecraft:water@up`. No transfer handler can establish that an item was manufactured. The processing API accepts completion events from separate provider mods.

See the [pack guide](../docs/pack-guide.md) for sided storage, grace periods and migration. See [contracts](../docs/contracts.md) for processing windows, repeatable orders and compound milestones.

See [resource contracts](../docs/resources.md) for furnace credit and provider-dependent tasks.
