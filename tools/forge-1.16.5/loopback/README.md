# Offline loopback on Forge 36.2.42

Use Java 8 for Minecraft, a Gradle-compatible build JVM, cached 1.16.5 assets, a Linux display with OpenGL, and an EULA-accepted Forge template containing the pinned core dependencies. Set JAVA8 to the Java 8 home and server to the template directory. Run from the core repository.

```sh
fixture=tools/forge-1.16.5/loopback
work=$(mktemp -d)
mkdir "$work/gradle"
cp gradle/release.gradle "$work/gradle/"
cp LICENSE "$work/"
bash "$fixture/build.sh" "$work/build" -Porg.gradle.java.installations.paths="$JAVA8"
JAVA8="$JAVA8" python3 -u "$fixture/run.py" "$server" "$work/build" "$work/results"
python3 "$fixture/audit.py" "$work/results"
JAVA8="$JAVA8" python3 -u "$fixture/run.py" "$server" "$work/build" "$work/crossing" "$work/results"
python3 "$fixture/audit.py" "$work/crossing"
```

The isolated build exports the ForgeGradle launch configuration in a runClient pre-execution hook. It stops the task before starting Minecraft. Keep the export directory in place because its client paths are absolute. The instrumented server JAR is for this disposable run only. The test uses the five pinned dependency JARs for Architectury, FTB Library, Teams, Quests and Item Filters. No provider add-ons are needed.

The runner starts a dedicated offline server bound to 127.0.0.1 port 25689 and two mapped clients with synthetic offline identities. It gives WeftA FTB editor permission. Each client reads the native stock tooltip, obtaining the current quantity from its own linked barrel through the observation channel. WeftA changes the goal from 64 to 96 through the FTB config group and edit packet. WeftB must observe the edited target and five bread while WeftA sees 37. The program invokes the tooltip and editor callbacks directly. This does not exercise physical mouse input or verify text layout.

WeftA starts with five bread and requests a one-unit personal hand-in twice with one operation UUID. The server waits for a subsequent command on that connection before checking four bread left, one personal and team unit, no payout and zero rival progress. The runner reconnects WeftA, then restarts the server and both clients. Both stages replay the same operation and verify the balance and edited goal. Inspect WEFT_TOOLTIP, WEFT_BALANCE and WEFT_UUID in the individual logs. A successful runner prints WEFT_TWO_CLIENT_PASS.

After shutdown the independent audit checks the saved chapter, player inventory and personal units, FTB progress for both teams and the settled operation receipt. The inventory check assumes the fixture's single bread stack and otherwise empty survival inventory.

The optional fourth runner argument selects a second restart using a fresh copy of the result directory's world and config. The runner expects both clients to see their original stock and the saved goal. It raises the second barrel from five bread to 95, waits for the non-editor client's 95/96 reading and then adds two more. The first player must still see 37 when the second reaches completion. The independent audit checks both saved barrel inventories directly in the origin chunk, including the 97 items behind the completed 96-item objective. Its byte checks assume this exact Forge 1.16.5 NBT layout.

The current fixture also initializes a 96-bread, 40-tick sustained stock task in the chapter. The second restart waits for the second client to observe 95 bread and all 40 ticks outstanding, then checks the completed duration and isolated owner progress. The first boot verifies the primary dimension and a detached rolling task before payment. Look for WEFT_REPAIR and WEFT_SUSTAINED alongside the stock and payment markers.
