# Native quest editor and diagnostics on NeoForge 26.1.2

This development fixture uses JDK 25, the matching core source tree, FTB Quests, Refined Storage and the Questweft Refined Storage adapter. It binds a disposable GameTest server to `127.0.0.1:25699`. Each client runs via TCP with a deterministic offline identity. No Microsoft account is involved. These files are outside the release source set.

Use an X display at least 1280 × 800, Python 3 and a directory containing just the two Refined Storage jars described in [the acceptance profile](../../docs/acceptance-26.1.2.md). From this directory, prepare a temporary Gradle project and copy the path printed on its first line to `base`.

```sh
bash prepare.sh
python3 run.py "$base" "$pack" author
python3 run.py "$base" "$pack" observer "$author"
python3 run.py "$base" "$pack" diag
python3 verify.py "$author" "$observer" "$diag"
```

Each invocation prints its new directory first. Set `author`, `observer` and `diag` to those three paths in order. The observer starts a fresh JVM and world with the authored quest configuration and the expected previews. The diagnostic run starts with a separate blank world and connects WeftA, WeftB and WeftA in sequence. Each JVM is limited to one reported CPU and a 2 GiB heap. Keep the temporary project and profiles until the audit passes.

## What drives the screens

The author receives in-game editing permission on this server only. The test moves the Minecraft mouse, right-clicks the chapter through the quest panel, invokes the selected context menu button, uses the native editor and searches the loaded item catalog. It uses FTB widget methods for input and acceptance. FTB's own placement callback chooses the coordinates and submits the request. The observer checks previews and below/above readings on bound physical sources. The saved chapter test does not remove mods.

The diagnostic client holds the FTB quest screen open, moves the pointer over task buttons and checks tooltip lines before requesting native captures. The test sets up faults on the server. The denied example uses an explicit stock identity resolver to model a linked endpoint whose backing barrel belongs to the other team. The unload example temporarily forces the target chunk, releases it and checks for an absent loaded chunk at capture. A broken prerequisite is repaired by granting completion of its predecessor. The furnace uses the vanilla smelting recipe. The grace check changes the stack on the same linked barrel and waits through expiration. These scenarios exercise live server observations and the client display. They do not test a third-party claims mod or OS-level mouse automation.

## Editor evidence

The [server chapter](evidence/0000000000721001.json5) has four distinct coordinates in a previously blank chapter. See the [placement menu](evidence/chapter-menu.png), [missing resource feedback](evidence/missing-provider.png), [stock objective](evidence/objective-0.png), [disk objective](evidence/objective-3.png) and [audited logs](evidence/editor.txt). WeftA used the synchronized registry and FTB search for bread, a barrel and a 1k storage disk. The rejected resource kept its filter, threshold of 33 and duration of 1,200 ticks. WeftB received the same four objective titles on a newly started server, with independent team progress.

| Physical change | Before | After |
| --- | --- | --- |
| Bread against 33 | 32 items | 34 items |
| Loaded barrel | Chest, no matching reading | 1 barrel |
| Online RS network | Disconnected drive | 1 powered network |
| 1k disk against 33% | 0% | 50% |

Progress was zero in each first phase and reached at least 20 ticks in each second phase. The two unavailable sources did not report a measured zero. These are threshold checks over part of the minute. This test does not claim a full 1,200-tick completion.
