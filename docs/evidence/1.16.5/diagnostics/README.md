# Forge 1.16.5 live diagnostics for #14

The integrated client captured 16 native FTB task tooltips and reached `DIAG_PASS`. The [audit](audit.txt) lists the tooltip text and PNG SHA-256 hashes. The [filtered run log](run.txt) shows the server steps, client observations and Gradle result. The [fixture](../../../../tools/forge-1.16.5/diagnostics/README.md) kept each task open through its repairs.

| Exercise | Observed sequence |
| --- | --- |
| Prerequisite and stock | [Prerequisite blocked](diagnostic-0.png) → [missing link](diagnostic-1.png) → [empty barrel](diagnostic-2.png) → [5 bread](diagnostic-3.png) |
| Placement ownership | [Denied with no current reading](diagnostic-4.png) → [5 bread after restoring access](diagnostic-5.png) |
| Chunk and grace | [Unloaded remote target](diagnostic-6.png) → [12 bread locally](diagnostic-7.png) → [2 bread with 91 grace ticks](diagnostic-8.png) → [12 bread with 100 grace ticks and 1,169 duration ticks left](diagnostic-9.png) |
| Refined Storage | [Detached crafter](diagnostic-10.png) → [online with creative controller](diagnostic-11.png) |
| Mekanism | [Missing matrix casing](diagnostic-12.png) → [formed matrix](diagnostic-13.png) |
| Applied Energistics 2 | [Unpowered ME drive](diagnostic-14.png) → [online with adjacent creative energy cell](diagnostic-15.png) |

The native FTB row now shows elapsed and maximum time in the same clock format, for example `0:00 / 1:00`. The separate Questweft row shows the tick-level sample and grace remaining. Both storage networks showed “Network unavailable” without a current reading while offline. After repair, both displayed “Current 1 network · Target 1 network” without reopening the task.

The copied production sources match Questweft `3a313fe` (observation protocol 4). The mapped adapters were AE2 `7556f5f`, Create `2568b9f`, Mekanism `9bbadb6` and Refined Storage `5fa0de7`. See the [runtime JAR hashes](runtime-sha256.txt) and [pinned dependencies](../editor.md).

The run used Xvfb at 1280×800, an 854×480 window, GUI scale 2 and cached assets with English text. With a populated asset cache and Java 8 at `/tmp/q8`, the invocation was

```sh
LP_NUM_THREADS=1 nice -n 5 bash tools/forge-1.16.5/diagnostics/run.sh -Porg.gradle.java.installations.paths=/tmp/q8 -x downloadAssets
```

The first hover needed X11 focus and cursor placement. The survival player used the offline Dev UUID without operator privileges. The fixture checked zero rival stock progress at each transition and verified that the remote chunk stayed unloaded. The rival was a separate team data record. This run did not cover a second connected client, reconnects or FTB Chunks.
