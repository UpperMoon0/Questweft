# Interrupted personal payments on a disposable dedicated server

Use Java 21, Minecraft 1.21.1 and a prepared NeoForge 21.1.240 server with an accepted EULA and these runtime JARs in `mods`.

| Dependency | Version |
| --- | --- |
| Architectury | 13.0.11 |
| FTB Library | 2101.1.41 |
| FTB Teams | 2101.1.12 |
| FTB Quests | 2101.1.42 |

From the Questweft checkout, build the ordinary core, then run the script with a fresh output directory. No paid account or sign-in is required.

```bash
./gradlew :neoforge-1.21.1:build --max-workers=2
tools/hand-in-server/run.sh /path/to/prepared/server \
  neoforge-1.21.1/build/libs/questweft-neoforge-1.21.1-0.0.1.jar \
  /tmp/disposable-hand-in
```

Optionally append selected case names, e.g. `removed credited`. The script symlinks the server libraries, copies the selected dependencies and adds the test subscriber to a disposable copy of the core JAR. Never distribute this copy. The test uses a loopback listener on port 25681, deterministic NeoForge FakePlayers WeftA and WeftB and separate FTB TeamData objects keyed by their offline player IDs. Only the payer is saved and loaded. The second identity attempts a replay. There are no network clients.

Each case uses an independent save and three sequential processes. The initial server saves eight bread, zero individual and team progress and zero XP. It starts an offer of three bread worth seven personal XP, then terminates with exit 71 at the selected boundary. The next server loads disk state, compares against the fixed ledger below, reconciles and attempts a replay. The last server reads the resulting balances again.

| Case | Exit point | Expected first reload, held / personal / team / XP | Recovery |
| --- | --- | --- | --- |
| before | Receipt written, prior to the mutation of player data | 8 / 0 / 0 / 0 | Verify no debit, void and submit fresh operation |
| removed | Player save event after successful file replacement and before FTB credit | 5 / 3 / 0 / 7 | Resume the same operation, restoring only the team milestone |
| credited | Hand-in returned successfully | 5 / 3 / 3 / 7 | No mutation |
| xp | Inside personal XP payout, before the player save | 8 / 0 / 0 / 0 | Verify no debit, void and submit fresh operation |

Each successful case finishes with 5 / 3 / 3 / 7 and zero rival team credit. Inspect `HAND_IN_LEDGER`, `HAND_IN_RECEIPT`, `HAND_IN_HALT` and `HAND_IN_PASS` in the per-process logs. The operator simulation calls the journal directly after verifying the saved baseline. Actual permission dispatch, party membership changes while disconnected, network reconnects, native FTB reward claims, arbitrary external inventories and other ports require separate checks.

[Observed balances and receipt markers](results.txt) include all four interrupted runs and both reloads of each world.
