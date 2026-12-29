# Forge 1.16.5 proxy permissions, heading fit and menu placement

Core revisions 633b8b1 and d9984a1 were exercised together on Forge 36.2.42, Java 8u514 and FTB Quests 1605.3.7-build.199. The adapters were Create 2568b9f, Mekanism 9bbadb6, AE2 7556f5f and Refined Storage 5fa0de7. See [pins](../editor.md), [instrumented server hashes](mods.sha256), [build results](tests.txt) and [filtered events](events.txt). The regular 0.0.1 JAR excludes fixture classes.

## Authorized proxy and a foreign physical inventory

The dedicated server linked a fixture barrel to WeftB. Its Forge item handler used a separate unlinked barrel as its physical inventory. Only that physical barrel's placement owner changed. The proxy link stayed authorized. The server counted identity resolutions separately from calls to getSlots and getStackInSlot.

| Backing owner | Resolutions | Inventory calls | Native reader tooltip |
| --- | ---: | ---: | --- |
| WeftB | 4,144 | 4,070 | [5 of 10](below-0.png) |
| WeftA | 13 | 0 | [Access blocked](proxy-denied.png) |
| WeftB | 1,120 | 1,100 | [5 of 10 restored](proxy-restored.png) |

The reader kept the quest open through repair. The denial contained the authored objective, timer, remaining time and permission advice only. The last stock value disappeared. No physical coordinates, owner or inventory contents appeared. The server-only test log identifies both fixture blocks to make the ownership check independently auditable. A stale owned target still reports unknown. The live test used placement ownership without FTB Chunks. The unit tests also cover unowned backing, short-circuiting the resolver and replacing a reading with a protocol 4 denial.

## Compact automatic heading

Compare [the original](../author-nine/above-2.png) with [idle](below-2.png) and [active](above-2.png) at 800×480, GUI scale 2, English. The 400-logical-pixel viewport held the entire Mekanism panel from x=97 to 302, including the icon, pin and close control. The heading reads “Mekanism machine active”. The tooltip includes the minimum of one active machine, the basic smelting factory resource, 1,200-tick duration, remaining ticks and measured activity. The [millstone](above-1.png) and [disk](above-4.png) also fit. The fixture checks panel and close-control bounds on 20 captures. FTB caches generated titles, so a fixed 240-pixel budget also applies on wide screens. Custom titles remain under pack author control.

## Menu placement

The first stock task used the actual blank quest-tree context menu. The author client injected pointer motion and screen clicks. [The highlighted stock row](placement.png) was hit at (557, 768). FTB's own callback sent the task. Both the server response and the [saved chapter](first.snbt) match the requested grid origin (0, 0). The other eight tasks used the registered editor and scripted network callbacks. The 166-entry menu placed the stock row at y=-1598 during an earlier 800×480 check. The hit test therefore used an 800×2600 author window at scale 1. Standard-height access to that row and non-origin placement remain unverified.

## Reproduce

Follow the [author fixture instructions](../../../../tools/forge-1.16.5/author/README.md) with a fresh offline world and a 1280×3000 virtual display. To check the exported evidence from the repository root, run

~~~sh
python3 tools/forge-1.16.5/author/audit.py docs/evidence/1.16.5/proxy-layout
~~~
