# Blank chapter menu on Forge 1.20.1

The [original menu](before-960.png) placed Items in stock at x = −2080 in a 480 × 270 GUI. The [original bounds](before-960.txt) show why the entry could only be clicked with an out-of-window pointer. FTB Library 2001.2.13 laid out 180 entries in a 2880-wide menu. The fix pages the original menu entries in the quest panel. Each entry retains its FTB callback, including the chapter and placement coordinates.

## Reproduction

Use JDK 17, Python 3.11, Xvfb and software OpenGL. Follow the [staging steps](../clients.md) to build the four adapters and set the Bash array `pack` to the integration profile with the staged repository. Run from Questweft in an isolated checkout. The menu test and the other multiplayer profiles share the launch argument files. Keep them separate. Use `LOOPBACK_EULA=true` only after accepting the Minecraft EULA.

```bash
./gradlew -p forge-1.20.1 --max-workers=1 -PmultiplayerTest -PmenuTest "${pack[@]}" \
    -x downloadAssets runGameTestServer runClient
export LIBGL_ALWAYS_SOFTWARE=1 LP_NUM_THREADS=2 ALSOFT_DRIVERS=null
for width in 960 1280
do
    LOOPBACK_EULA=true xvfb-run -a -s '-screen 0 1600x1000x24' \
        python3 tools/forge-1.20.1/menu/run.py --width "$width" || exit 1
done
```

Each run prints its temporary directory under `forge-1.20.1/build/loopback/`. The server listens on 127.0.0.1 port 25678. WeftMenu uses a deterministic offline UUID. The GameTest creates an empty chapter and grants editor permissions in the disposable world. The client opens the book and selects the chapter through FTB. It then passes pointer movement and press/release events to Minecraft’s development `MouseHandler` methods, checking the pointer stays in the window. The harness uses screen keyboard events for text input. This exercises the game’s event handlers without a physical mouse.

The test checks every menu button against the scaled viewport and compares the forward traversal with FTB’s complete registered task list in order. It pages back to Items in stock, clicks it, enters 55 bread for 1200 ticks, cancels and confirms the discard. Both client and server must still have zero quests. The same book and selected chapter must remain open. It then right-clicks again, finds the same entry, accepts 33 bread for 1200 ticks and checks the synchronized quest at the original grid position. The server checks exactly one quest with one task and the expected configuration. The client opens the resulting objective for a screenshot. All screenshots come from Minecraft. The raw run directories also contain the full server and client logs.

This check uses a fresh Xvfb display with an empty clipboard, English labels and GUI scale 2. It covers the blank chapter task picker only. The separate Add Task menu for an existing quest has its own list and may still overflow. No clipboard paste operation, other locale, or resize during editing was tested. The offline client can log an unavailable Yggdrasil public key and a missing window icon when started without optional assets. No account sign-in is used.

## Evidence

Forge 47.4.21 ran with FTB Quests 2001.4.22, FTB Teams 2001.3.2, FTB Library 2001.2.13, Questweft 0.0.1 and all four adapters. The [last page at 960 × 540](last-960.png) shows the Image action following Refined Storage’s last task. Each trace contains the client’s `MENU_` lines and then the server’s `MENU_` lines and GameTest outcome.

```bash
python3 -B tools/forge-1.20.1/menu/audit.py docs/evidence/1.20.1/menu/{960,1280}.txt
```

| Window | Menu pages | Stock entry | Cancel | Saved task | Trace |
| --- | --- | --- | --- | --- | --- |
| 960 × 540 | 10 | [Page 2](placement-960.png) | [Confirmation](confirm-960.png) | [66B7D16FC292C735](objective-960.png) | [960.txt](960.txt) |
| 1280 × 800 | 7 | [Page 1](placement-1280.png) | [Confirmation](confirm-1280.png) | [404716915A16966E](objective-1280.png) | [1280.txt](1280.txt) |

## Search and effective hand-in fields

[Updated 960 × 540 trace](search/960.txt) with 181 registered tasks plus Image. This used a separate disposable checkout on loopback port 25672 and the previously staged adapter versions. The same-frame movement and click used to miss the result. FTB Library 2001.2.13 forwards the event coordinates through updateMouseOver before refreshing its render-time mouse fields. The overlay now uses those event coordinates directly.

The harness opened a blank chapter, traversed all pages, cancelled, checked the chapter was still empty, typed [brea](search/search.png) and clicked the result in the same frame as the pointer move. The server saved a 33-bread, 1200-tick objective and the client [received the same ID](search/objective.png). A test-only list supplied apple, bread and carrot. A second native overlay with a [fixture task title](search/members.png) selected a single ID for the query “Bake bread”. Reopening and accepting a 64-ID list preserved all 1087 characters.

Before mouse traversal the client instantiated both payment config groups. It set the FTB config values for blank, missing, short, malformed and air outputs and verified each preview error. A nonempty picker cleared the error and the applied tag contained bread instead of the typed apple. The payment assertions operate on actual config objects without clicking the item grid. Run the procedure above and pass search/960.txt to the same audit script to verify this capture.

## Recipe-only basins and chemical selectors

With [these staged artifacts](selectors/staged.sha256), the ForgeGradle development client joined the dedicated GameTest using Core classes and mapped adapters. The [960×540 trace](selectors/960.txt) covers 238 tasks plus Image, 28 menu views and 41 mouse clicks. It includes [opening the menu](selectors/menu.png), cancelling to zero quests and [saving the stock objective](selectors/objective.png). The dedicated server confirmed task 34976B2DE2282AEA and the client received that same ID.

Before the mouse traversal, the client instantiated FTB tasks, exercised their native configuration groups, applied values, serialized, deserialized and reopened the fields. Mixing and compacting exposed only recipe selection among the process filters. Both SPS tasks rejected the pellet item and reopened their respective chemical IDs. The [antimatter task settings](selectors/edited-sps.snbt) retain LINKED scope and count 1000. Their SHA-256 is 2a2d7629eac0c6ccd3d8760668f323f7a5c45b63456ea4e6bf2c3978c60c634b. This file contains task settings for the Mekanism fixture. Only the separate stock objective went through mouse submission and server sync.

To reproduce, use the 960-wide invocation above. To audit the captured trace alongside previous runs from the repository root, run the following.

```sh
python3 -B tools/forge-1.20.1/menu/audit.py docs/evidence/1.20.1/menu/{selectors/960,search/960,960,1280}.txt
```
