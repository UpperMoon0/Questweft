# Forge 1.20.1 installed JAR checks

See the [installed gameplay matrix](matrix/README.md) for later runs with native task completion and [scripted smelting](matrix/kiln.md).

These captures cover the specific preview builds listed below. They predate the subsequent payment and callback fixes. Six fresh dedicated servers reached the console, executed `questweft receipts`, reported zero open receipts, read a dummy scoreboard value of 33 for WeftA, flushed saves and stopped cleanly. The [server extracts](servers.txt) include the actual mod sets, SHA-256 hashes and console markers. Each installation used the reobfuscated production JARs under `mods/` with Forge 47.4.21, Java 17.0.21.1, Architectury 9.2.14, FTB Library 2001.2.13, FTB Quests 2001.4.22 and FTB Teams 2001.3.2. No test mod, authoring fixture, KubeJS or Rhino was included in those six installations. The scoreboard tests saved game state. It does not measure quest progress.

| Pack | Source revision for the Forge module | Dedicated result |
| --- | --- | --- |
| Core | [0baaf0d](https://github.com/UpperMoon0/Questweft/commit/0baaf0d) | Pass |
| Core + AE2 | [b21d2a7](https://github.com/UpperMoon0/Questweft-AE2/commit/b21d2a7) | Pass |
| Core + Create | [35e5da6](https://github.com/UpperMoon0/Questweft-Create/commit/35e5da6) | Pass |
| Core + Mekanism | [f889138](https://github.com/UpperMoon0/Questweft-Mekanism/commit/f889138) | Pass |
| Core + Refined Storage | [c39f64e](https://github.com/UpperMoon0/Questweft-Refined-Storage/commit/c39f64e) | Pass |
| All five | Same builds | Pass |

## Production client and integrated world

The [client extracts](clients.txt) include console and player file hashes. The [core client](core.png) opened a copy of its dedicated flat save using Forge’s production `forgeclient` launch target, displayed the game, received FTB data and saved the integrated world on shutdown. The logged-in player file was `7bbdb0b1-1967-335b-be5d-3c1a10fe3328.dat`, the deterministic UUID of `OfflinePlayer:WeftA`. Software rendering used Mesa on a private Xvfb display. The test pressed F2 and sent the window close event. Forge’s cached installer verified the patched local client output against the pinned SHA-1 `d8e1d9169ab0f6f3ff0ad41eccb3496f202d5484`. No game or mod binaries are redistributed.

Two additional clients loaded copies of the all-mod upgraded save and the KubeJS save. Both logged WeftA joining and all dimensions saved. FTB reported 6,435 bytes and 16 objects for the [combined pack](upgrade.png) and 1,156 bytes and 6 objects for the [KubeJS pack](kube.png). The latter also logged registration, an unbound report and duplicate bound reports. Each mod manifest hash in the client extracts matches the corresponding dedicated directory's `mods.sha256`.

The offline runs logged failed service key lookups and version checks. The client used its packaged assets with an empty external asset directory, so missing sound, icon and asset index warnings are expected. The flat generator logged a missing layer setting with the default preset. None prevented login or saving. This is an offline local test with one player. For concurrent player behavior see the [two-client fixture](../clients.md).

## Reproduction

Use an isolated Linux workspace with the five sibling checkouts, Java 17, Python 3.11, Xvfb, Xauth, libXtst and Mesa. Stage an installed Forge server in `forge-1.20.1/build/installed` with the pinned installer JAR, libraries and production mods in the [factory instructions](../../../../tools/forge-1.20.1/factory-server/README.md). Supply the old five artifacts listed in the [earlier table](../README.md) in that server's mods directory. Build the candidates into the respective modules' `build/libs`, or set `CANDIDATES` to a directory containing copies with identical filenames. Run only after accepting the EULA for the disposable worlds.

```sh
cd tools/forge-1.20.1/packaged
export QUESTWEFT_EULA=true
python3 -B dedicated.py
# Set RUN to the first printed directory.
python3 -B summarize.py "$RUN"/{core,AE2,Create,Mekanism,Refined-Storage,all,previous,upgrade,rollback}
# Requires the ForgeGradle client and vanilla dependencies already cached.
python3 -B prepare_client.py
xvfb-run -a -s '-screen 0 1200x800x24 -nolisten tcp' python3 -B integrated.py "$RUN/core"
xvfb-run -a -s '-screen 0 1200x800x24 -nolisten tcp' python3 -B integrated.py "$RUN/upgrade"
```

The launcher binds only loopback, on port 25786. Each dedicated launch creates a new directory. The test directories remain under ignored `runs-*` paths. Never substitute a real save.

## Previous build and rollback

The `previous`, `upgrade` and `rollback` server runs used the [seven objectives saved through FTB](../submission/factory_goals.snbt). The first used the earlier five preview builds from the main table. We copied its world and configuration, switched all five to the candidates above, then copied the upgraded world and configuration to a new directory with the earlier builds. All three launches loaded one chapter and seven quests. The chapter SHA-256 remained `d461e7523d9e4eaebf005d83042e1225d6a7a00bf90508b872712183bd365920`. Only the first launch set the scoreboard. Both subsequent launches read 33. This covers the saved chapter and vanilla world state across those precise builds. It does not establish safe downgrade of newer machine inventories, active jobs or receipts. Preserve an untouched backup.

## Optional KubeJS

A separate dedicated server used core `b3e755482e358b090ec3b1aa3322d17cab2ad98802a841743b20961392179f49`, KubeJS Forge 2001.6.5-build.26 and its Maven POM dependency Rhino Forge 2001.2.2-build.17. Both scripts loaded with zero errors and zero warnings. The [startup script](../../../../tools/forge-1.20.1/packaged/startup.js) uses public processing registration. FTB loaded two custom tasks. The [server script](../../../../tools/forge-1.20.1/packaged/server.js) obtained the server-only `QuestweftEvents` binding, checked distinct tokens and exact integer conversion, and called item and fluid quantity reporting and gross item transfer on a newly placed barrel with no owning team. These are synthetic calls to check the provider boundary. The script does not model a production machine.

The first integrated login tried to bind immediately in the login listener and returned a failure. The integrated test now copies the updated server script into the disposable client and waits 20 server ticks after login. It then binds the barrel to WeftA and submits both item and fluid reports twice with one shared token. The [client report](clients.txt) confirms 3 items and 250 mB on disk after shutdown. The audit rejects server-thread errors, missing script markers and any other task counts. The dedicated server had no player login, so only its startup and unbound checks ran.

For this additional run, put the KubeJS and Rhino JARs with the exact filenames and hashes in the [extract](servers.txt) into a new directory `runs-kube`. Set `CANDIDATES` to the path containing the newer core JAR. Run from the same directory with the EULA flag still set. This separate server uses loopback port 25787.

```sh
python3 -B -c 'from dedicated import run, Path; run(Path("runs-kube").resolve(), "kube", "core", bridge=True, live=True)'
python3 -B summarize.py runs-kube/kube
xvfb-run -a -s '-screen 0 1200x800x24 -nolisten tcp' python3 -B integrated.py runs-kube/kube
# Supply the three paths printed by integrated.py. This copies the F2 images to the evidence folder.
python3 -B client_report.py core="$CORE_CLIENT" upgrade="$UPGRADE_CLIENT" kube="$KUBE_CLIENT"
```
