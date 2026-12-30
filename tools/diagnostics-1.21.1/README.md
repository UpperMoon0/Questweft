# Live repair checks for NeoForge 1.21.1

This is a development-only profile. It uses the existing multiplayer GameTest setup in a temporary copy, replacing the two loopback drivers and leaving packaging disabled. It binds only to 127.0.0.1 on TCP port 25696. The test starts one disposable server and one offline development client with the deterministic offline UUID for WeftDiag. Each JVM sees one processor.

Use JDK 21 and a graphical session. Supply a directory containing the four 0.0.1 adapters, their upstream mods and dependencies. The copied core project supplies core, FTB Library, Teams, Quests and Architectury. Keep these and unrelated mods out of the supplied directory. The directory contents load as executable mods on both the server and client.

~~~sh
cd tools/diagnostics-1.21.1
bash prepare.sh
# Use the temporary project path printed on the first line above.
python3 run.py /path/to/temporary/project /path/to/adapter-pack
~~~

The runner prints the temporary run directory. It contains both logs, the disposable world, and nine client screenshots. Use an isolated display if other clients might steal mouse focus.

The server binds a real Refined Storage drive, AE2 drive and Mekanism induction port in sequence. The client opens the FTB book once and hovers over each objective through its native task button. For each objective the server removes the adjacent creative controller, creative energy cell or top casing after the first capture. It waits for the corresponding failure capture before restoring that block. The client checks the same quest stays open through each repair, the tooltip identifies the unavailable network or structure without a stale current value, and the live value returns to one. Each capture requires 24 consecutive matching client ticks. The 6000-tick target keeps the observation active during the test.

Controller and energy cell removal exercise supply loss and reconnection together. They do not isolate a depleted energy buffer on an otherwise unchanged grid. The server places and repairs blocks directly. This profile checks visibility to a non-operator and does not exercise player crafting or permissions to place blocks.

## Observed run

[Server and client log excerpts with SHA-256 hashes](evidence/results.txt) cover all nine captures. The 49 core files in the isolated profile's main source tree matched commit `20d309e51c39203263291d97c47ee8715e34cf6c` byte for byte. The native progress heading used the five-minute limit `5:00` alongside elapsed minutes and seconds, with remaining time separately labelled in ticks. All three initial readings were one. Each failure replaced the current reading with the relevant repair advice. Each repair returned the reading to one in the same open book.

| Provider | Fault | Repaired |
| --- | --- | --- |
| Refined Storage | [Controller removed](evidence/questweft_refined_storage-broken.png) | [Controller replaced](evidence/questweft_refined_storage-repaired.png) |
| AE2 | [Energy cell removed](evidence/questweft_ae2-broken.png) | [Energy cell replaced](evidence/questweft_ae2-repaired.png) |
| Mekanism | [Casing removed](evidence/questweft_mekanism-broken.png) | [Casing replaced](evidence/questweft_mekanism-repaired.png) |

The six images show the fault and recovery pairs at 1100 × 720, GUI scale 2. The runner also records each initial state. One non-operator observed these transitions. The test does not check concurrent teams, packet counts or completion of the full five-minute duration.

The log samples the task button on a client tick. Minecraft captures the last rendered frame, so the elapsed and remaining times can differ slightly from the log. Offline chat and tutorial notices are visible in some captures.
