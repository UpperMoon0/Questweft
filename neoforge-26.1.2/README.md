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

## Scripted editor check

Use an isolated copy with JDK 25. Place Refined Storage 3.5.0 (Modrinth build `l1fy4PmE`) and the 26.1.2 Questweft Refined Storage adapter in `run/mods`. The profile already loads Questweft core, FTB Quests, Teams and Library. Set `onboardAccessibility:false` in `run/options.txt` when running unattended. This test profile requests a 1280 × 800 window.

```sh
QUESTWEFT_EDITOR_PACK=1 QUESTWEFT_CAPTURE_EDITOR=1 ./gradlew -PeditorTest runClient
```

The title-screen fixture opens FTB's native creation GUI on a blank chapter for item stock, infrastructure, online networks and disk usage. It drives the numeric inputs, display-name search, selection button and Shift+Enter. An invalid face, stone as infrastructure, a filter on an online network and bread as a disk must block the corresponding callbacks. Single-source status checks reject a threshold above one. The fixture also checks linked sums, area coordinates, best-rate conflicts and quantity overflow. After correction, each callback must return a task with the expected filter, threshold and duration. The test compares the JSON5 round-trip with the preview. The separate stock example checks cancellation and screenshot layouts. Omit `QUESTWEFT_EDITOR_PACK` to run core alone.

No server is attached. The fixture supplies bread, barrel, stone and the 1k storage disk on local holders because the title screen lacks loaded world components. It suppresses FTB's empty search button, which otherwise tries to read air's unbound item name. The resource choices still use the native search, click and accept handlers. It removes the FTB title setter from the save list because that setter sends a packet even when the title is unchanged. The creation callback is intercepted before network dispatch. Multiplayer synchronization and survival progress require separate tests.

The [client log and hashes](../docs/evidence/26.1.2/editor-interaction.txt) cover four creation callbacks. The stock preview and both action buttons fit at [GUI scale 2](../docs/evidence/26.1.2/objective-2.png) and [scale 3](../docs/evidence/26.1.2/objective-3.png). The [invalid numeric input](../docs/evidence/26.1.2/invalid-number-3.png) shows the allowed range and a disabled confirmation button. The dedicated missing-resource message and its overlay assertion were added after this capture.

## Receipt recovery

Use the [payment commands and reconciliation rules](../docs/orders.md) with these version-specific storage details. Keep the world's `questweft/hand-ins` receipts and guards together. Minecraft 26.1.2 uses `players/data` and selects the integrated owner's stored UUID in its own player-data loader. This port calls that loader for the checkpoint. FTB Quests 26.1.2.10 persists team data in `ftbquests/<team>.json5`. The server loads it into separate TeamData before accepting a milestone or claim as durable. An unreadable record is insufficient evidence.

From the repository root, run this command with Java 25 after building the module.

```sh
bash tools/replay-hand-ins.sh neoforge-26.1.2/build/libs/questweft-neoforge-26.1.2-0.0.1.jar
```

The journal driver starts three JVMs. The separate furnace GameTest interrupts an external provider after removal, rejects a reconstructed operation and checks that only an operator can void it. It then submits three of eight bread using a deterministic offline FakePlayer. The test expects three saved quest units, a personal seven XP and a single seven-XP shared reward after two attempts. It checks five remaining bread in hand, then reads back the player XP, receipt marker, claimed flag and team progress. This is a live GameTest with save verification. The [26.1.2 dedicated recovery record](../tools/recovery-26.1.2/README.md) also covers 22 process exits, 12 TCP replays, offline party reassignment and a competing claim.
