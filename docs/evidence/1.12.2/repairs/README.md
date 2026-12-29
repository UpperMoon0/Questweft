# Live editor objectives and repairs on Forge 1.12.2

[Current checks](../corrections/README.md) cover native block rejection, device-specific zero readings and payment replay across two TCP connections. The earlier run below used the fixture revision recorded there.

[Native authoring follow-up](../authoring/README.md) starts with an empty chapter and uses the FTB network save path.

[Audit and input hashes](audit.txt) · [Server fixture](../../../../tools/forge-1.12.2/repairs/RepairServer.java) · [Editor](../editor/README.md) · [Two-team diagnostics](../diagnostics/README.md)

A new dedicated server imported the five objectives accepted by the mapped editor client. A separate Forge process joined over loopback as WeftA, a non-operator in team 31. On each test tick it compared all five objective NBT records received from the server to the saved drafts, hovered the corresponding native task button and checked the tooltip. Each below-target or unavailable state required zero progress. Each working state required positive progress. The panel stayed open throughout.

| Objective | Initial | After the server change |
| --- | --- | --- |
| Stock ≥ 64 | [63 bread](repair-0.png) | [65 bread](repair-1.png) |
| Storage network | [Isolated RS storage block](repair-2.png) | [Creative controller attached](repair-3.png) |
| Induction matrix | [Single casing](repair-4.png) | [Formed 4 × 3 × 3 matrix with cell, provider and ports](repair-5.png) |
| Millstone ≥ 16 RPM | [Stopped](repair-6.png) | [Hand crank at 16 RPM](repair-7.png) |
| Crusher active | [Idle](repair-8.png) | [Powered and crushing cobblestone](repair-9.png) |
| AE2 ≥ 128 iron ingots | [Empty 1k cell](repair-10.png) | [192 iron ingots](repair-11.png) |
| RS ≥ 2 matching disks | [Empty drive](repair-12.png) | [Three 4k disks](repair-13.png) |

The server also dispatched the registered command `questweft deliver 3 11330000-0000-4000-8000-000000000001` twice as the connected player. A shared automatic XP reward ran during the first command. Eight bread and zero XP became five bread and seven XP, with three units of durable progress, one claimed reward and no open receipts. Python read the player and team saves after shutdown. The driver checked idle subscriptions after client exit.

This checks actual game progress starting and the data path from server to client. The authoring step uses a local editor callback. It does not send the operator's save packet or wait for the entire 1,200-tick hold. No external claim plugin participated.

## Repeat

Use the same pins and isolated server layout as the [editor](../editor/README.md), [hand-in](../hand-in-results.md) and [pack benchmark](../packbench/README.md). The adapter revisions used here were Create c04514f, Mekanism c506517, AE2 8d708ea and Refined Storage 6f63c27. Use the core revision introducing this document. The audit records the actual production hashes. Keep the mapped editor mods and five NBT files after the editor check. With Java 8, DISPLAY and the cached dependencies available, run from tools/forge-1.12.2 and use the printed folder for the last step.

```sh
(cd ../../forge-1.12.2 && bash gradlew --offline --no-daemon --max-workers=1 build)
bash compile-fixture.sh diagnostics
bash compile-fixture.sh repairs
bash repairs/run.sh
python3 repairs/audit.py diag-run.XXXXXX
```

## Clean restart and command replay

After stopping the original server, a second dedicated process opened a copy of its config and world with the five updated production JARs listed in the [build index](../README.md). FTB loaded one chapter, two quests, eight tasks and one reward. The returning client checked the same five editor records and [reported three installed disks](reopened-13.png) with progress 40/1,200. The server rejected the non-operator's receipt command, then executed the original delivery command with the same UUID. The receipt stayed SETTLED. [Independent disk results](reopen.txt) confirmed the same five bread, seven XP, three credited units and one reward. All subscriptions drained again. This run checks the persisted disk installation and newly active hold. It does not assume the timer accrues while the server is stopped.

Use the first completed run's path for REOPEN_FROM. The script prints a new directory and leaves the original untouched.

```sh
REOPEN_FROM=diag-run.XXXXXX bash repairs/run.sh
python3 repairs/audit.py diag-run.YYYYYY
```
