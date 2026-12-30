# Shared pantry chapter imports

These runs used disposable loopback servers, separate clients and the 22 packaged 0.0.1 JARs in the [build ledger](../../packaged-0.0.1.csv). Each version directory contains runtime hashes, the import record, reproduction details and native editor captures. The tests used deterministic offline profiles. Never expose an offline server to a network.

| Client and server | Source | Chapters | Quests | Editor captures |
|---|---|---:|---:|---:|
| [Forge 1.12.2](1.12.2/README.md) | Legacy folders, combined index | 5 | 7 | 7 |
| [Forge 1.16.5](1.16.5/README.md) | SNBT | 5 | 7 | 7 |
| [Forge 1.20.1](1.20.1/README.md) | SNBT | 5 | 7 | 7 |
| [NeoForge 1.21.1](1.21.1/README.md) | SNBT | 5 | 7 | 7 |
| [NeoForge 26.1.2](26.1.2/README.md) | JSON5 | 2 | 4 | 4 |

The Core chapter has three tasks. Look for 64 bread across team links for 100 ticks, two batches of two iron ingots within 1,200 ticks and a compound requiring both task IDs. The other chapters each contain one task. Create checks millstone speed, Mekanism checks an active machine, and AE2 and Refined Storage each check 64 stored iron ingots. Only Refined Storage accompanies Core on 26.1.2.

The [example hashes](examples.sha256) cover 19 distinct files. Three targets share the same five SNBT files. The legacy server uses a single index containing all five chapter IDs, so individual sample indexes are excluded. Use the [installation guide](../../../examples/README.md) to copy one chapter into a backed-up book. Some versions store titles separately and can display an ID or a blank chapter name. Use the task IDs and settings to identify each example.

## What the editors showed

The Create RPM and Mekanism active-machine screenshots on Forge 1.16.5, Forge 1.20.1 and NeoForge 1.21.1 come from a second pass with the corrected Core JAR. The adapter JARs stayed the same. Core supplies field names when the active language has no task-specific translation. The original import hashes and the updated Core hashes are recorded separately.

| Editor field | Create RPM | Mekanism active machine |
|---|---|---|
| Block ID (optional) | `create:millstone` | Empty, any supported machine |
| Target | 16 RPM | 1 active machine |
| Comparison | At least | At least |

For the compound, the examples use a comma between the two IDs even where the editor suggests spaces. Preserve both IDs when moving the quests. The [Forge 1.16.5 run](1.16.5/README.md) also exercised the actual bread, furnace and compound objectives.

## Updated builds

The second pass used Core `be2f351` with the measurement label fix applied before rebasing. The draft branches continued to change after capture. Use the hashes below to identify the tested binaries. The [rerender manifest](rerender.sha256) is the output of the NsTut-CICD `68533823` read-only JAR validator on the 22-file set with three replacement Core JARs. The clean Gradle builds passed 90 tests for Forge 1.16.5, 64 for Forge 1.20.1 and 58 for NeoForge 1.21.1. The other 19 files were reused. The original Maven consumer results apply to the [original build ledger](../../packaged-0.0.1.csv).

## Verify the record

With all five repositories side by side, run these commands from their parent directory.

```sh
python3 -B Questweft/docs/evidence/pantry/verify.py
python3 -B Questweft/docs/evidence/pantry/check-labels.py
python3 -B Questweft/tools/check-chapters.py
python3 -B Questweft/tools/check-links.py
```

The first check matches the recorded deployment hashes to the build ledger, rehashes the sibling examples and checks the [capture manifest](captures.sha256). It does not launch the game. For a live repeat, follow the version record. The verifier compares the two legacy client records, checks the 1.16.5 completion ledger and runs the [save comparator](compare.py) against the four newer versions. The comparator handles the single-task quests and flat task fields in these examples.

These results cover the named inputs on the pinned builds. They do not establish gameplay completion on every target, coverage of every editor family, compatibility with other packs or a published release.

Pass the directory with the three rebuilt Core JARs as an optional argument to [check-labels.py](check-labels.py) to check packaged English resources and compiled editor references. The screenshot comparisons are visual.
