# Forge 1.16.5 task menus

Right-click an empty spot on the quest grid in edit mode, or open a quest and click Add Task. Scroll over the list with the wheel or click the narrow track on the right to jump. Click a row to open its normal editor. Click outside to dismiss the list.

## What the pinned FTB client does

Inspection of FTB Library 1605.3.5-build.724 and FTB Quests 1605.3.7-build.199 with `javap -p -c` found the following behavior.

* QuestScreen search finds existing content. Neither QuestPanel.mousePressed nor AddTaskButton.onClicked offers task-type search. Each constructs a list of registered task types. The placement menu also includes Image.
* ContextMenu.alignWidgets sizes the menu to its entire vertical layout. BaseScreen.openContextMenu moves that rectangle to fit, which can put its top above the screen. Panel.mouseScrolled already supports clipping and scrolling when content exceeds the viewport. The full-height menu never meets that condition.
* The client hooks only these two task-list openings. An overflowing plain ContextMenu uses a bounded FTB ContextMenu with the original item objects, order, icons and callbacks. The content height includes both three-pixel layout insets. The wheel moves three rows per notch. The track accepts clicks and the menu consumes clicks between rows. Rebuilding the book clears a detached adapted menu.
* Short menus and custom subclasses pass through. The hooks are optional if the invocation sites change. Other context menus, the task registry, network messages and server permissions are unchanged.

## Dedicated server and client

Both runs use Forge 36.2.42, all four adapters, GUI scale 2, a fresh chapter and a non-operator with FTB editing permission. Each export includes the server mod hashes, filtered events, chapter snapshots and eight Minecraft screenshots. The author fixture sends pointer movement through Minecraft and clicks and wheel input through the active screen. FTB performs hit testing. Draft fields are scripted. These are automated game runs.

| Check | 800×480 | 1440×900 |
| --- | --- | --- |
| Blank grid menu, 166 rows | [First](small/menu-first.png) · [Last](small/menu-last.png) | [First](desktop/menu-first.png) · [Last](desktop/menu-last.png) |
| Items in stock | [Selection](small/placement.png) | [Selection](desktop/placement.png) |
| Cancel before placement | [Control](small/cancel-action.png) · [Empty tree](small/cancelled.png) · [Server](small/cancelled.snbt) | [Control](desktop/cancel-action.png) · [Empty tree](desktop/cancelled.png) · [Server](desktop/cancelled.snbt) |
| Accept and synchronize | [Draft](small/draft.png) · [Placed quest](small/saved.png) · [Server](small/first.snbt) | [Draft](desktop/draft.png) · [Placed quest](desktop/saved.png) · [Server](desktop/first.snbt) |
| Existing quest, 165 rows | [Last](small/add-task.png) · [Events](small/events.txt) | [Last](desktop/add-task.png) · [Events](desktop/events.txt) |

For each menu the probe matches every registered task title once, including all 15 non-Questweft tasks. The author scrolls down to Image, back to Item, and selects Items in stock twice. Cancel leaves the server chapter empty. Accept saves 10 bread for 1,200 consecutive ticks at grid (2, 1.5). The probe compares the clicked grid coordinates with the synchronized quest and the audit checks the saved coordinates and IDs. In Add Task the wheel reaches AE2 · Busy crafting CPUs, a track click returns to the top and an outside click dismisses the menu. The remaining eight tasks use scripted creation callbacks.

These menu runs end after server save and shutdown. See the [earlier reader run](../proxy-layout/README.md) for restart and sustained progress. Live resizing, third-party replacement menus and individual selection of every task type were outside this check.

## Recheck

Follow the [fixture instructions](../../../../tools/forge-1.16.5/author/README.md#task-menu-regression) for fresh runs. To verify the captured results from the repository root run

~~~sh
for size in small desktop; do
  python3 tools/forge-1.16.5/author/menu_audit.py docs/evidence/1.16.5/task-menu/"$size"
done
~~~
