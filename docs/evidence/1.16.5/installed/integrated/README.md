# Integrated Forge 1.16.5 client

The [installed Forge launcher](../client/README.md) ran in Singleplayer using the latest [five release builds in this run](mods.sha256), including the newer core, AE2 and Refined Storage builds. All 15 mod JARs matched their pre-launch hashes after shutdown. A new copy of the [combined server world](../combined/restart.txt) supplied the flat terrain and six chapters. It had no pre-existing player files.

The [integrated server and client](client.txt) loaded 26 quests and synchronized 11,975 bytes and 61 FTB objects. From the survival inventory the player opened the book, expanded the [chapter list](chapters.png) and selected First workshop. The [First ingots tooltip](first-ingots.png) showed the iron ore input, ingot output and zero of two progress at 800×480 with GUI scale 2. No commands, editor mode or test hooks were used. The same two offline authentication and missing icon errors occurred as in the dedicated-client test.

The world stayed active during browsing. A slime killed WeftA. After respawning, the player used Save and Quit to Title and then Quit Game. All four dimensions saved and the process exited with code zero. The [saved host data and deterministic player file](save.txt) both showed 20 health and the [chapter hashes](chapters.sha256) matched the previous saves. This covers startup, real menu interaction and shutdown. It does not establish objective completion.

## Reproduction

Use the [preparer](../../../../../tools/forge-1.16.5/installed/integrated.py) with a stopped, unplayed six-chapter server from the combined test, the isolated installation and client.json from the [packaged connection setup](../client/README.md), and a RELEASES directory containing only the five production JARs. The new game directory must be unused. Run inside a graphical session. This run used a private 800×480 Xvfb.

```sh
python3 -Bu tools/forge-1.16.5/installed/integrated.py \
  "$SERVER" "$OFFLINE_INSTALL" "$CLIENT_JSON" "$RELEASES" "$NEW_GAME"
```

Select Singleplayer and open the world named world. Press E and click the book in the upper left, then the left arrow. Select First workshop and click the iron ingot. Hover over the task, return to the game and save through the pause menu.
