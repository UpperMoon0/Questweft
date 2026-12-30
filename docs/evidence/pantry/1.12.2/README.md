# Legacy pantry and workshop editors

Forge 14.23.5.2864 on Minecraft 1.12.2 loaded the [pantry chapter](../../../../examples/legacy/61100000) together with all four adapter chapters. The [runtime manifest](runtime.sha256) records the five staged 0.0.1 JARs, Forge, the matching upstream mods, optional Mekanism Generators, client CTM and the disposable capture fixture.

| Native FTBLib editor | Expected task settings |
| --- | --- |
| [Pantry](61100011.png) | Linked sum of bread, minimum 64 for 100 ticks, zero grace |
| [Smelting](61100012.png) | Linked iron ingot production, two batches of two within 1,200 ticks |
| [Compound](61100013.png) | Both members required, IDs `61100011` and `61100012` |
| [Create](61200011.png) | Highest linked millstone speed, minimum 16 RPM for 100 ticks |
| [Mekanism](61300011.png) | Highest linked machine activity, minimum one for 100 ticks, no block restriction |
| [AE2](61400011.png) | Linked iron ingot stock, sum at least 64 for 100 ticks |
| [Refined Storage](61500011.png) | Linked iron ingot stock, sum at least 64 for 100 ticks |

These screenshots come from the first session. In the smelting editor the **Pick output item** action initially displays Air. The saved **Output item ID** and the title both show iron ingots. The [picker](../../../../forge-1.12.2/src/main/java/dev/nstut/questweft/Picker.java) starts empty for this action. The compound task’s [parser](../../../../forge-1.12.2/src/main/java/dev/nstut/questweft/Compound.java) accepts the comma in the example as well as spaces.

## Reproduction

1. Prepare a disposable Forge installation with Java 8. Use the same mods on both sides except for client-only CTM and the capture fixture. The test used Temurin 8u514, a flat world with seed 1122 and a dedicated offline server restricted to `127.0.0.1:25812`. Keep offline mode confined to the local test instance.
2. Follow the [legacy import instructions](../../../../examples/README.md#install-one-chapter). Copy each repository’s `examples/legacy/61*` directory into `config/ftbquests/normal/chapters/`. Use a single index containing `61100000`, `61200000`, `61300000`, `61400000` and `61500000` in that order. Use `{version:9}` in `normal/file.snbt`. Check the [chapter hashes](chapters.sha256) from the normal directory.
3. Compile [Pantry.java](Pantry.java) as an isolated client-only Forge test mod against the mapped 1.12.2 dependencies. Reobfuscate with the module’s MCP-to-SRG mapping and SpecialSource, following the [fixture build pattern](../../../../tools/forge-1.12.2/compile-fixture.sh). Keep this helper out of the distributed mods.
4. Start the server and join with an FTB team. The test used the offline identity `WeftA` in team `alpha`. Enable editing with `ftbquests editing_mode true WeftA` in the disposable server console after joining. The fixture waits for team synchronization, serializes the received tasks with `writeData` and passes each live task’s own configuration to FTBLib’s `GuiEditConfig`. Minecraft saves a framebuffer capture per task. The client closes after the last capture.
5. Stop cleanly, retain the world and quest directory and repeat in new server and client processes. From this directory run `python3 verify.py first.log.txt second.log.txt /path/to/config/ftbquests/normal/chapters`. The [checker](verify.py) compares every explicitly configured task field, UID and type with the chapter files and compares the synchronized records across sessions.

## Evidence and scope

See the [first session](first.log.txt), [restart](second.log.txt) and [field comparisons](checks.txt). Logs are excerpts. These checks cover definition import, network synchronization, editor rendering and persistence across restart. The helper opens the native editor directly. It does not test manual navigation, edit submission, survival gameplay, interrupted streaks or quest completion.

The test used a limited client asset installation and software OpenGL. The external asset index was absent. Forge reported missing block textures for `minecraft:textures/block/texture.png` and `create:textures/block/palettes/vertical_framed_glass.png`. The client also logged an offline profile lookup failure. Forge logged missing signatures for FML and AE2. The Forge JAR matched the [official SHA-1](https://maven.minecraftforge.net/net/minecraftforge/forge/1.12.2-14.23.5.2864/forge-1.12.2-14.23.5.2864-universal.jar.sha1). The AE2 file matched a second download from CurseMaven for project 223794, file 2747063.
