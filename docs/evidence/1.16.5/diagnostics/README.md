# Forge 1.16.5 live diagnostics for #14

The integrated client captured 14 native FTB task tooltips and reached `DIAG_PASS`. The [audit](audit.txt) lists the tooltip text and PNG SHA-256 hashes. The [filtered run log](run.txt) shows the server steps, client observations and Gradle result. The [fixture](../../../../tools/forge-1.16.5/diagnostics/README.md) kept each task open through its repairs.

| Exercise | Observed sequence |
| --- | --- |
| Prerequisite and stock | [Prerequisite blocked](diagnostic-0.png) → [missing link](diagnostic-1.png) → [empty barrel](diagnostic-2.png) → [5 bread](diagnostic-3.png) |
| Placement ownership | [Denied with no current reading](diagnostic-4.png) → [5 bread after restoring access](diagnostic-5.png) |
| Chunk and grace | [Unloaded remote target](diagnostic-6.png) → [12 bread locally](diagnostic-7.png) → [2 bread during grace](diagnostic-8.png) → [12 bread with 100 grace ticks and 1,167 duration ticks left](diagnostic-9.png) |
| Refined Storage | [Detached crafter](diagnostic-10.png) → [online with creative controller](diagnostic-11.png) |
| Mekanism | [Missing matrix casing](diagnostic-12.png) → [formed matrix](diagnostic-13.png) |

The copied production sources match Questweft 21d280e. See the [build and dependency pins](../editor.md) for the four mapped adapter builds. The run used Xvfb at 1280×800, an 854×480 window, GUI scale 2 and cached assets with English text. With a populated asset cache and Java 8 at `/tmp/q8`, the invocation was

```sh
LP_NUM_THREADS=1 nice -n 5 bash tools/forge-1.16.5/diagnostics/run.sh -Porg.gradle.java.installations.paths=/tmp/q8 -x downloadAssets
```

The first hover needed X11 focus and cursor placement. The survival player used the offline Dev UUID without operator privileges. The fixture checked zero rival stock progress at each transition and verified that the remote chunk stayed unloaded. The rival was a separate team data record. This run did not cover a second connected client, reconnects or FTB Chunks. The native FTB progress row mixes clock time and a raw target, while the Questweft row reports ticks explicitly. The English storage tooltip uses the plural “1 networks”.

Tooltip sampling and framebuffer capture are asynchronous. In step 8 the rendered frame shows 98 grace ticks remaining and the sampled tooltip reports 88. Both show two bread and grace counting down. The next step restores the full 100 ticks.
