# Forge 1.16.5 live diagnostics

Use a disposable development profile with Forge 36.2.42, the core Gradle pins and all four mapped adapters and dependencies from the editor fixture. The script copies the core into a fresh subdirectory of its ignored build directory. It adds only the diagnostic fixture as editor test code. No distributed JAR includes this subscriber.

Run from the core repository with a graphical display or Xvfb and a Java 8 toolchain visible to Gradle. Set `QUESTWEFT_DIAG_MODS` to an absolute path containing the mapped development mods if they are outside `forge-1.16.5/build/run-client/mods`. Use the default Forge userdev identity Dev. No account is needed. The script supplies its deterministic offline UUID. Forge may try to contact its usual service endpoints on startup.

```sh
bash tools/forge-1.16.5/diagnostics/run.sh
python3 tools/forge-1.16.5/diagnostics/audit.py "$profile"
```

Set `profile` to the printed `DIAG_PROFILE` path. The audit reads the run's latest log and the PNGs in `build/run-client/screenshots`. Do not move the mouse during the fixture. The integrated client opens the FTB quest screen and moves the real cursor over the task button. It reads that button's tooltip lines for the assertions and captures the rendered screen. The client waits for each reading before advancing the server. Server-side setup uses the normal FTB quest and team synchronization messages.

The disposable flat survival world includes a blocked bread stock goal, a detached Refined Storage crafter, a Mekanism induction matrix and an unpowered Applied Energistics 2 ME drive. The stock goal requires ten bread for 1,200 ticks with 100 ticks of grace. The fixture completes the prerequisite, links an empty barrel, adds five bread, transfers placement ownership to a rival and back, then links a remote barrel and waits for its chunk to unload. It binds back to the nearby barrel and changes its stock from twelve to two and back to twelve. The final steps power the crafter with a creative controller, repair the casing of the induction matrix and power the ME drive by placing an adjacent creative energy cell. The audit checks the failure and recovery text for all 16 steps, including matching clock formats and singular network units.

The rival is a separate server-side team data record. This does not exercise a second human client, a reconnect or the FTB Chunks permission bridge. Placement ownership supplies the permission change. Closing and reopening the quest screen between different goals is allowed. For each repair the same task remains open.

On Xvfb without a window manager, a repeated `DIAG_WAIT 0 hovered=false` means the cursor may need help. Focus Minecraft and place the pointer over the bread task button (client pixel 323, 263 at 854×480 and GUI scale 2). Leave it there while the fixture runs. See the [recorded run](../../../docs/evidence/1.16.5/diagnostics/README.md) for the expected tooltips.
