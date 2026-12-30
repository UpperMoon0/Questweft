# Forge 1.16.5 provider removal and isolated installs

Using the [same completed save](../absence/README.md), we restarted one disposable server seven times. Each boot rewrote the chapter and both team ledgers through normal FTB saves. Their bytes match the original after every shutdown. The two core objectives stayed live throughout. Each unregistered adapter task retained its original settings and maximum under a disabled FTB custom-task representation. The probe decoded that representation and checked the editor response for each team.

| Installed pairs | Live objectives | Inactive objectives |
| --- | ---: | ---: |
| [All at start](present/events.txt) | 9 | 0 |
| [Core alone](core/events.txt) | 2 | 7 |
| [Create and Flywheel](create/events.txt) | 3 | 6 |
| [Mekanism](mekanism/events.txt) | 3 | 6 |
| [AE2](ae2/events.txt) | 4 | 5 |
| [Refined Storage](refined_storage/events.txt) | 5 | 4 |
| [All restored](restored/events.txt) | 9 | 0 |

These dedicated-server runs use a probe build of core based on cc614f4 with the expanded fallback and previously built 0.0.1 adapters. Each folder records the exact mod hashes. KubeJS and Rhino are absent. WeftA had zero progress and WeftB had nine completions. No players connected during the seven boots. This verifies the quest data only. Removing upstream mods can destroy physical blocks, disks and inventories.

Use the [earlier setup](../absence/README.md#recheck) with a fresh output directory. Append `--matrix` to the run.py invocation. From the repository root verify the stored results with

~~~sh
python3 -B tools/forge-1.16.5/absence/matrix.py docs/evidence/1.16.5/provider-matrix
~~~
