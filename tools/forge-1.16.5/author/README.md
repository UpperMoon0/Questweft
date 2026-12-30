# Native FTB creation and a different reader after reboot

Use a Linux display with OpenGL (tested with Xvfb at 1600×1000), Java 8 for Minecraft, a Gradle-compatible build JVM and cached 1.16.5 assets. Set `JAVA8` to the toolchain home. The disposable server template must contain the installed Forge 36.2.42 libraries and launcher, the Minecraft 1.16.5 server, an accepted EULA, and a mods directory containing the four packaged adapters and the [pinned dependencies](../../../docs/evidence/1.16.5/editor.md). Leave core out of that directory. The fixture builds core in a new temporary project and adds the probes only there.

Set `MAPPED_MODS` to a directory with development versions of the four adapters, Create, Flywheel, Mekanism, AE2 and Refined Storage. For each adapter, assemble a development JAR from the module's compiled Java classes and processed resources before reobfuscation. Use the ForgeGradle official 1.16.5 mapped artifacts for the five upstream mods. Core's development classpath already includes FTB and its dependencies. The default directory is `forge-1.16.5/build/run-client/mods`. Keep the isolated build in place until both clients finish. Its exported ForgeGradle client paths are absolute.

Run at repository root with port 25689 free. The offline server binds to loopback. Each game JVM uses two logical processors and at most 2304 MiB heap. The local client uses software rendering and an offline UUID derived from the player name. The runner starts a fresh client process at each boot.

~~~sh
fixture=tools/forge-1.16.5/author
work=$(mktemp -d)
mkdir "$work/gradle"
cp gradle/release.gradle "$work/gradle/"
cp LICENSE "$work/"
bash "$fixture/build.sh" "$work/build" -Porg.gradle.java.installations.paths="$JAVA8"
JAVA8="$JAVA8" python3 -u "$fixture/run.py" "$server" "$work/build" "$work/results"
python3 "$fixture/audit.py" "$work/results" "$work/export"
python3 "$fixture/audit.py" "$work/export"
~~~

Expect `WEFT_AUTHOR_PASS` after both shutdowns. The export includes only filtered event lines, chapter snapshots, player ledgers, mod hashes and author and reader screenshots. The audit checks the evidence independently of the live Java assertions. Its SNBT checks assume the pinned writer format and deterministic player names.

## Task menu regression

To repeat the menu checks without launching the reader, run both of these commands after building. Give each server a fresh output directory. Both clients use GUI scale 2. The default is 800×480 and the desktop option is 1440×900.

~~~sh
JAVA8="$JAVA8" python3 -u "$fixture/run.py" "$server" "$work/build" "$work/small" --menu-only
JAVA8="$JAVA8" python3 -u "$fixture/run.py" "$server" "$work/build" "$work/desktop" --menu-only --desktop
python3 "$fixture/menu_audit.py" "$work/small" "$work/small-proof"
python3 "$fixture/menu_audit.py" "$work/desktop" "$work/desktop-proof"
~~~

Expect `WEFT_MENU_PASS` after the author exits and the server stops. The server creates a blank chapter, grants WeftA FTB edit permission and waits for real FTB requests. The author opens the blank quest tree, moves the pointer to a non-origin position and right-clicks. The test uses screen wheel events to reach both ends of the list, selects the stock row, edits a draft, then clicks Cancel. After the server saves an empty chapter the author repeats placement and accepts the task. The test opens the existing quest's Add Task menu, scrolls to the last row, jumps to the top with a track click and clicks outside it. Both menus must preserve all registered task names. The remaining eight tasks use their registered creation GUI and scripted network callbacks. Text editing, picker search refresh and widget actions inside the draft are scripted.

Files synchronize stages. Task IDs, terms, progress and tooltip replies travel over the game connection. WeftB has a separate team and no editing rights. Both players are non-operators. The fixture sets up links and physical targets directly. Only normal FTB polling advances the tasks.

The nine-goal scenario starts with a chest and disconnected drives. It switches the chest link to a barrel proxy, supplies both grids and mounts an empty disk. While the proxy stays linked to the reader, the test changes the separate backing barrel's placement owner and restores it. It requires zero slot reads during denial, an exact denial tooltip without the previous quantity, and the restored reading without closing the book. Five lower readings are checked while the four infrastructure and network timers run. It then raises the stock and speed, feeds the factory, adds an ME controller and fills the disk to 75%. Before completion, the reader must receive all nine live values and at least 20 ticks of FTB progress for each. The run waits for every task to complete at 1,200 ticks. The independent audit also accepts the older five-goal evidence from c799be8.

If the display stops after the author saved and before WeftB joined, wait for both processes to exit. With the same build and template, pass the stopped results directory as the optional fourth argument. The runner copies its configuration, world, original author logs and snapshots into a new directory and launches only the reader stage.

~~~sh
JAVA8="$JAVA8" python3 -u "$fixture/run.py" "$server" "$work/build" "$work/restarted" "$work/results"
python3 "$fixture/audit.py" "$work/restarted" "$work/restarted-export"
~~~

### Focused runs

Use a fresh results directory per run. Append `--payment` for a blank chapter, one native three-bread hand-in, full restart and a second non-editor client's payment and duplicate operation. Run `python3 -B "$fixture/payment_audit.py" "$results" "$out"` with a new output directory to verify the two saved chapters, player inventory, FTB progress, operation ID and receipt checksum.

Append `--selectors` instead for recipe, chemical, matrix block and extension policy fields. Put the separately built [policy example](../policy/Example.java) on both sides before building the fixture. The client needs a valid pack.mcmeta in that jar. For a historical provider without one, append a root resource containing `{"pack":{"pack_format":6,"description":"Legacy policy example"}}` to a disposable copy without recompiling its classes. Run `python3 -B "$fixture/selector_audit.py" "$results" "$out" "$original_example_jar"`. The audit compares provider class bytes, the four task IDs on both clients and server, the saved chapter at each shutdown and the screenshot dimensions.
