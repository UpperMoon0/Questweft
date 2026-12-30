# Installed Forge 1.16.5 server checks for #6 and #8

Use [the regular import instructions](../../../../forge-1.16.5/examples/README.md) for a pack. The [test runner](../../../../tools/forge-1.16.5/installed/run.py) creates a fresh, offline, loopback-only server with a flat world. It copies the five reobfuscated MIT 0.0.1 JARs into an empty mods folder together with ten upstream mods. It checks the manifest versions, licenses and exclusion of the test classes. There are no instrumentation mods, acceptance classes on the classpath, scripts in the server, or injected server hooks for this test.

## Combined installation and client connection

The [combined installation](combined/mods.sha256) used the same 15 JARs as the [installed client connection test](client/README.md), including core with the MultiProbe API. FTB Quests loaded six chapters and 26 quests on the [initial boot](combined/initial.txt) and [restart](combined/restart.txt). All 28 task IDs, types and explicit settings survived. Neither server boot produced an ERROR or FATAL line. The [original files and both saves](combined/saved.sha256) matched the earlier archived SNBT byte for byte. Recheck the combined installation from the repository root with the following command.

```sh
python3 -B tools/forge-1.16.5/installed/audit.py docs/evidence/1.16.5/installed/combined
```

## Fresh flat-world rerun

The [next five builds](flat/mods.sha256) passed a [first boot](flat/initial.txt) and [restart](flat/restart.txt) without an ERROR or FATAL line. The server loaded six chapters and 26 quests. All 28 tasks retained their IDs, types and explicit settings. After both clean shutdowns the [saved generator](flat/restart-world.txt) matched the four requested layers and seed 1048576. The AE2 spatial storage dimension was present alongside all three vanilla dimensions. See [why these runners seed level.dat](flat-preset.md).

The [file digests](flat/saved.sha256) cover both saves and the input chapters. Each matched its earlier counterpart byte for byte, so the archive stores those files once. Recheck this run from the repository root with `python3 -B tools/forge-1.16.5/installed/audit.py docs/evidence/1.16.5/installed/flat`. The audit verifies the digests before reusing the earlier SNBT.

## Earlier candidate

The [mod hashes](mods.sha256) identify the installed binaries. The server used Corretto 8u514 with a 2 GiB heap, Minecraft 1.16.5 and Forge 36.2.42. See the [pinned dependency versions](../editor.md). The upstream integrations used Create 0.3.2g, Mekanism 10.1.2.457, AE2 8.4.7 and Refined Storage 1.9.18. Optional Mekanism Generators and KubeJS were absent.

## What the check covers

The runner copies both core chapters and the four adapter chapters into the same configuration directory. The [source hashes](sources.sha256) correspond to the files in [sources](sources). To exercise FTB Quests' own serializer the runner starts this disposable configuration with an empty version 12 data file. In FTB Quests 1605.3.7-build.199, QuestFile.readDataFull marks a differing file version for save. ServerQuestFile.saveNow calls writeDataFull for a pending save. The runner checks that data.snbt advances to version 13. This deliberate trigger is specific to the test. Do not change a production world's format number.

On each boot the runner waits for readiness, lists open receipts through the server console, issues `save-all flush`, sends `stop` and waits for a clean process exit. The second process uses the same files and world. No player joined either boot. The [standalone audit](../../../../tools/forge-1.16.5/installed/audit.py) compares the original and saved chapters by task ID, quest ID, chapter ID, task type and every explicitly supplied task setting. FTB may add defaults and reformat SNBT on the first write. The audit also compares the saved chapter bytes across boots.

## Results

The [first boot](initial.txt) and [fresh JVM](restart.txt) both listed all 15 mod JARs and loaded one chapter group, six chapters and 26 quests. All six chapters changed on the initial migration. [First save](initial) and [second save](restart) matched byte for byte. All 60 object IDs, 28 task type assignments and explicit task settings survived. Both boots reported zero open receipts and acknowledged the save. The one error on each boot came from Minecraft's DimensionGeneratorSettings parsing an empty flat-world preset. Both servers still initialized the world. This test does not validate the terrain preset.

## Reproduce

Build all five Forge 1.16.5 projects from adjacent checkouts against the matching core. Set JAVA8 to the JDK home and SERVER to a Forge server template containing the pinned upstream mods, libraries, the server JARs, an accepted EULA and no world. Choose a fresh output path. Run from the core repository root with Bash.

