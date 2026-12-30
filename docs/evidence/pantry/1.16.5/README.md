# Forge 1.16.5 workshop import

## Reproduction

Use a disposable Minecraft 1.16.5 instance with Forge 36.2.42 and Temurin 8u514. Check the [15 mod hashes](mods.sha256) on both sides. This run used the five packaged Questweft 0.0.1 JARs with FTB Quests 1605.3.7-build.199. It used the regular Forge launcher on both sides without a test mod.

1. Copy the five [original chapters](chapters.sha256) from the matching repositories to the server's `config/ftbquests/quests/chapters/`. These are the root `examples/snbt` workshops. Keep the filenames unchanged.
2. In this empty disposable instance only, set `config/ftbquests/quests/data.snbt` to `{version: 12}` so FTB rewrites the book using format 13. Never downgrade an existing quest file. Use the [flat world tool](../../../../tools/forge-1.16.5/flat.py) to seed a new world with 1048576.
3. Bind the offline test server exclusively to `127.0.0.1:25816`. Disable RCON, query, structures and the Nether. Use peaceful difficulty, view distance 3 and spawn protection 0. Start Forge with `nogui` and a 1900 MiB heap.
4. Join locally as WeftA using the same mods. Run the [setup commands](setup.txt) from the server console. These grant operator and editing rights in the disposable world, place two barrels with 32 bread each and link both barrels and both empty furnaces to the player's team.
5. Leave the bread in place for at least 100 ticks. Run the first two [cooking commands](cook.txt) to load iron ore and coal. Apply the [timing correction](repair.txt) to the console-loaded furnaces and wait for both to finish two smelts each before querying the slots and flushing the save. The expected result is four ingots within 1,200 ticks, with both pantry and smelting prerequisites credited.

## Checking the saved chapters

The [server log extract](server.txt) shows one chapter group, five chapters, seven quests and zero reward tables. The [book](data.snbt) advanced to version 13. FTB normalized the chapter order to start at zero and filled in defaults. The [saved chapters](saved) retained all seven task types, parent IDs, task IDs and explicitly specified task settings. To check the files from the parent of the five adjacent repositories, run the following with Python 3.

```sh
record=Questweft/docs/evidence/pantry/1.16.5
sha256sum -c "$record/chapters.sha256"
python3 -B - <<'PY'
from pathlib import Path
import sys
sys.path.insert(0, 'Questweft/tools/forge-1.16.5/absence')
from audit import snbt

def index(file):
    chapter = snbt(file)
    return {t['id']: (chapter['id'], q['id'], t)
            for q in chapter['quests'] for t in q['tasks']}

count = 0
base = Path('Questweft/docs/evidence/pantry/1.16.5')
for line in (base/'chapters.sha256').read_text().splitlines():
    original = Path(line.split()[1])
    expected = index(original)
    actual = index(base/'saved'/original.name)
    assert expected.keys() == actual.keys()
    for key, (chapter, quest, task) in expected.items():
        assert actual[key][:2] == (chapter, quest)
        assert task.items() <= actual[key][2].items()
        count += 1
assert count == 7
print('PASS', count)
PY
```

## Client and team results

The [offline client](client.txt) joined the dedicated server as WeftA using the five packaged mods and their ten dependencies. The test used software OpenGL on a 1280 × 800 virtual display with a 1200 × 720 game window at GUI scale 2. The offline profile lacked the external asset index and logged authentication and icon errors. The server logged an empty flat preset diagnostic despite the seeded world. It completed startup and accepted the player.

The first console insertion left the furnaces with a zero total cook time. The [server log](server.txt) shows the unprocessed ore. The correction resets the cooking counters to a 200-tick total and provides a 1,600-tick burn. Neither command supplies a finished item. Both output slots reached two iron ingots. The [FTB team file](team.snbt) recorded 100 for bread, 4 for ingots and 2 for the compound task. The [chapter view](chapters.png) shows three check marks. This is a test of game measurements with console-placed machines. It does not cover survival placement, manual linking or completing the integration objectives.

Open the Quest Book in editing mode. The sidebar lists the five chapters as Unnamed. Follow the original chapter order below. Open the quest, right-click the task icon, select Edit and use the red close button to leave without changing the quest.

| Chapter | Editor | Check |
| --- | --- | --- |
| Core | [Pantry](stock.png) | All team links, total, bread, at least 64, 100 ticks, zero grace |
| Core | [Smelting](smelt.png) | Iron ingot, 2 batches of 2, 1,200 ticks |
| Core | [Compound](compound.png) | Both prerequisites required. Use the [saved book](saved/6110000000000000.snbt) for the complete member IDs. |
| Create | [Millstone](create-editor.png) | Highest reading, at least 16 RPM for 100 ticks |
| Mekanism | [Machine active](mek-editor.png) | Highest reading, blank filter, at least one active machine for 100 ticks |
| AE2 | [Quest panel](ae2-panel.png) and [editor](ae2-editor.png) | Total iron stock of at least 64 for 100 ticks |
| Refined Storage | [Quest panel](rs-panel.png) and [editor](rs-editor.png) | Same stock target on the RS task. The panel reports no reading without a network. |

The stock editors share the same fields. The quest panels identify the two providers. While navigating the smelting context menu after completion, the test toggled renewal. The capture shows the original false value after correction. All five saved chapter files matched the first FTB rewrites byte for byte.

## Editor verification after restart

For the Create and Mekanism captures, stop both processes and replace only the Core JAR on each side with the [updated Core build](updated-core.sha256). Keep the five saved chapters, world and four adapters unchanged. Start the server and client again and reopen both tasks. This run used a 1,650 MiB server heap and a 2,450 MiB client heap. The client used default and mod resources.

The [restart log and hashes](restart.txt) show five chapters loaded again, 20 objects synchronized to WeftA and identical chapter bytes after saving. The corrected screens show **Block ID (optional)**, **Target** and **Comparison**. The Mekanism preview still truncates its last word at this window size. The separate duration field shows 100 ticks. The other five editor captures and the gameplay ledger come from the original run.
