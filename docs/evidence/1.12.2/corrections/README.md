# Machine filters, zero readings and payment replay

Forge 14.23.5.2864 on Minecraft 1.12.2 with Java 8u514. All Questweft modules use 0.0.1. Build core first and use its local artifact for both changed adapters. They call the new Objective.blockFilter method and require the matching core. See the [module table](../README.md) for source revisions and the [editor setup](../editor/README.md) for mapped dependencies. The dedicated servers use reobfuscated builds. The separate test clients run MCP stable 39 on Xvfb.

## What to reproduce

Follow the [native authoring setup](../authoring/README.md) with all five sibling builds and the pinned disposable server. Use editor/prepare.py after building the adapters. Prepare the [five saved drafts](../editor/README.md) for the repair session. From tools/forge-1.12.2 run the following with a free loopback port 25585. Substitute the directory printed by each run. Use a fresh server directory every time and preserve the stopped writer for the reader.

```bash
bash compile-fixture.sh diagnostics
bash compile-fixture.sh repairs
bash repairs/run.sh
python3 repairs/audit.py diag-run.XXXXXX
bash authoring/run.sh writer
bash authoring/run.sh reader diag-run.writer.XXXXXX
bash authoring/run.sh missing diag-run.writer.XXXXXX
python3 authoring/audit.py diag-run.writer.XXXXXX diag-run.reader.YYYYYY diag-run.missing.ZZZZZZ
```

The first repair client stalled in Forge's splash screen before connecting. A thread dump showed the client parked in SplashProgress.pause. The retry used enabled=false in the disposable clients' config/splash.properties. The pilot supplied no gameplay evidence.

## Expected behavior

* In each machine editor type minecraft:stone and minecraft:chest. Both are registered and the chest has a tile entity. The field must explain which provider is required. Neither Accept nor Escape may submit either draft. Then search by display name and verify that the valid choice, threshold and duration reach the server. The editor check covers native FTBLib inputs and the creation path. It does not claim that FTB rejects arbitrary forged packets.
* Stopped rotation, an idle crusher, no matching ME items and no matching RS disks are valid zero readings. The tooltip should give an action appropriate to each device. The existing offline-network and incomplete-matrix cases must remain distinct. The legacy Mekanism block ID selects a metadata family. Runtime probes still check the exact tile. Third-party energy storage remains eligible for the existing energy checks.
* Send the same three-bread delivery twice through the connected player's chat command. After the first connection closes, wait for the dedicated server to see no players and no subscriptions. Rejoin on a new TCP connection as the same non-operator and replay the original UUID. Check the client responses, command events, settled receipt and independent player and team NBT. Starting from eight bread and zero XP, only five bread, seven XP, three progress units and one shared claim should remain.

## Reconnect and readings

The [repair audit](reconnect.txt) passed all fourteen readings. Server command events recorded the same player and operation three times. Minecraft logged two connections from ports 42480 and 59754 with different entity IDs. Between them, the server recorded zero players and zero subscriptions. The client received two duplicate acknowledgments including one after reconnect. The final receipt was SETTLED with no open entries. After clean shutdown the NBT reader found five bread, seven XP, three units and one team reward ID (6635532). The server stayed up for the entire reconnect. See the [previous separate JVM restart](../repairs/README.md#clean-restart-and-command-replay) for the other recovery boundary.

| Zero reading | Advice in the captured tooltip | Repaired reading |
| --- | --- | --- |
| [Stopped mill](repair-6.png) | Check rotational power and shaft connections | 16 RPM |
| [Idle crusher](repair-8.png) | Check machine power, recipe inputs and output space | 1 active |
| [Empty ME cell](repair-10.png) | Add matching items to ME storage | 192 items |
| [Empty RS drive](repair-12.png) | Install matching disks in a connected drive | 3 disks |

The action lines are suggestions. A zero count alone cannot distinguish an empty network from one containing only different items. The live cases cover ME item stock and RS disk count. RS item stock has a separate unit test. Unavailable readings still use the diagnostic path. FTB notifications overlap some title text in the captured client, but the zero readings and advice are visible.

## Native editor

The [authoring audit](authoring.txt) checks one rejection per incompatible pair, five total creation packets, matching client echoes and the team counters on disk. An invalid string can be entered into the draft. Both ways to save the outer editor stayed blocked. Replacing it with the valid target preserved the other edits.

| Task | Rejected filters | Valid replacement |
| --- | --- | --- |
| Create RPM | [Stone](author-blocked-1-12.png) · [Chest](author-blocked-1-13.png) | Millstone, 16 RPM for 100 ticks |
| Mekanism machine active | [Stone](author-blocked-2-12.png) · [Chest](author-blocked-2-13.png) | Crusher, 1 active for 100 ticks |

The [test counts](builds.txt) include two new tests each in core, Create and Mekanism. Client screenshots are unmodified. The server mod hashes in each audit identify the actual pack.

After the restart WeftB completed all five holds. The saved counters were 100 for team 32 and zero for team 31. Loading a configuration copy in a new world without RS produced one fallback task. Rejecting the missing item and cancelling sent no creation packets. All six chapter files remained byte-identical.