```sh
tools=tools/forge-1.16.5/installed
work=$(mktemp -d)
python3 -Bu "$tools/run.py" "$SERVER" "$work/check" \
  forge-1.16.5/build/libs/*0.0.1.jar \
  ../Questweft-{Create,Mekanism,AE2,Refined-Storage}/forge-1.16.5/build/libs/*0.0.1.jar
python3 -B "$tools/audit.py" docs/evidence/1.16.5/installed
```

The last command works on the archived files with just this repository. Server deserialization and persistence do not establish gameplay completion, packaged-client rendering, integrated-world behavior, or a rollback guarantee. See the separate [workshop](../workshop/README.md), [two-client installation of One Minute Factory](../one-minute/README.md) and [provider removal matrix](../provider-matrix/README.md) for instrumented checks.

## Candidate rerun

The second installation used the hand-in editor changes and fresh adapter builds against a file-staged core. Each module ran `cleanTest build` offline with the JDK 8 toolchain. The adapters used `-Pcore_version=0.0.1` and `-PquestweftMaven=file:///path/to/stage`. All 152 JUnit tests passed with no skips. The packaged mods matched [these hashes](mods.sha256), included MIT licenses and reported 0.0.1. The same flat-world preset error occurred. The six rewritten chapters on both boots were byte-identical to those in the previous installation at 3fc0d82.

| Module | Tested Forge 1.16.5 sources | Tests |
| --- | --- | ---: |
| Core | [ec553ed](https://github.com/UpperMoon0/Questweft/commit/ec553ed) | 86 |
| Create | [f67982b](https://github.com/UpperMoon0/Questweft-Create/commit/f67982b) | 20 |
| Mekanism | [d51b318](https://github.com/UpperMoon0/Questweft-Mekanism/commit/d51b318) | 18 |
| AE2 | [f2aac02](https://github.com/UpperMoon0/Questweft-AE2/commit/f2aac02) | 16 |
| Refined Storage | [050bacd](https://github.com/UpperMoon0/Questweft-Refined-Storage/commit/050bacd) | 12 |

## Backup restore drill

This run started with the stopped earlier candidate server after the second boot, including the six examples. It used two private copies and left the backup untouched.

1. The [upgrade](rollback/upgrade.txt) replaced only the five Questweft JARs, using the [flat rerun builds](rollback/upgrade-mods.sha256). It loaded all 26 quests, reported zero open payments and completed a forced save and shutdown.
2. The [restore](rollback/restore.txt) began again from the same pre-upgrade backup, with the [earlier binaries](rollback/restore-mods.sha256) and matching configuration. It completed the same checks. Each copy matched the original world, config and defaultconfigs tree digest before boot. The backup remained unchanged. After both shutdowns the six [saved chapters](rollback/chapters.sha256) still matched the earlier candidate byte for byte.

The [runner](../../../../tools/forge-1.16.5/installed/rollback.py) takes two stopped server directories and an unused destination. Run with `JAVA8` pointing to a Java 8 installation and port 25761 available on loopback.

```sh
python3 -Bu tools/forge-1.16.5/installed/rollback.py "$EARLIER/server" "$FLAT/server" "$WORK/drill"
```

This tests restoring a backup. No players joined, and there were no pending payments. It does not demonstrate safe in-place downgrade or preservation of gameplay after the backup point. Stop the server, protect the current state for investigation, then restore the matching world, config, defaultconfigs and mod set together. Check the receipt queue before reopening access.

## Round 3 installed builds

The [regular MIT 0.0.1 JARs](round3/mods.sha256) correspond to core 7195ffb, Create c18f5ec, Mekanism 7f4c14d, AE2 0b85e58 and Refined Storage d4d3121. This includes the shared-port guards and the final SPS filter restriction. Both [initial startup](round3/initial.txt) and [restart](round3/restart.txt) loaded six chapters and 26 quests. The [flat preset](round3/restart-world.txt) survived restart. All 28 tasks matched across both processes, including explicit settings and IDs. The [digest list](round3/saved.sha256) was checked against freshly saved data and the original archive. No instrumented JARs were installed.

```sh
python3 -B tools/forge-1.16.5/installed/audit.py docs/evidence/1.16.5/installed/round3
```

Separate client runs cover [a matching pair without Refined Storage](absent/README.md) and [integrated singleplayer](integrated/README.md). The client runs use the builds recorded in their own manifests.
