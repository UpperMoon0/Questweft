# Forge 1.16.5 editor and build checks

All five MIT 0.0.1 projects built independently with Forge 36.2.42, ForgeGradle 6.0.54, official mappings, Gradle 8.14 and a Corretto 8u514 toolchain. [JUnit results and packaged SHA-256 hashes](tests.txt) cover 119 tests. Run `bash ../gradlew build` in each forge-1.16.5 directory, starting with core. For adapters point `-PquestweftMaven=file:///path/to/local-repo` at the local core JAR and generated Maven POM in dev/nstut/questweft/questweft-forge-1.16.5/0.0.1. No publication is required.

| Project | Tested commit | Pinned runtime |
| --- | --- | --- |
| Questweft | c933b75 | FTB Quests 1605.3.7-build.199, FTB Teams 1605.3.0-build.157, FTB Library 1605.3.5-build.724, Architectury 1.32.68, Item Filters 3376819 |
| Questweft-Create | 894cde4 | Create 0.3.2g, Flywheel 3459739 |
| Questweft-Mekanism | 06a8fe1 | Mekanism 10.1.2.457 |
| Questweft-AE2 | ede06fe | AE2 8.4.7 |
| Questweft-Refined-Storage | 1b753d0 | Refined Storage 1.9.18 |

## Native editor run for #13 and #14

Use mapped development JARs of the four adapters and their upstream mods in the core module's build/run-client/mods. For each adapter combine build/classes/java/main and build/resources/main using build/tmp/jar/MANIFEST.MF from its normal build. Use ForgeGradle's mapped upstream dependencies. On a display or Xvfb run from forge-1.16.5 with a disposable client directory.

```sh
QUESTWEFT_EDITOR_PACK=1 QUESTWEFT_CAPTURE_EDITOR=1 bash ../gradlew -PeditorTest runClient
```

The recorded software-rendered run skipped downloadAssets using the 1.16 asset index and built-in English assets. The [client log](editor.txt) records six successful FTB creation callbacks. Scripted native controls rejected “33 RPM”, a lone minus for duration and an invalid filter. Correcting the draft retained 33 and 1,200 ticks. Display-name searches selected bread, stone, a 1k disk, a millstone and a basic smelting factory. AE2 online took an empty filter. The fixture compared the preview with the reloaded task title. The common value 33 exercises serialization even where a single machine cannot meet it.

The separate stock example compared one-time and sustained previews and verified cancellation. Both [scale 1](objective-1.png) and [scale 2](objective-2.png) show 64 items for 1,200 ticks at 854 × 480. The short row leaves the full target in the tooltip. The client also exercised status packet serialization and condition-specific advice.

The fixture starts from a local chapter and uses FTB callbacks with synthetic text and button input. It bypasses quest-tree placement, network persistence and a second player's session. It does not establish missing-provider behavior or multiplayer repair after restart.

## Missing resource follow-up

The [repeat run](missing-target.txt) entered absent_provider:bread while editing stock. Saving was blocked, the missing mod or target message appeared in the draft, and 33 items and 1,200 ticks survived correction. All six creation callbacks passed again. This checks a missing resource namespace in an installed stock task. A removed adapter that no longer registers a task with FTB cannot open that task's creation editor.

The [follow-up client run](units.txt) rebuilt all five projects and checked matching clock units for sustained progress and its maximum, plus singular units. The original diagnostic screenshots in 372e9b6 predate these formatting fixes. The adapter language revisions are dfc81eb (AE2), 62f6c4b (Refined Storage) and 09560ad (Mekanism).

## Protocol 4 validation

Core 3a313fe, Create 2568b9f, Mekanism 9bbadb6, AE2 7556f5f and Refined Storage 5fa0de7 passed [126 JUnit tests](protocol-4-tests.txt). The normal builds used the same pins and local dependency layout as above. Each adapter's opt-in fixture also compiled with compileJava and createSrgToMcp. The properties were `-PcreateLegacyTest`, `-Pacceptance`, `-PfactoryTest` and `-PfactoryTest` in that order. These compilation checks do not establish that every standalone legacy scenario ran.

The updated [combined client run](protocol-4-editor.txt) passed eight native FTB creation callbacks. For flags, 33 is now rejected for one target or the highest single reading. A sum across linked targets can still use 33. The saved flag objectives use one barrel, one AE2 network, one active machine, one RS network and one active RS controller. Bread, disk percentage and millstone RPM use 33. All eight use 1,200 ticks. The fixture checks the saved task preview and matching clock units. It also rejects bread as an AE2 cell and filters on fixed QIO, boiler and SPS readings. The [invalid number dialog](invalid-number-2.png) shows the field message and disabled Accept control at GUI scale 2.

The scope and rolling-window checks use the native editor draft. The [two-client run](loopback/README.md) exercises the server-side observation and stock checks. Subsecond objectives include hundredths in both progress and maximum so the display can distinguish the final tick.
