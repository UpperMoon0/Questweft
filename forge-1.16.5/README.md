# Questweft for Forge 1.16.5

This target uses Forge 36.2.42, FTB Quests 1605.3.7-build.199, FTB Library 1605.3.5-build.724, FTB Teams 1605.3.0-build.157, Architectury Forge 1.32.68 and Item Filters 1605.2.5-build.9. Install them on the client and server. FTB Chunks 1605.3.4-build.220 is optional.

Use the [scope guide](../docs/scopes.md). Craft the Quest Linker with a compass, **iron ingot** and redstone dust. Vanilla copper was introduced in a later release. Operators must load the chunk to release a link with the coordinate command.

The native task editor uses FTB Quests' legacy configuration callbacks. Filter and scope fields are saved in NBT. The item task reads the selected Forge capability (unsided by default) or the local slots of a chest half. The other measurements read stored millibuckets, FE or loaded infrastructure. Claims use the server's FTB Chunks team data. A counter accepts completed operations from registered providers.

## Build

Run the parent Gradle 8.14 wrapper from this directory with a current Gradle JVM and a Java 8 toolchain installed. ForgeGradle 6.0.54 uses official mappings. Run `../gradlew build publishToMavenLocal` for a local development artifact. Use only the reobfuscated mod JAR in the mods directory.

This target is experimental. Validate the editor, claim handling, linker, server restart and integration compatibility on a disposable world before deployment.

The development client reached the title screen under Mesa llvmpipe with Questweft alone and again with all four adapters, all four upstream mods, Flywheel and FTB Chunks. The test used mapped development classes. FTB Library mixins require the SRG-to-MCP remapping file configured in each build. Title screen startup does not exercise machine behavior.

## Recurring orders

The pinned FTB version has no standard repeat flag. To renew a paid order, put one processing task in its own quest and enable **Renew after team payout**. Give it one or more team rewards. Each reward must have been claimed before the next matching operation starts a fresh order. See the [contract guide](../docs/contracts.md) for thresholds, rolling windows and limitations.

![A reloaded order with three batches of 32 operations in a 1200-tick window and team payout renewal enabled](../docs/order-1.16.5.png)

See the [pack guide](../docs/pack-guide.md) for sided storage, grace periods and migration. See [contracts](../docs/contracts.md) for processing windows, repeatable orders and compound milestones.

See [resource contracts](../docs/resources.md) for furnace credit and provider-dependent tasks.
