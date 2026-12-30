# Forge 1.16.5 active storage orders

Use a disposable Forge 36.2.42 installation with the pinned dependencies from the five modules, including AE2 8.4.7 and Refined Storage 1.9.18. The template needs its accepted EULA, server JARs, libraries and a mods directory containing the add-ons and dependencies. Omit the regular Questweft core. The runner copies the mods and installs the instrumented core as disposable-only.jar. Keep this build out of distributed packs.

Run from the core repository with a Gradle-compatible build JDK and a Java 8 toolchain. Set JAVA8 to the Java 8 home. The result directories must be new.

```sh
fixture=tools/forge-1.16.5/storage
work=$(mktemp -d)
mkdir "$work/gradle"
cp gradle/release.gradle "$work/gradle/"
cp LICENSE "$work/"
bash "$fixture/build.sh" "$work/build" -Porg.gradle.java.installations.paths="$JAVA8"
for provider in ae2 rs both; do
    JAVA_TOOL_OPTIONS=-Dweft.keepTicket=true PATH="$JAVA8/bin:$PATH" bash "$fixture/run.sh" "$server" "$work/build/disposable-only.jar" "$work/$provider" "$provider"
done
```

The optional trailing scenario list accepts control, clean and crash. Each starts with an empty world and the same seed. After the network becomes active the server submits a single nested order per enabled provider. AE2 converts eight logs into 64 sticks. Refined Storage converts one iron block into 81 nuggets. Both exporters target opposite faces of the same stone-filled barrel. The fixture links the CPU and crafter to the deterministic offline UUID of WeftA, with WeftB as an unbound rival. There are no connected clients.

The control continues through a flushed checkpoint. Clean stops normally, and crash terminates the JVM with status 73 immediately after flushing the active orders. Neither case simulates a torn save. The restart checks the saved ticket, waits for active networks and reads the restored jobs before connecting the assembler. Omitting the system property exercises a previously unloaded chunk instead. After 600 online ticks with no output or credit the test operator cancels a stalled AE2 job. If an AE2 CPU is idle after 200 online ticks, the fixture checks for no output, zero credit and all eight original logs in the cell. Only then may it explicitly submit a replacement using those same logs once. A cancelled ledger entry and WEFT_RETRY distinguish that replacement from a resumed order. This fixture behavior never runs in production. Uptime counts consecutive online ticks in the current process.

Each scenario retains logs, mod hashes and, on success, ledger.json. The sticks and nuggets columns sum simulated network extraction and real barrel contents. A completed job earns one credit when its output is committed to storage. The blocked barrel must remain full for another 40 ticks. Clearing it allows the physical exporters to retry, with multiple native exporter cycles per tick to shorten the test. After another 40 ticks the barrel must hold all products with exactly one credit per enabled job and zero rival credits. An absent or stalled upstream order with incomplete output is a separate failure from a completed order lacking Questweft credit. Inspect WEFT_POLL and the provider logs before attributing any interruption.
