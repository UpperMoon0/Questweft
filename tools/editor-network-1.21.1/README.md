# Save and reopen seven objectives over TCP

Use JDK 21, a display or Xvfb and Python 3. The temporary Gradle project supplies NeoForge 21.1.240, FTB Library 2101.1.41, Teams 2101.1.12, Quests 2101.1.42, Architectury and core. Provide a separate directory containing only the four trusted 0.0.1 adapter jars and their upstream mods and dependencies. See [pack hashes](pack.sha256) for the recorded binaries. The driver loads every jar in that directory on both sides.

Run from this directory with port 25697 free. Each stage starts one offline GameTest server on loopback and one graphical development client, each limited to one processor and a 2700 MiB heap. Use disposable worlds only.

~~~sh
bash prepare.sh
# Set project to the temporary directory printed on the first line.
project=/path/to/temporary/project
pack=/path/to/adapter-pack
python3 run.py "$project" "$pack"
# Set author to the run directory printed by the first Python command.
author=/path/to/author/run
python3 run.py "$project" "$pack" "$author"
~~~

WeftAuthor receives edit permission in a blank chapter. The fixture drives the registered creation screens with the [editor interaction script](../../neoforge-1.21.1/src/editorTest/java/dev/nstut/questweft/EditorInteraction.java). In the temporary copy each successful callback also sends FTB's CreateQuestAndTaskMessage with fixed grid coordinates. It checks all seven returned titles against the previews and the 1,200 tick duration before saving. It skips opening the chapter context menu and placing icons by mouse.

The second command copies the saved server directory and starts a new server process. WeftReader has a different deterministic offline UUID and no operator permission. The client compares all seven received titles and durations again. The server links real targets, invokes the task measurement path and waits for zero progress before changing each target. It requires at least 20 ticks of progress afterwards. The client independently checks FTB progress and calls the task hover handler for a server-authorized reading before acknowledging each change. Files synchronize the steps and store preview strings. Quest definitions, progress and readings travel over TCP. The run stops short of completing each full minute. Inspect server.log and client.log under each printed directory for failures.

## Evidence and checks

The [recorded output](results.txt) contains the EDIT_ lines from the two successful processes grouped by stage and log. To check a fresh run, replace the paths below with the two printed directories. The original transcript can be checked directly with `python3 verify.py results.txt`.

~~~sh
grep -h '^EDIT_' "$author"/{server,client}.log "$reader"/{server,client}.log > /tmp/editor-transcript.txt
python3 verify.py /tmp/editor-transcript.txt
~~~

The production sources were core 20d309e, Create c007b2f, Mekanism 830c6fb, AE2 6e693b4 and Refined Storage d9247da. The native editor script came from core 4e6c24d. The server and client logs are grouped independently, so the order of lines between logs does not indicate timing. The reader fixture was rebuilt after the author run. A first attempt had put a new disk directly into the drive without a player inventory tick. It yielded an unknown reading and stopped at phase 12. The fixture now calls the normal RS inventory tick with the player to initialize disk identity before mounting the disk. No production change was made for this test.

| Objective | Inactive or below target | Active or above target |
| --- | --- | --- |
| Bread in a barrel | 32 of 33 | 34 of 33 |
| Barrel infrastructure | Chest, no matching reading | One barrel |
| AE2 drive | No power, network unavailable | One network |
| RS drive | No controller, network unavailable | One network |
| Create millstone | 16 of 33 RPM | 64 of 33 RPM |
| Mekanism basic smelting factory | Idle, zero | Processing raw iron, one |
| RS 1k item disk | Empty, 0% | 512 of 1,024 items, 50% against 33% |

The FTB bar publishes progress periodically. The tooltip shows the current streak at sampling time, so the two counts may differ within the publication interval.
