# Offline payment recovery on Forge 1.20.1

Run from Questweft with Java 17 and Python 3. Use only disposable worlds. After accepting the Minecraft EULA, run the following command with an unused absolute output directory. Omit the case names to run all nine.

    HAND_IN_EULA=true bash tools/forge-1.20.1/hand-in/run.sh /tmp/weft-1201 events before removed credited xp claim split party repeat

The script uses the standalone Forge module's pinned dependencies and Gradle wrapper. The opt-in source tree disables JAR outputs. Each case has a private server directory, configuration, flat seed and save. Only one dedicated server runs at a time, on 127.0.0.1:25681. The players are Forge FakePlayers with Java name-based UUIDs from OfflinePlayer:WeftA, OfflinePlayer:WeftB and OfflinePlayer:WeftC. Restarts load player files. No network client connects. The operator checks call the journal directly.

| Case | Checkpoint | First reload, bread / personal / team / XP |
| --- | --- | --- |
| before | Pending receipt created | 8 / 0 / 0 / 0 |
| removed | Player saved, prior to team credit | 5 / 3 / 0 / 7 |
| credited | Payment returned | 5 / 3 / 3 / 7 |
| xp | Personal award in memory, before player save | 8 / 0 / 0 / 0 |
| claim | Native shared award in memory | 5 / 0 / 3 / 0 |
| split | Native award forced into player file only | 5 / 0 / 3 / 7 |

These cases require exits 71, 0 and 0. Inspect HAND_IN_LEDGER and HAND_IN_RECEIPT for each phase. Final balances are five bread, three team units and seven XP, plus three personal units for the personal cases. The script checks the saved inventory, team counter, XP and shared claim flag independently for each phase. The disk decoder expects this exact one-stack fixture.

The party case has two forced exits followed by recovery and verification. Three members each submit one and then two bread via the personal command. The first finisher must receive exactly seven XP, with a single team claim and no operator action. The test checks that FTB Quests clears the current player after each command. The third leaves while offline, retries against the wrong team, then rejoins and recovers. A separate forced exit persists team credit in the quest completion callback. That ambiguous receipt requires an operator decision.

The events case exercises a nested native claim, cancellation and reduction of personal and shared awards, and pending-receipt protection after reward and quest edits. FTB Quests 2001.4.22 marks the claim before invoking the reward and has no ClaimRewardEvent.Pre. The fixture resets that flag inside the Forge XP callback, attempts the nested claim and restores the original timestamp. Four altered payouts must remain pending. The test does not simulate an unavailable pre-claim veto.

The repeat case uses three fresh server processes on one world. Two teammates submit the same payment ID on one tick. The server checks the automatic seven-XP payout, reset and empty open journal immediately after each command, before trying a manual claim. The second process replays the first ID before paying with a new ID. The third retries both IDs. All three must exit normally. See the [saved-state checks](../../../docs/evidence/1.20.1/auto-repeat/README.md).

## Optional dedicated receipt benchmarks

Run the [journal seed tool](../receipts/run.sh) from Questweft with Java 17. Use its printed directory on the same filesystem as the new disposable worlds. These cases use hard links to the synthetic numbered receipt and guard files. Never point this at game saves. The test leaves all seeded operations untouched and uses two fresh IDs for the payment and XP grant.

```sh
bash tools/forge-1.20.1/receipts/run.sh
# D is the printed forge-1.20.1/build/receipt-load.* path.
HAND_IN_RECEIPTS="$(realpath "$D")" HAND_IN_EULA=true \
  bash tools/forge-1.20.1/hand-in/run.sh build/hand-in-load-new load10000 load100000
```

Each launch measures the first delivery command and the first native reward call separately. The second player retries the claim. The saved inventory, XP, repeat count and two newly settled receipts are checked outside the timed region. See [dedicated results](../../../docs/evidence/1.20.1/review/dedicated.md).

## Optional manual reward reduction

```sh
HAND_IN_EULA=true bash tools/forge-1.20.1/hand-in/run.sh build/hand-in-reduced-new reduced
```

A real Forge XP event cuts a manual team award from seven to three. The repeatable quest resets, but both teammates' new payment IDs and a linked provider must stay blocked while the grant is pending. The [three-process regression](../../../docs/evidence/1.20.1/review/reduced.md) includes a controlled repair and a second cycle.

The optional transfer case adds two forced exits, offline ownership change, solo refusal, rejoin, disbanding, recreation and a manual refund followed by a void. See the [four-phase procedure](../../../docs/evidence/1.20.1/review/transfer.md). Run in a private build directory when testing other profiles concurrently.

## Automatic item and mixed team payouts

```sh
HAND_IN_EULA=true bash tools/forge-1.20.1/hand-in/run.sh build/automatic-claims bonus item mixed repeat reduced
```

Use a fresh directory. The bonus case uses one process. Each other case launches three server processes on its own disposable world. The item and mixed cases check player NBT, team repeat count and receipt stages after every stop. See [automatic rewards](../../../docs/evidence/1.20.1/review/items.md).
