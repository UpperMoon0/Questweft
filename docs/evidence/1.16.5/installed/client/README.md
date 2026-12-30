# Installed Forge 1.16.5 client

A regular Forge 36.2.42 client connected to the dedicated server on loopback using identical [15-JAR sets](mods.sha256). Each included the five Questweft 0.0.1 production JARs. The dedicated server started from a copy of the earlier flat-world save with all six imported chapters. It loaded 26 quests. The client received 11,975 bytes representing 61 FTB objects and displayed the test chat message. The server reported the expected offline UUID, zero open payments and a clean forced save. The player file was present after shutdown.

See [client events](client.txt), [server events](server.txt), [runner checks](checks.txt) and [launcher files](launcher.sha256). The excerpts omit launcher arguments and include all client and server ERROR and FATAL lines. Authentication was deliberately offline. The client logged an unavailable authentication service and missing icon. The local cache contained the 1.16 asset index without external asset objects. Missing sounds also produced warnings. The launcher used a dummy token, refused external HTTP and HTTPS calls through an unused loopback proxy and used null audio. No user accounts were provided.

## Reproduction

Use a disposable Linux machine with Xvfb, Java 8 and a local Forge installation in an isolated directory. The [launcher](../../../../../tools/forge-1.16.5/installed/client.py) starts ModLauncher with the installed Forge profile's `fmlclient` arguments. It checks the 56 classpath artifacts against the Forge and Mojang manifests and checks the Forge-patched client digest. It uses the local build's client.json to locate native libraries, the asset index and any missing vanilla dependency with a matching manifest digest. Neither mapped Minecraft classes nor development mod sources enter this classpath.

For this run the Forge installer processed a local 1.16.5 client JAR and version manifest with the Forge libraries copied from the server template. The blank launcher_profiles.json contained only `{"profiles":{}}`. The installer ran with `--installClient "$OFFLINE_INSTALL"`. The remaining vanilla dependency commons-lang3-3.5.jar was placed at the root of that installation and verified against the 1.16.5 manifest. No launcher account data is needed. Keep the installation separate from your normal game directory.

Use the [standard loopback build](../../../../../tools/forge-1.16.5/loopback/build.sh) to produce client.json. Set SERVER to a stopped, disposable six-chapter server from the [installed test](../README.md) and JARS to a directory containing exactly five release JARs. The [smoke runner](../../../../../tools/forge-1.16.5/installed/smoke.py) creates fresh copies and never installs test hooks. After observing the chat message, it stops the server and terminates the disconnected client process.

```sh
work=$(mktemp -d)
xvfb-run -a -s '-screen 0 1600x1000x24 -nolisten tcp' \
  python3 -Bu tools/forge-1.16.5/installed/smoke.py \
  "$SERVER" "$OFFLINE_INSTALL" "$CLIENT_JSON" "$work/check" full "$JARS"/*0.0.1.jar
```

This verifies packaged startup, login, FTB synchronization, chat delivery and persistence of the offline player. It does not test rendering of each quest, payment interactions or gameplay completion.
