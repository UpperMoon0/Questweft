# Interrupted hand-ins and XP claims on a disposable dedicated server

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

Optionally append selected case names, e.g. `removed credited`. The script symlinks the server libraries, copies the selected dependencies and adds the test subscriber to a disposable copy of the core JAR. Never distribute this copy. The personal tests use a loopback listener on port 25681, deterministic NeoForge FakePlayers WeftA and WeftB and separate FTB TeamData objects keyed by their offline player IDs. Only the payer is saved and loaded. The second identity attempts a replay. There are no network clients.

Each personal case uses an independent save and three sequential processes. The initial server saves eight bread, zero individual and team progress and zero XP. It starts an offer of three bread worth seven personal XP, then terminates with exit 71 at the selected boundary. The next server loads disk state, compares against the fixed ledger below, reconciles and attempts a replay. The last server reads the resulting balances again.

| Case | Exit point | Expected first reload, held / personal / team / XP | Recovery |
| --- | --- | --- | --- |
| before | Receipt written, prior to the mutation of player data | 8 / 0 / 0 / 0 | Verify no debit, void and submit fresh operation |
| removed | Player save event after successful file replacement and before FTB credit | 5 / 3 / 0 / 7 | Resume the same operation, restoring only the team milestone |
| credited | Hand-in returned successfully | 5 / 3 / 3 / 7 | No mutation |
| xp | Inside personal XP payout, before the player save | 8 / 0 / 0 / 0 | Verify no debit, void and submit fresh operation |

Each successful case finishes with 5 / 3 / 3 / 7 and zero rival team credit. Inspect `HAND_IN_LEDGER`, `HAND_IN_RECEIPT`, `HAND_IN_HALT` and `HAND_IN_PASS` in the per-process logs. The operator simulation calls the journal directly after verifying the saved baseline. These four cases cover personal payouts. They do not exercise command permissions, network reconnects or arbitrary external inventory providers.

[Observed balances and receipt markers](results.txt) include all four interrupted runs and both reloads of each world.

## Shared XP and offline party tests

Use Python 3 and the same installed server and JAR with a fresh output directory. The launcher keeps the server on loopback and runs one JVM at a time. Each case has its own world and quest configuration.

```bash
tools/hand-in-server/run.sh /path/to/prepared/server \
  neoforge-1.21.1/build/libs/questweft-neoforge-1.21.1-0.0.1.jar \
  /tmp/disposable-shared split claim party
```

The `claim` and `split` cases use FTB Quests' native shared XPReward on an exclusive, nonrepeating hand-in. Both debit three of eight bread and finish the team task before the crash. The first process exits inside the XP award, before FTB records the claim. The `split` case forces a player-only checkpoint inside that callback to reproduce a saved payout with a missing claim flag.

On first reload the hand-in must be settled, the XP receipt pending, and the native reward still marked available. Attempts by the original player and a second identity to claim on the same team data must leave the ledger unchanged. The second identity exercises the reward handler directly, outside the client authorization path.

| Case | Bread / team progress / XP on reload | Fixture operator action |
| --- | --- | --- |
| split | 5 / 3 / 7 | Record the existing payout as claimed, save the team, then settle the receipt |
| claim | 5 / 3 / 0 | Void the unpaid receipt and retry the native claim once |

The operator acts only after checking the fixture's independently known initial balances and the single permitted payout. Ordinary XP totals alone cannot prove the source of an award on a live server. The final process requires 5 / 3 / 7, no unresolved receipts and no further award from repeated claims.

[Selected server logs and artifact hashes](shared-results.txt) record the tested builds. The [independent disk check](audit.py) reads the single bread stack, XP total, task count and reward flag directly from compressed player NBT and FTB team SNBT. It assumes this fixture's one-slot, one-task layout. The recorded runs used the disk check on both final worlds and on the unpaid crash checkpoint. The launcher now runs it after each shared claim process.

### Three-member party

The `party` case uses four processes, a real FTB Teams party and three deterministic offline FakePlayers. It creates the party using the FTB Teams API. No network connection is created. The expected exit codes are 71, 71, 0 and 0.

