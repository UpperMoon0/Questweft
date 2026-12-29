# Nine objectives from a blank FTB chapter

The author and reader used different deterministic offline accounts and different teams. Both were non-operators. The [native creation fixture](../../../../tools/forge-1.16.5/author/README.md) ran on Forge 36.2.42 with Java 8u514, English, software rendering and an 800×480 client at GUI scale 2. The production source matched Questweft 3a313fe. The packaged adapters were Create 2568b9f, Mekanism 9bbadb6, AE2 7556f5f and Refined Storage 5fa0de7. See [binary hashes](mods.sha256) and [dependencies, GUI scales and field errors](../editor.md).

## Author and persistence

* The [cancelled chapter](cancelled.snbt) was saved before any successful callback. It contains zero quests. WeftA received FTB edit permission. The editor rejected a numeric field containing “33 RPM”, an incomplete duration and an incompatible target for each task. The absent resource `absent_provider:bread` produced “Target unavailable. Check the provider and selected resource.” Linked scope, 10 items and 1,200 ticks survived. A completely removed task type has no registered editor.
* WeftA chose the item or block by display name where applicable. Network and controller flags have no resource picker. Each save callback sent the real FTB creation request. The client reopened the returned task configuration and compared the preview, title, resource, comparison, duration, scope and aggregation. The [events](events.txt) include the assigned quest and task IDs and the server's saved terms.
* The author and server exited. A display failure interrupted the first reader startup before login. The server stopped and the reader stage ran again on a copy of the stopped world and config with a fresh virtual display. The [first chapter](first.snbt) and [final chapter](restart.snbt) matched byte for byte. WeftB sent an unauthorized tenth creation request followed by an ordered command on the same connection. The server checked all nine tasks after denial and again after completion.

## What the reader saw

Each cell links to a native tooltip capture. The progress column records the FTB value at the second hover callback. FTB publishes periodically. The remaining time is a separate observation. All objectives used linked totals, minimum comparison, zero grace and a 1,200-tick hold.

| Objective | Initial state | During sustained progress | FTB ticks |
| --- | --- | --- | ---: |
| Bread | [5 of 10](below-0.png) | [12 of 10](above-0.png) | 20 |
| Millstone | [16 of 32 RPM](below-1.png) | [64 of 32 RPM](above-1.png) | 20 |
| Smelting factory | [0 active](below-2.png) | [1 active](above-2.png) | 40 |
| AE2 controller | [0 on powered network](below-3.png) | [1 online](above-3.png) | 40 |
| RS 1k disk | [0 of 50%](below-4.png) | [75%, 750 items stored](above-4.png) | 40 |
| Barrel infrastructure | [Chest, no reading](below-5.png) | [1 barrel](above-5.png) | 100 |
| AE2 network | [Unavailable](below-6.png) | [1 network](above-6.png) | 80 |
| RS network | [Unavailable](below-7.png) | [1 network](above-7.png) | 120 |
| RS controller | [Unavailable](below-8.png) | [1 controller](above-8.png) | 120 |

WeftB first checked the missing barrel and three offline conditions. Replacing the chest link and supplying the grids started those four timers. The other five still had no progress until the fixture raised their readings. Binary goals meet the target at one. No task progress was injected. The fixture uses the registered screens, synthetic widget input and fixed quest coordinates. Physical menu navigation and mouse placement were bypassed.

## Visual review and limits

All 18 tooltips fit. The values, warnings, grace and remaining ticks match the callback records. The underlying FTB dialog clips the long Mekanism and RS disk headings and side controls. The millstone dialog partially clips its icon and close control. In [the active factory capture](above-2.png), the native clock shows 0:01 and 1%. The event records 0:02 and 3%. Both show 1,164 ticks left and one active machine. The framebuffer and callback can sample different FTB progress updates. Treat the PNG as the visible frame.

## Shutdown audit

[WeftB's ledger](825aeb94-1e3d-361c-9365-6e51a5ac3ebb.snbt) persisted 1,200 for each of the nine server-assigned task IDs. [WeftA's ledger](7bbdb0b1-1967-335b-be5d-3c1a10fe3328.snbt) remained empty. Seven timers finished 1,200 ticks after the corresponding change, the AE2 controller took 1,201 ticks and AE2 online took 1,232. The server checked for premature completion and cross-team credit each tick. The event log samples progress every 20 ticks and on completion.

~~~sh
python3 tools/forge-1.16.5/author/audit.py docs/evidence/1.16.5/author-nine
~~~
