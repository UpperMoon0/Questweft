# Packaged NeoForge runtime checks

These Linux tests use installed game libraries and retail launch targets. The jars in each profile are unchanged copies, with no extra test mod. Use only disposable worlds. Keep the two versions separate. No authentication service, access token from a user, or shared desktop is required.

## Dedicated server

Use JDK 21 and the NeoForge 21.1.240 installation for Minecraft 1.21.1. For [26.1.2](../installed-26.1.2/) use JDK 25 and NeoForge 26.1.2.76. Provide the installed dedicated server directory with its matching installer.jar, libraries and accepted eula.txt. Put only the pinned game dependencies and release jars for the target in a separate flat pack directory. Compare against the [1.21.1 manifests](../../docs/evidence/1.21.1/installed/). This excludes KubeJS, FTB Chunks and unrelated optional mods.

Run in this tools directory using absolute paths and unused output locations. The default 1.21.1 order is core, Create, AE2, Mekanism, Refined Storage, all. The first five omit the other adapters and their upstream mods. Each server binds 127.0.0.1 port 25731, uses a fresh world, exposes the hand-in commands, lists receipts, flushes and stops before the next starts. The fixture reads the existing libraries via a symlink and writes all game state in the output directory.

```sh
version=1.21.1
python3 matrix.py "$version" "$base" "$pack" "$dedicated"
python3 -B verify.py "$dedicated" - "$evidence" core create ae2 mekanism refined_storage all
```

## Integrated client

The profile helper reads the same NeoForge installer and runs its client processors locally, using the cached vanilla game jar and official mappings. It needs the Gradle NeoForm runtime artifacts and assets in ~/.gradle/caches and the pinned vanilla libraries from the Gradle modules cache. Any unavailable library may instead be supplied in the client-libraries directory beside the profile directory. The helper checks each game input against its manifest SHA-1. Use only trusted installers and game libraries. No project compilation or development mod folders are used.

Start an isolated Xvfb server on :87 with a 1280x800 24-bit display and TCP disabled. Reserve this private display for the test. The driver requires libX11, libXtst and a US keymap. It sends commands and F2 to the test window, then requests a normal window close.

```sh
export DISPLAY=:87
python3 client_profile.py "$base" "$profile" "$JAVA_HOME/bin/java"
python3 -B play.py "$profile" "$dedicated" "$clients" core create ae2 mekanism refined_storage all
python3 -B verify.py "$dedicated" "$clients" "$evidence" core create ae2 mekanism refined_storage all
```

Each client opens a fresh copy of the matching stopped world with Quick Play. The setup enables commands in that copy and adds one personal hand-in chapter. The offline WeftA identity is derived from OfflinePlayer:WeftA. The test creates and binds a barrel and grants eight bread in survival. The expected transaction pays three once and grants seven XP. Reusing the same operation must preserve five bread, three personal units and three team units. The audit inspects the host snapshot and player file on 1.21.1 or the singleplayer_uuid pointer and referenced player file on 26.1.2, the FTB team save and the receipt plus guard, and compares the server and client jar manifests.

## Upgrade and server switching

To reuse the earlier stopped worlds while installing a newer pack, stage fresh copies first. Supply the correct set of profile names for the target. The upgrade profiles carry no startup logs of their own. Their hashes describe the newer client inputs. Keep the older dedicated logs and hashes in a separate evidence folder.

```sh
python3 -B upgrade.py "$dedicated" "$candidate_pack" "$upgraded" core create ae2 mekanism refined_storage all
python3 -B play.py "$profile" "$upgraded" "$clients" all --once
python3 -B verify.py "$upgraded" "$clients" "$evidence/workshop" all
```

The above upgrade check uses a single session and replays the operation in that session. Omitting --once adds a second launch on the all profile, or the Refined Storage profile on 26.1.2.

For a loopback switch test use the core profile with ports 25732 and 25733 free. The fixture runs one installed client and one installed dedicated server concurrently. It launches new processes for each session, reusing one client directory and returning to the first world after visiting the second. Both servers use isolated copies of the same seed and the same chapter. Console commands supply a barrel and eight bread. WeftA remains a non-operator. Server A accepts one bread. Server B accepts three with the same operation UUID. After reconnecting to A the original request is replayed before a fresh two-unit payment completes the order. The independent audit checks each saved balance and operation.

```sh
python3 -B switch.py "$profile" "$upgraded/core" "$trial"
python3 -B verify_switch.py "$trial" "$evidence/switch"
```

## Integrated host recovery

Start with the stopped integrated core profile from play.py. The following command requires an unused working directory and a new evidence directory. It runs on the same private display as the earlier test.

```sh
python3 -B recover.py "$profile" "$clients/core" "$candidate_core_jar" "$new_work" "$new_evidence"
```

The driver verifies a completed payment, copies the world and dependencies, and installs the candidate core. It restores the receipt from its original checksummed PENDING guard and clears the FTB milestone in the copy. It preserves the real host NBT with the item removal, XP, operation and terms. This models the state between player checkpoint and team credit with a controlled save edit. The unmodified installed client retries the original operation in a fresh integrated JVM. The audit requires the explicit restoration message and the same saved balances, FTB team progress and settled operation as the source world. The injected snapshot remains under the working directory for inspection.