1. Each member starts with twelve bread and pays one, then two, into a personal goal of three. FTB's player context lets the first finisher trigger a single shared seven-XP reward. The fixture requires all six payments to settle without intervention. It checks the exact shared payout, saved flag and empty queue before the next member finishes. The expected balances are nine bread each, team progress three, and XP of seven, zero and zero. The third member pays three toward a separate objective and the process halts after the player save.
2. Before loading that player's save, remove the member from the party through FTB Teams. Recovery on their personal team must keep the receipt pending and both team counters at zero for that objective. Rejoin the original party and restore the milestone without charging again. Pay another three into a third objective. During the FTB quest completion callback, save the team and halt before the journal can record credit.
3. Check that the third member now has three bread and three units on each objective. Recovery must leave the ambiguous DEBITED receipt unchanged. The test operator acknowledges the payment after verifying the saved player and team data.
4. Reload the same world and replay recovery. Check all payments, XP, claim flags, team progress and terminal receipt state again.

## Reward event tests

Run the `events` case by itself with a fresh output directory. It uses a disposable copy of the core JAR containing [RewardEvents](RewardEvents.java). The fixture drives real FTB Teams, FTB Quests and NeoForge events on one dedicated offline server with two FakePlayers.

```bash
nice -n 3 tools/hand-in-server/run.sh /path/to/prepared/server \
  neoforge-1.21.1/build/libs/questweft-neoforge-1.21.1-0.0.1.jar \
  /tmp/disposable-reward-events events
```

- Veto a ready shared XP reward via `ClaimRewardEvent.Pre`. The file count must stay unchanged, with no XP call or claim flag. Remove the veto. During the teammate’s retry, the pre-claim handler immediately attempts to claim the same reward as the first payer. The nested attempt must stop before the pre-claim event fires again. The teammate must collect exactly seven XP and leave no unresolved receipt.
- Cancel a seven-XP personal payout using `PlayerXpEvent.XpChange`, then use another objective to reduce seven XP to three. Each payment must leave three personal units, zero team units and a pending receipt. Attempt recovery twice, then offer a new operation. Check one debit and one XP event per objective.
- Repeat both XP mutations on native shared rewards. Reset the FTB claim flag to exercise the Questweft guard while FTB would allow another claim. Try both members. On the cancelled case change the reward to individual. On the reduced case delete the last hand-in task. Retry both members after each edit and call the original payer's personal TeamData directly. The pending receipt and XP balances must stay unchanged.

The payer starts with 24 bread and ends with nine after five hand-ins. The expected XP balances are six for the payer and seven for the teammate. Four discrepancies must remain open for independent review. The deliberate claim resets and edits exercise handler behavior within one process. Discard this world after testing.

The [first event run](events-v4.txt) exercised the veto, changed XP and pending edits. The [second run](events-v5.txt) added the nested attempt during the successful teammate retry. Both exited successfully. Each evidence file records the candidate JAR hash, the branch base and the exact payment class hashes checked against the disposable copy.

### Repeating both native XP interruptions

At core cf1f1ff use the same prepared server and run the following from the checkout. Choose an unused output directory and reserve port 25681 for all six processes.

```bash
bash tools/hand-in-server/run.sh /path/to/prepared/server \
  neoforge-1.21.1/build/libs/questweft-neoforge-1.21.1-0.0.1.jar \
  /tmp/disposable-native-xp claim split
```

The [complete replay](events-replay.txt) supersedes the partial driver evidence in shared-results.txt. The early launcher was edited during execution and exited with a shell parse error after its assertions. This replay ran the unchanged driver from 903cd25 through exit 0. It includes the raw disk audit at every stop. The first saved balance was zero XP in claim and seven XP in split. Both had zero claim flags. Each second restart verified five bread, three team units, seven XP and one claim flag. The two different operator decisions are deliberate. Neither result justifies automatically retrying an uncertain payout.

The [automatic settlement rerun](party-v7.txt) used the same party scenario with the first manual acknowledgement removed. The initial server stopped after verifying six settled partial payments and one exact shared payout. The next process changed the offline player's team, restored it, recovered and stopped between FTB persistence and journal advancement. Recovery and a final reload passed. The journal-only replay also substituted a truncated, checksum-damaged and swapped receipt in turn. Each fresh index blocked the matching payer and team, allowed 1,000 unrelated reward checks and refused to overwrite the damaged evidence.

The [event rerun](events-v7.txt) used the same payment implementation as the six partial payments. Both shared and personal XP discrepancies remained open under edited terms and retries. A later journal regression test also removes the main record from a disposable test directory, leaving the original guard. The restarted index must identify the missing receipt as damaged and block a new matching payment and any reuse of that operation ID.

The [production command replay](party-command.txt) supersedes the fixture-supplied player context in the previous party run. The six initial installments and the recovery after rejoining the original party now dispatch through Brigadier. Neither the initial command nor recovery may leave an FTB player context installed. The same inventory, personal progress, shared XP and restart assertions passed. The intentionally interrupted team credit still needs acknowledgement because the callback never returned.
