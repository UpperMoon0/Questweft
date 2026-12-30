# NeoForge 26.1.2 pantry import

The [server and client record](verification.txt) pairs two server starts with a fresh client joining after restart. The [SHA-256 manifest](runtime.sha256) covers the installer, deployed mods and the client-only capture helper. Both endpoints used the same packaged Questweft 0.0.1 files, FTB Quests 26.1.2.10 and Refined Storage 3.5.0. Only Core and Refined Storage have builds on this target. The upstream mods match the [dependency record](../../26.1.2/review/import.sha256). The older Questweft and test helper entries in that record were excluded.

The [saved chapters](saved) are the native server output. Their hashes matched across both shutdowns. The shared verifier compares these files with the original examples.

## Native editors

- [Bread inventory (6110000000000011)](6110000000000011.png)
- [Iron production (6110000000000012)](6110000000000012.png)
- [Compound (6110000000000013)](6110000000000013.png)
- [Refined Storage stock (6150000000000011)](6150000000000011.png)

## Repeat in disposable directories

1. Use Java 25 and NeoForge 26.1.2.76. Install the server and prepare a separate client using the same installer and the [client profile tool](../../../../tools/installed-1.21.1/client_profile.py). Match the mod hashes above. Keep the client free of chapter files.
2. Copy the matching [example inputs](../examples.sha256) from each repository’s `examples/json5/` into the server’s `config/ftbquests/quests/chapters/`. Seed the empty book with [data.json5](../../../../tools/repeat-26.1.2/data.json5) in the parent directory. Use a new flat world with seed 123456789. Restrict the offline server to `127.0.0.1:25826` with secure profile enforcement off, peaceful difficulty, view distance 2 and simulation distance 3. Accept the game EULA before launching.
3. Launch with `java @libraries/net/neoforged/neoforge/26.1.2.76/unix_args.txt nogui`. Run `save-all flush`, then `stop`. Preserve the chapters and restart on the same world without recopying. Compare each saved directory with `python3 ../compare.py /path/to/sibling-checkouts /path/to/chapters json5` from this evidence directory. The comparison checks parent IDs and every explicit task scalar. FTB may expand defaults and reorder chapters.
4. Compile [Pantry.java](Pantry.java) with `javac -proc:none` against this port’s matching Minecraft, NeoForge and FTB classpath. Package the compiled classes and [descriptor](neoforge.mods.toml) at `META-INF/neoforge.mods.toml` into a test JAR on the client only. Supply the JVM option `-Dpantry.ids=6110000000000011,6110000000000012,6110000000000013,6150000000000011`. Use offline name `PantryTest`, UUID `bf966fb1-f05d-35df-82b1-53f86de01b80` and `--quickPlayMultiplayer 127.0.0.1:25826`.
5. Inspect the PNGs in `screenshots/` and the console markers. The helper selects each synced chapter, invokes the task’s native edit callback, captures the framebuffer and closes without applying edits. No synthetic screen or locally constructed task is used. Stop the client and flush and stop the server again.

The private display used software rendering, GUI scale 2 and a silent client. Offline services and unused resource packs can log warnings. These checks cover loading, sync and editor display. They do not exercise reward payments, live machinery or manual editing and saving.
