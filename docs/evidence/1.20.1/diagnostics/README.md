# Non-operator quest tooltips on Forge 1.20.1

Follow the [editor and diagnostics steps](../clients.md). The full pack used core aa24dd3 and the four updated adapters in the [build notes](../README.md). The fresh server read the stock NBT written by the previous editor process. The new client compared the synchronized title with the saved text. It opened the quest and hovered the native FTB task button at 960 × 540, GUI scale 2. The [run extract](run.txt) includes the accepted text for every capture. WeftA was a non-operator. The rival was a separate FTB TeamData record with no connected client during this check. The two connected clients were tested [separately](../multiplayer.txt).

| Server action | First view | Next view |
| --- | --- | --- |
| Complete the prerequisite | [Blocked](diagnostic-0.png) | [Link missing](diagnostic-1.png) |
| Bind an empty barrel, then add five bread | [Measured zero](diagnostic-2.png) | [Five of 33](diagnostic-3.png) |
| Change ownership and restore it | [Denied](diagnostic-4.png) | [Authorized](diagnostic-5.png) |
| Target an unloaded chunk, then restore the loaded barrel | [Unloaded](diagnostic-6.png) | [36 of 33](diagnostic-7.png) |
| Drop to two items and recover before grace expires | [97 grace ticks left](diagnostic-8.png) | [Progress resumes](diagnostic-9.png) |
| Power the Refined Storage crafter | [Offline](diagnostic-10.png) | [Online](diagnostic-11.png) |
| Replace the missing induction casing | [Broken structure](diagnostic-12.png) | [Formed](diagnostic-13.png) |

The grace sequence reported 1,192 then 1,184 then 1,178 ticks left. The remaining grace dropped from 100 to 97 and returned to 100. The client rejected stale failure text alongside repaired readings. The server checked the distant chunk stayed unloaded, the rival had no progress and the brief shortage preserved the streak.

The [authorized proxy regression](proxy/README.md) separately checks a foreign physical inventory behind an authorized endpoint.
