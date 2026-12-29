# Native FTB creation and a different reader after reboot

Use a Linux display with OpenGL large enough for an 800×2600 author client (tested with Xvfb at 1280×3000), Java 8 for Minecraft, a Gradle-compatible build JVM and cached 1.16.5 assets. Set `JAVA8` to the toolchain home. The disposable server template must contain the installed Forge 36.2.42 libraries and launcher, the Minecraft 1.16.5 server, an accepted EULA, and a mods directory containing the four packaged adapters and the [pinned dependencies](../../../docs/evidence/1.16.5/editor.md). Leave core out of that directory. The fixture builds core in a new temporary project and adds the probes only there.

Set `MAPPED_MODS` to a directory with development versions of the four adapters, Create, Flywheel, Mekanism, AE2 and Refined Storage. For each adapter, assemble a development JAR from the module's compiled Java classes and processed resources before reobfuscation. Use the ForgeGradle official 1.16.5 mapped artifacts for the five upstream mods. Core's development classpath already includes FTB and its dependencies. The default directory is `forge-1.16.5/build/run-client/mods`. Keep the isolated build in place until both clients finish. Its exported ForgeGradle client paths are absolute.

Run at repository root with port 25689 free. The offline server binds to loopback. Each game JVM uses two logical processors and at most 2304 MiB heap. The local client uses software rendering and an offline UUID derived from the player name. The runner starts a fresh client process at each boot.

~~~sh
fixture=tools/forge-1.16.5/author
work=$(mktemp -d)
bash "$fixture/build.sh" "$work/build" -Porg.gradle.java.installations.paths="$JAVA8"
JAVA8="$JAVA8" python3 -u "$fixture/run.py" "$server" "$work/build" "$work/results"
python3 "$fixture/audit.py" "$work/results" "$work/export"
python3 "$fixture/audit.py" "$work/export"
~~~

Expect `WEFT_AUTHOR_PASS` after both shutdowns. The export includes only filtered event lines, chapter snapshots, player ledgers, mod hashes and author and reader screenshots. The audit checks the evidence independently of the live Java assertions. Its SNBT checks assume the pinned writer format and deterministic player names.

The server creates a blank chapter, grants WeftA FTB edit permission and waits for real FTB requests. After cancelling the first draft, the author opens the blank quest tree. The fixture moves the pointer, sends a right click to ScreenWrapper and locates the stock row by display name. It waits for a visible hover and sends a left click through the screen. FTB creates the task at its own grid coordinates. The fixture compares the server response against those coordinates. The pinned menu has 166 entries in one column, so this step uses GUI scale 1 and a tall window. The reader still uses 800×480 at GUI scale 2. Other tasks use the registered creation GUI with a scripted CreateTaskAtMessage callback. Widget input and the search refresh are scripted throughout. Files synchronize stages. Task IDs, terms, progress and tooltip replies travel over the game connection. WeftB has a separate team and no editing rights. Both players are non-operators. The fixture sets up links and physical targets directly. Only normal FTB polling advances the tasks.

The nine-goal scenario starts with a chest and disconnected drives. It switches the chest link to a barrel proxy, supplies both grids and mounts an empty disk. While the proxy stays linked to the reader, the test changes the separate backing barrel's placement owner and restores it. It requires zero slot reads during denial, an exact denial tooltip without the previous quantity, and the restored reading without closing the book. Five lower readings are checked while the four infrastructure and network timers run. It then raises the stock and speed, feeds the factory, adds an ME controller and fills the disk to 75%. Before completion, the reader must receive all nine live values and at least 20 ticks of FTB progress for each. The run waits for every task to complete at 1,200 ticks. The independent audit also accepts the older five-goal evidence from c799be8.

If the display stops after the author saved and before WeftB joined, wait for both processes to exit. With the same build and template, pass the stopped results directory as the optional fourth argument. The runner copies its configuration, world, original author logs and snapshots into a new directory and launches only the reader stage.

~~~sh
JAVA8="$JAVA8" python3 -u "$fixture/run.py" "$server" "$work/build" "$work/restarted" "$work/results"
python3 "$fixture/audit.py" "$work/restarted" "$work/restarted-export"
~~~
