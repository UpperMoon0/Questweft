# Removing and restoring Refined Storage on Forge 1.20.1

The source is the [seven-goal chapter](../submission/factory_goals.snbt) submitted by WeftA. The fixture copies the entire stopped author server into a new disposable directory. It starts Forge 47.4.21 GameTestServer three times against that copy. The first launch sets a known, incomplete FTB progress value for every task on WeftB's offline UUID. These values are test markers. The [separate observation run](../submission/) measures real progress.

A control run at 22cb9b5 with a logging probe demonstrated [the failure](before-fix.txt). The chapter still loaded, with the five unrelated goals intact. FTB Quests 2001.4.22 saved [two generic custom tasks](before-fix.snbt), losing the RS task types, disk filter, threshold, scope and duration. Its own GameTest passed because this probe only logged the substitution. The launcher's file comparison failed. Restore from backup if a previous save has already stripped the settings.

The core now handles unresolved task IDs from the four Questweft adapter namespaces on the server. The dormant task keeps the authored data for disk, uses FTB's built-in custom task format for clients, and does not submit or poll. Reinstall the provider and adapter and restart before editing the affected tasks. Normal registered task types and unrelated namespaces keep FTB's existing behavior.

## Repeat the check

Complete the author run in [submission](../submission/) using the staged pack and an accepted disposable-world EULA. Keep the Bash variables from that run. Stop the server before copying. From the core checkout run

```bash
"${gradle[@]}" -PmultiplayerTest -PproviderTest "${pack[@]}" -x downloadAssets runGameTestServer
python3 -Bu tools/forge-1.20.1/provider/run.py "$author"
```

The Gradle profile records Forge launch arguments. The Python launcher creates the copy, excludes the two jars only during the middle launch and checks both Forge mod IDs in each JVM. It requires an actual chapter rewrite and compares the entire chapter against the original and the team file against the seed after each shutdown. New author runs assign new task IDs and progress timestamps, so compare files within one run.

To audit the archived records without launching Minecraft run

```bash
python3 -B tools/forge-1.20.1/provider/audit.py docs/evidence/1.20.1/provider
```

## Results

All three [server launches](run.txt) passed. The five non-RS goals remained native measurement tasks with 23 ticks each. Both RS goals retained 17 ticks out of 1,200, stayed incomplete as dormant tasks and returned as native online and disk percentage measurements after restoration. The middle launch also round-tripped each dormant task through an FTB custom task network buffer in the same JVM. No missing-mod desktop connection was tested.

The chapter SHA-256 stayed `d461e7523d9e4eaebf005d83042e1225d6a7a00bf90508b872712183bd365920` and [team progress](team.snbt) stayed `9ee62df2650446c4bcaf5a9b29e3e71f8ed4c754cd87932190a19e57cee72486` across all three rewrites. Forge warned about missing RS registry entries during removal. These comparisons cover the authored chapter and FTB team data only. Keep a full backup before removing mods. Forge can discard modded blocks and items.
