# Questweft for Forge 1.20.1

This standalone target uses JDK 17, Gradle 8.14, ForgeGradle 6.0.54 and official Minecraft mappings. Run from this directory with the parent repository's Gradle wrapper.

```sh
../gradlew build
../gradlew -Pacceptance -x downloadAssets runGameTestServer
```

The normal build runs JUnit and reobfuscates the main artifact. The acceptance run uses a separate source directory, disables JAR output and exercises native FTB Quests tasks against a real barrel.

| Dependency | Pinned release |
|---|---|
| Forge | 47.4.21 |
| Architectury API | 9.2.14 |
| FTB Quests | 2001.4.22 |
| FTB Library | 2001.2.13 |
| FTB Teams | 2001.3.2 |
| FTB Chunks, optional | 2001.3.9 |

The Forge adapter reads block entity capabilities (unsided by default) and monitors stock, fluids, stored energy and infrastructure. Forge 1.20.1 uses FriendlyByteBuf, the single-tag SavedData format, Forge events and the legacy crafting recipe path. Party lookups use FTB Quests 2001's nullable getOrCreateTeamData. Keep the registry names, schema and task fields synchronized with the NeoForge target. The adapters use separate loader binaries.

The single Forge access transformer exposes the nullable pending loot table for read-only checks because this version lacks the newer getter. Inventory probes skip unopened loot containers without generating their contents.

## Acceptance and local integration

The standalone server tests exercise filtered inventory snapshots, pending loot, team isolation, transfer to the original placer's current team and sequential task accounting. The optional storage tests create two real networks per adapter, count linked anchors, check split identities and remove their drives. To run those tests locally, first publish this core using `../gradlew build publishToMavenLocal`. Then run `../gradlew build publishToMavenLocal -PquestweftMaven="file://$HOME/.m2/repository"` in each storage adapter's Forge directory. From this directory run the following command.

```sh
../gradlew -Pacceptance -PstoragePack -PquestweftMaven="file://$HOME/.m2/repository" -x downloadAssets runGameTestServer
```

The additional `-PallIntegrations` option requires both flags above and the Create and Mekanism adapter binaries in the same Maven repository. It adds tests for a creative motor at 16 RPM and an empty energy cube. The acceptance profile disables jar creation to keep fixtures out of runtime mods.

## Repeated server tests

Run the same acceptance profile twice to verify persisted FTB team data. The core, storage and complete packs each use a separate test directory under `build/run-gameTestServer-*`. The full profile uses `-Pacceptance -PstoragePack -PallIntegrations runGameTestServer`. It expects eight required tests. With local publications, also pass `-PquestweftMaven="file://$HOME/.m2/repository"`. The full profile needs all four integration artifacts. The second run reads the prior SNBT snapshot before writing a new one.

See the [pack guide](../docs/pack-guide.md) for sided storage, grace periods and migration. See [contracts](../docs/contracts.md) for processing windows, repeatable orders and compound milestones.

See [resource contracts](../docs/resources.md) for furnace credit and provider-dependent tasks.
