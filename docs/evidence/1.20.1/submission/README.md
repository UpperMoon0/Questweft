# Native FTB submission and full restart on Forge 1.20.1

The author and observer each used a fresh Forge 47.4.21 client and server JVM on loopback. The first server supplied a single **empty** chapter. WeftA used FTB's task creation GUI providers and the real numeric, resource search and confirm controls. The test harness drives widget methods with mouse and keyboard events. Its creation callback sends FTB 2001.4.22's `CreateTaskAtMessage`, the same C2S packet sent by QuestPanel. The harness chooses the seven positions programmatically. The client waits for FTB's creation responses and compares each returned objective with its original title.

The [author log](author.txt) records each submission and the server-assigned IDs. After save and shutdown the [chapter](factory_goals.snbt) had SHA-256 `d461e7523d9e4eaebf005d83042e1225d6a7a00bf90508b872712183bd365920`. A second server started on a disposable copy of the saved directory. It found all seven tasks in FTB without creating or importing any. The chapter hash was identical after the second shutdown.

WeftB was a distinct offline non-operator without edit permission. This client compared the IDs and titles of the synchronized tasks with [WeftA's replies](titles.txt) and captured the live FTB task button tooltips. No fixture code set task progress. Each objective required 1,200 ticks. The [observer log](observer.txt) pairs physical readings with the server's progress and client countdown. The low cases had no progress. In the high cases the timer started and the remaining time fell below 1,200. This run checks the transition into sustained progress, without waiting for seven full minutes of completion.

| Goal | Below target or unavailable | At or above target |
| --- | --- | --- |
| 33 bread | [5 in a dropper](observer-0.png) | [48](observer-1.png) |
| One linked barrel | [Missing link](observer-2.png) | [One barrel](observer-3.png) |
| AE2 network | [Drive unpowered](observer-4.png) | [Online](observer-5.png) |
| Refined Storage network | [Drive unpowered](observer-6.png) | [Online](observer-7.png) |
| 33% on a 1k disk | [Empty disk](observer-8.png) | [500 of 1,000](observer-9.png) |
| Millstone at 33 RPM | [16 RPM](observer-10.png) | [64 RPM](observer-11.png) |
| Active smelting factory | [Idle](observer-12.png) | [Smelting](observer-13.png) |

## Reproduction

Use the [pack staging commands](../clients.md), Java 17 and a display with software OpenGL or Xvfb. The gameplay core was f3f0d4b with the four adapter revisions in the build notes. The observer profile adds the pinned mod APIs to its test compile classpath. Start only after accepting the EULA for disposable worlds. Both launches use port 25674.

```bash
export LOOPBACK_EULA=true
fixture=tools/forge-1.20.1/author
profile=(-PmultiplayerTest -PauthorTest "${pack[@]}" -x downloadAssets)
"${gradle[@]}" "${profile[@]}" runGameTestServer runClient
python3 -u "$fixture/run.py" | tee forge-1.20.1/build/author.log
author=$(head -1 forge-1.20.1/build/author.log)
"${gradle[@]}" "${profile[@]}" -PobserverTest runGameTestServer runClient
python3 -u "$fixture/run.py" --restart "$author"
python3 -B "$fixture/audit.py" docs/evidence/1.20.1/submission
```

The last command audits the committed evidence. The first line of each launcher identifies the disposable directory for a fresh run. The first client uses the registry-backed search mode described in the editor fixture. The second reads the live FTB task data from the server. The only cross-process comparison file is a list of IDs and expected titles. Timing markers coordinate screen capture and physical changes.
