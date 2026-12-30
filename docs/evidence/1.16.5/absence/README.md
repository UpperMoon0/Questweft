# #13 · Saving with Refined Storage absent on Forge 1.16.5

**The original build lost three objective definitions.** In core d3b15d7, FTB Quests 1605.3.7-build.199 replaced each unknown RS task with CustomTask. The [absent save](before/absent/000000000071A001.snbt) retained the IDs but wrote only `type: "custom"`. [Restoring both jars](before/restored/events.txt) left WeftB at 1200/1 on those tasks. The ledger survived, but the disk filter, thresholds, duration and other settings did not.

The fix intercepts only the pinned chapter reader's unresolved `questweft_refined_storage:` types. The normal provider gets first choice. An unavailable task retains the original compound and progress maximum, has no submission handler and presents a restore notice via FTB's built-in custom task format. Only chapter saves emit the preserved fields. No new type is registered or offered for creation.

| Fixed run | Loaded objectives and progress | Chapter after normal save |
| --- | --- | --- |
| Both jars present | [Nine measurements](after/present/events.txt) | [Present](after/present/000000000071A001.snbt) |
| Both removed | [Six measurements, three inert tasks](after/absent/events.txt) | [Absent](after/absent/000000000071A001.snbt) |
| Same jars restored | [Nine measurements](after/restored/events.txt) | [Restored](after/restored/000000000071A001.snbt) |

The three RS tasks are disk usage (50%, `refinedstorage:1k_storage_disk`), online and controller. The other six cover stock, infrastructure, Create RPM, Mekanism activity and two AE2 checks. All require 1,200 ticks. Each fixed save matches the original chapter and both team records byte for byte. WeftA retained zero progress and WeftB retained nine completions with the original timestamps.

## Method and limits

Each run started with a fresh copy of the stopped [two-player world](../proxy-layout/README.md) on Forge 36.2.42. Its chapter and ledgers match the earlier export. Three successive dedicated-server boots used the same copy. Between boots the runner moved only Refined Storage 1.9.18 and Questweft Refined Storage 0.0.1 out of the mods directory and back. Each snapshot includes server jar hashes for the mods directory. The instrumented core is disposable.

At tick 40 the probe resolved each original ID through ServerQuestFile and read both teams. It marked the quest file and both teams dirty, called FTB saveNow, then the runner issued `save-all flush` and `stop`. All three file modification times had to advance. The probe never assigned progress or rebuilt definitions. On the fixed absent boot it also decoded each placeholder into a native CustomTask, checked the button was disabled and checked that an editor reply omitted the stored filter, type and threshold.

This exercise tested server persistence with zero and completed progress. No client connected during these boots. Partial timers and crafting orders were not tested. Minecraft [skipped the RS creative controller and disk drive](after/absent/world-warnings.txt) on the disposable copy. Objective preservation does not protect physical blocks or disk contents. Keep a complete backup before changing the pack. If an older build already saved generic tasks, stop the server and recover the matching original quest files and world from backup. Reinstalling the jars alone cannot reconstruct lost settings.

## Recheck

From the repository root run

~~~sh
python3 tools/forge-1.16.5/absence/audit.py docs/evidence/1.16.5/absence
~~~

To repeat the fixed run, use a fresh destination and the stopped 1.16.5 author fixture server with the nine completed objectives, a loopback address, an accepted EULA, both RS jars and the fixture core named `disposable-only.jar`. Use Java 8 for Minecraft. The build script copies this checkout into a temporary project and adds only the save probe there.

~~~sh
work=$(mktemp -d)
fixture=tools/forge-1.16.5/absence
bash "$fixture/build.sh" "$work/build" -Porg.gradle.java.installations.paths="$JAVA8"
python3 "$fixture/run.py" "$server" "$work/build/build/libs/questweft-forge-1.16.5-0.0.1.jar" "$work/after" "$JAVA8/bin/java"
cp -r docs/evidence/1.16.5/absence/before "$work/"
python3 "$fixture/audit.py" "$work"
~~~

## Mekanism Generators as an optional dependency

The existing missing-type fallback covers the entire `questweft_mekanism` namespace. When Mekanism remains installed but Generators is absent, the generator registrar is skipped. Core intercepts unresolved adapter tasks during chapter load and stores the original record. The recovery title now identifies Generators for fission, fusion and turbine objectives. The saved type and authored title are independent of the temporary client title.

The [installed adapter test](https://github.com/UpperMoon0/Questweft-Mekanism/tree/feat/initial-implementation/docs/evidence/1.16.5/generators-removal) exercised 28 optional objectives and two controls. The chapter and owner save matched byte for byte across three independent boots after a native save on each. Only the 28 generator objectives became inert on the middle boot. They resumed as measurement tasks when Generators returned. Use a backup when removing mods. Preserving quest data cannot restore blocks removed by Forge registry remapping.
