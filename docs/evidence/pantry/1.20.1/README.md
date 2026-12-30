# Forge 1.20.1 pantry import

FTB Quests loaded the five shared chapters and seven quests on a disposable Forge 47.4.21 server. An offline operator opened each task in the native editor on a matching production client. The [console extracts and hashes](verification.txt) identify the exact server and client mods, input chapters, saved chapters and F2 captures. This checks import, synchronization and field values. It does not exercise gameplay completion or submission of new settings.

## What the editor showed

| Task | Observed values | FTB save |
|---|---|---|
| [Items in stock](pantry.png) | At least 64 bread across all team links, total, 100 consecutive ticks, zero grace | [Core](saved/6110000000000000.snbt) |
| [Items manufactured](smelting.png) | All team links, two batches of two iron ingots in 1,200 ticks, no recipe or input restriction | [Core](saved/6110000000000000.snbt) |
| [Compound objective](compound.png) | Two required completions, task IDs `6110000000000011` and `6110000000000012` | [Core](saved/6110000000000000.snbt) |
| [Create](create.png) | Highest linked millstone speed at least 16 RPM | [Create](saved/6120000000000000.snbt) |
| [Mekanism](mekanism.png) | Highest linked machine activity at least one, no block filter | [Mekanism](saved/6130000000000000.snbt) |
| [AE2](ae2.png) | Total linked stock of at least 64 iron ingots | [AE2](saved/6140000000000000.snbt) |
| [Refined Storage](rs.png) | Total linked stock of at least 64 iron ingots | [Refined Storage](saved/6150000000000000.snbt) |

All four adapter tasks showed 100 consecutive ticks and zero grace. The compound editor describes space-separated IDs. It preserved the comma-separated pair from the example. At GUI scale 2 on a 1200 × 720 window the Create and Refined Storage headers clip the final task suffix. The settings are readable.

The Create and Mekanism captures come from a separate retest with updated Core on both sides. The original import exposed untranslated labels in these two editors. After reopening the saved world with the same adapter JARs and the updated Core, both forms showed **Block ID (optional)**, **Target** and **Comparison**. The values matched the original import. The other five captures come from the original run. The [verification record](verification.txt) distinguishes the two Core builds, including additional changes in the newer JAR.

## Reproduction and limits

1. Install the listed JARs with Java 17 and Forge 47.4.21 in an isolated server and client. No separate MixinExtras JAR was installed. Both logs report MixinExtras 0.4.1. The server used a disposable flat world, loopback only on port 25820, with offline operator WeftA.
2. Start the server once, stop it and back up the world and configuration. Install the [Core chapter](../../../../examples/snbt/6110000000000000.snbt) in `config/ftbquests/quests/chapters/`. The first import reported one chapter and three quests. A temporary check with the separate Factory goals chapter accounts for the intermediate two chapters and ten quests in the log.
3. Remove that extra chapter if present. Add the four adapter files from each repository's `examples/snbt/` directory. This run used `ftbquests reload` on the disposable server before login. For a live pack, stop the server before changing files and restart after installing them. The five examples alone yielded five chapters and seven quests. The client read 8,193 bytes and 20 objects.
4. Enable editing for the operator, unlock quests and open each quest. For example, run `execute as WeftA run ftbquests open_book 6110000000000001` at the console. Right-click the task icon, select **Edit**, move the pointer off the form and press F2. Exit without changing the values. Save and stop the server.

The [saved files](saved) use FTB's formatting, zero-based chapter order and explicit defaults. All chapter, quest and task IDs and all supplied task settings matched the examples. A fresh server process loaded the same five chapters and seven quests from this configuration. Each saved file had the same SHA-256 before and after the restart.

The offline client used Xvfb and software OpenGL with packaged assets. External asset, authentication and version-check warnings occurred. Two early connection attempts timed out under CPU contention before the successful loopback login. Extra blank console lines triggered command syntax warnings during the first editor session.
