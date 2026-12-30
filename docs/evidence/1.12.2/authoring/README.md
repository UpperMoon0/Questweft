# From a blank chapter to five completed holds

[Current checks](../corrections/README.md) cover native block rejection, device-specific zero readings and payment replay across two TCP connections. The earlier run below used the fixture revision recorded there.

[Issue #13](https://github.com/UpperMoon0/Questweft/issues/13) · [Server, client and disk audit](audit.txt) · [Earlier two-scale editor checks](../editor/README.md) · [Driver](../../../../tools/forge-1.12.2/authoring/run.sh)

Minecraft 1.12.2, Forge 14.23.5.2864, MCP stable 39, Zulu 8u514 and Questweft 0.0.1. See the [revision table](../README.md) for all five modules and the [client setup](../editor/README.md) for dependency pins. The audit includes SHA-256 for each server mod. These were three separate server JVMs and three mapped Forge clients, one pair at a time on loopback.

## Sessions

1. The server created an empty Workshop chapter and enabled FTB editing for WeftA, a non-operator. The test driver opened the [chapter](author-blank.png), centered a grid cell and dispatched a right click. It scrolled the [native task menu](author-menu.png), checked the hit and translated row title, clicked, typed values and searched by English display name. It uses the game's mouse and keyboard handlers, with programmatic cursor positioning. FTB handled creation and networking. The server counted decoded inbound MessageCreateTaskAt packets, saved its own SNBT and returned task IDs. The writer checked each returned objective.
2. A second server started from copies of the stopped server's world and config. WeftB on team 32 lacked editing or operator privileges. The server fixture linked real blocks and changed their inputs. The client hovered each saved objective, checked the current reading and zero progress, then verified positive partial progress and finally 100. The independent Python check reads FTB team data after shutdown. The authoring team must remain at zero. The reader must retain all five completions and the chapter must be unchanged.
3. A third instance loaded only the configuration copy in a new world with Refined Storage and Questweft-Refined-Storage absent on both sides. FTB substituted one CustomTask for the unregistered disk task. WeftA typed the missing disk ID in a new core stock filter. The [field message](author-hint-filter.png) and [blocked save](author-missing.png) identify the invalid item. The existing chapter must still have five quests after cancellation, with no creation packet and no changed files. This checks an absent resource and FTB fallback. It does not exercise remapping a world with missing blocks, editing the fallback or re-saving it.

| Search and preview | Below | At or above | Required |
| --- | --- | --- | --- |
| [Bread](author-draft-0.png) | [63](author-watch-0-0.png) | [65](author-watch-0-1.png) | 64 items |
| [Millstone](author-draft-1.png) | [Stopped](author-watch-1-0.png) | [Hand crank](author-watch-1-1.png) | 16 RPM |
| [Crusher](author-draft-2.png) | [Idle](author-watch-2-0.png) | [Active](author-watch-2-1.png) | 1 active |
| [Iron Ingot](author-draft-3.png) | [Empty cell](author-watch-3-0.png) | [192](author-watch-3-1.png) | 128 items |
| [4k Storage Disk](author-draft-4.png) | [Empty drive](author-watch-4-0.png) | [Three disks](author-watch-4-1.png) | 2 disks |

The writer ran at GUI scale 1 and the reader at 2, both at 854 × 480. The driver verified the one-time preview before setting the hold. Enter rejected [−1 ticks](author-hint-duration.png) and [7mB](author-hint-threshold.png). The valid 64-item and 100-tick values survived both errors. [Cancel](author-cancel.png) left the empty chapter untouched. The earlier editor checks cover cancellation while modifying a saved draft. Units are fixed by task type.

## Reproduction

Use disposable copies only. Prepare the [dedicated server](../packbench/README.md#setup) under tools/forge-1.12.2/disposable with the pinned mods, libraries and accepted EULA. Build the five modules and prepare the mapped client with editor/prepare.py and Xvfb as in the linked setup. From tools/forge-1.12.2 run the following, using each printed directory in place of the examples.

```bash
bash compile-fixture.sh diagnostics
bash compile-fixture.sh repairs
bash authoring/run.sh writer
bash authoring/run.sh reader diag-run.writer.XXXXXX
bash authoring/run.sh missing diag-run.writer.XXXXXX
python3 authoring/audit.py diag-run.writer.XXXXXX diag-run.reader.YYYYYY diag-run.missing.ZZZZZZ
```

## Observations and limits

The first menu pilot stopped at a missing threshold in the driver. Native creation nested the fields inside an extra group. The driver now looks up the owning group. The pinned library also positioned oversized menus outside the screen and invoked its callback after restoring cancelled values. Core confines the long quest menu to the screen and suppresses the post-restore callback for measurement drafts.

The mill and crusher reach the inclusive minimum. The crusher picker stores the legacy block ID, so this does not prove metadata-specific exclusion of other machines sharing that ID. FTB publishes the first tick, 20-tick intervals and completion. The live hover reply samples independently, so two numbers in a partial frame can differ. Only the completion and disk checks establish the full hold. The [initial run](initial.txt) at c5b3104 captured [1/100 native progress alongside 85 ticks left](initial-mill.png). The subsequent run adds field hints and checks the cancelled draft's preserved values. No concurrent-client capacity is inferred.

## Final audit at e4759cb

All three sessions passed. Five creation packets produced five distinct server IDs and [six chapter files](00654001/). Every task moved from zero to partial to 100. The disk check found 100 for team 32 and zero for team 31 on each ID. Subscriptions drained after logout. Both cancellation checks recorded zero submissions. The missing provider's resource text could be entered into the draft, but the outer editor refused to save it. The chapter bytes matched on both copies. As a negative control, appending a whitespace line to a separate copy of chapter.snbt caused the audit to reject that copy. The [checksums](checksums.txt) cover the saved chapter and captured frames.
