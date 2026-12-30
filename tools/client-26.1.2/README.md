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

The author receives in-game editing permission on this server only. The test right-clicks the chapter through the quest panel and checks that each menu button fits on screen. It moves the Minecraft pointer over the selected row and dispatches a left click through the context menu. It then uses the native editor and searches the loaded item catalog. It uses FTB widget methods for input and acceptance. FTB's own placement callback chooses the coordinates and submits the request. The observer checks previews and below/above readings on bound physical sources. The saved chapter test does not remove mods.

The diagnostic client holds the FTB quest screen open, moves the pointer over task buttons and checks tooltip lines before requesting native captures. The test sets up faults on the server. The denied example uses an explicit stock identity resolver to model a linked endpoint whose backing barrel belongs to the other team. The unload example temporarily forces the target chunk, releases it and checks for an absent loaded chunk at capture. A broken prerequisite is repaired by granting completion of its predecessor. The furnace uses the vanilla smelting recipe. The grace check changes the stack on the same linked barrel and waits through expiration. These scenarios exercise live server observations and the client display. They do not test a third-party claims mod or OS-level mouse automation.

## Editor evidence

### Task menu navigation

The [provider menu](evidence/provider-menu.png) groups the original FTB actions in pages of up to twelve rows, with the image action on the chapter menu. The author selects [Items in stock](evidence/stock-page.png) on page one and [Loaded infrastructure](evidence/infrastructure-page.png) on page two. The two Refined Storage selections also span two pages. The test constructs FTB’s Add Task button for the first created quest and invokes its click handler. It then uses the cursor to check FTB Quests → Next Page → Previous Page → Back without creating another task. The read-only placeholder must stay hidden on every inspected page.

These screenshots show the pages before moving to the target row. The [menu audit](evidence/menu.txt) records fourteen pointer selections, four server placements and the second player’s readings from a new world using the [saved quests](evidence/menu-chapter.json5). The audit calls the provider screenshot `chapter-menu.png`, its original filename. This run used loopback port 25703. Run `python3 verify.py "$author" "$observer"` to audit just the editor profiles. The client used 1280 × 800 at GUI scale 2 and English labels. This checks the pinned pack and window size. Other languages, scales and third-party menu extensions can change the space required.

### Earlier editor run

The [server chapter](evidence/0000000000721001.json5) has four distinct coordinates in a previously blank chapter. See the [original placement menu](evidence/chapter-menu.png), [missing resource feedback](evidence/missing-provider.png), [stock objective](evidence/objective-0.png), [disk objective](evidence/objective-3.png) and [audited logs](evidence/editor.txt). WeftA used the synchronized registry and FTB search for bread, a barrel and a 1k storage disk. The rejected resource kept its filter, threshold of 33 and duration of 1,200 ticks. WeftB received the same four objective titles on a newly started server, with independent team progress.

| Physical change | Before | After |
| --- | --- | --- |
| Bread against 33 | 32 items | 34 items |
| Loaded barrel | Chest, no matching reading | 1 barrel |
| Online RS network | Disconnected drive | 1 powered network |
| 1k disk against 33% | 0% | 50% |

Progress was zero in each first phase and reached at least 20 ticks in each second phase. The two unavailable sources did not report a measured zero. These are threshold checks over part of the minute. This test does not claim a full 1,200-tick completion.

## Player diagnostics

WeftA saw [zero stock](evidence/zero.png) before losing access to the backing barrel. While the endpoint advertised 59 bread, the [denial](evidence/private.png) disclosed no quantity. [Restoring the link](evidence/recovered.png) produced eight. A remote barrel read nine before the fixture released the chunk ticket and nine after it returned. During [unload](evidence/unloaded.png) the server confirmed the target chunk was still absent after the screenshot.

An RS drive changed from [online](evidence/network.png) to [unavailable](evidence/offline.png) when its creative controller was removed. [Replacing the controller](evidence/repaired.png) returned the count to one. The dependency case showed prerequisite advice before granting the predecessor, then the current quantity. For a real [furnace](evidence/smelt.png), the rolling line changed from zero to one of two items over 600 ticks. The sustained requirement still had all 200 ticks remaining. FTB's separate progress header displayed `0:00 / 201`, combining formatted time and the underlying progress maximum.

The [23-step capture audit](evidence/diagnostics.txt) includes each native screenshot hash. A second non-operator, WeftB, saw a missing link and then its own three items. Reconnecting WeftA saw eight and then twelve. On a drop to two items, the [grace period](evidence/grace.png) preserved published progress at 60 ticks before expiry reset it to zero. Raising stock to seven restarted progress. Switching to spectator mode stopped server replies. The [expired reading](evidence/stale.png) gave way to a waiting message without a quantity, then survival mode produced a [fresh reading of thirteen](evidence/fresh.png). Selected full-size PNGs are included. Reproduction creates the remaining images locally.
