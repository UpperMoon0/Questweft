# Forge 1.16.5 tooltip review for #14

I inspected all 16 original PNGs at 854×480 with English text and GUI scale 2. Every tooltip fits. Frame 8 has very little right margin, but the final “ticks” and the border are visible. Some lines wrap, including “first.” in frame 0, “permissions.” in frame 4 and “the device.” in both network warnings. No toast obscures the tooltip. The native grey percentage has lower contrast than the white detail text.

All dimensions and SHA-256 values matched the [audit](audit.txt). Every audit entry matched its `DIAG_VIEW` line and had a corresponding `DIAG_CAPTURE` in the [run log](run.txt). The run copy of [LiveDiagnostics.java](../../../../tools/forge-1.16.5/diagnostics/LiveDiagnostics.java) matched the fixture, and all 41 copied production Java files matched core `3a313fe`.

**One clock discrepancy.** [Frame 7](diagnostic-7.png) shows `0:00 / 1:00 [1%]`. The log and audit say `0:01 / 1:00 [1%]`. The green elapsed digits match frame 1 in the PNG. Both sources agree on 1,191 ticks left and 12 items. The fixture calls the tooltip method and then grabs the framebuffer (lines 232–244). Its seven consecutive hover checks match a substring, so the two samples can straddle a refresh. Treat the audit as logged text. The PNG is authoritative for the visible frame.

| Frame | Visible result and interpretation |
| --- | --- |
| [0](diagnostic-0.png) | Prerequisite instruction only below the title. No stock reading or timer. |
| [1](diagnostic-1.png) | Completing the earlier quest reveals the timer and missing target instruction. |
| [2](diagnostic-2.png), [3](diagnostic-3.png) | Empty and partly filled barrel show 0 then 5 of 10, with item and input side advice. |
| [4](diagnostic-4.png), [5](diagnostic-5.png) | Access denial hides the prior reading. Restoring placement ownership restores 5 of 10. |
| [6](diagnostic-6.png), [7](diagnostic-7.png) | Unloaded target hides stock. The fixture checks the remote chunk is absent and rebinds locally to show 12 of 10. Reload of the same remote barrel remains untested. |
| [8](diagnostic-8.png), [9](diagnostic-9.png) | At 2 of 10, grace falls to 91 and 1,180 ticks remain. At 12 of 10, grace returns to 100 and 1,169 ticks remain. |
| [10](diagnostic-10.png), [11](diagnostic-11.png) | Detached RS crafter shows network advice with no current value. Connecting a creative controller gives 1 of 1 network and 1,186 ticks left. |
| [12](diagnostic-12.png), [13](diagnostic-13.png) | Incomplete matrix shows casing and port advice with no current value. Replacing the casing gives 1 of 1 and 1,198 ticks left. |
| [14](diagnostic-14.png), [15](diagnostic-15.png) | Unpowered ME drive shows network advice with no current value. Adjacent creative power gives 1 of 1 network and 1,199 ticks left. |

The clock and remaining ticks update separately. For example, frame 11 shows one elapsed second beside a sample with 14 elapsed ticks. [Bindings](../../../../forge-1.16.5/src/main/java/dev/nstut/questweft/Bindings.java) reports observed duration separately from publishing FTB progress at the first tick, 20-tick intervals, reset and completion. These captures establish the state transitions, not exact synchronization.

The fixture opens each quest once and changes the world while it remains open. The server log’s progress and rival checks concern stock. There is no second client view, rival network assertion, reconnect, protection mod exercise or other GUI scale in this run.
