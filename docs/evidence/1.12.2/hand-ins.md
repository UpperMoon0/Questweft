# Reconciling interrupted hand-ins on Forge 1.12.2

This procedure targets Questweft 0.0.1 on Forge 14.23.5.2864 with FTB Quests 1202.9.0.15 (3156637), FTBLib 5.4.7.2 (2985811) and Item Filters (3003364). See [issue #11](https://github.com/UpperMoon0/Questweft/issues/11).

## Before paying

Record the payer UUID, original FTB team UID and ID, quest and task IDs, initial inventory, individual units, team progress, XP balance and any FTB claims. Choose a fresh UUID per offer and retain the exact command alongside that ledger. For example, with your own task and UUIDs, use one of these forms.

```text
/questweft deliver 3 15b8b51c-9667-4dd7-8e08-c67b26631ed8
/questweft personal 6a040007 1 a7ea185b-4417-4678-958d-41cc19cc2d41
```

Omitting the UUID creates a new offer each time. An invalid offer rejected before journaling can become valid later. Providers should pass a persistent UUID to `Processing.surrender`. An ordinary object provides only same-tick identity. A false callback result asserts that nothing was removed. On uncertain removal throw and stop further offers.

## Recovery

1. Pause payments and claims. Back up the entire save, including all files under `questweft/hand-ins/`. Every recorded operation, even a refusal or void, reserves its UUID permanently.
2. Use the console or permission level 2 to run `/questweft receipts`. Compare open entries to the original ledger. A shared XP entry names the reward in the task field, XP in the amount field and the payer's initial XP in the before field. An item entry records the team's prior progress.
3. Check `playerdata/<uuid>.dat` or, for the integrated host, `level.dat` → `Data.Player`. Inspect `Inventory`, `XpTotal`, `ForgeData.questweft:last_debit`, `ForgeData.questweft:last_terms`, `ForgeData.questweft:expected_xp` and `ForgeData.PlayerPersisted`. Later saves can supersede markers. Check the original team's `data/ftb_lib/teams/<id>.dat` for its UID, and `data/ftb_lib/teams/ftbquests/<id>.dat` for `Tasks` and `ClaimedTeamRewards`. Legacy FTB can copy progress on team changes. Inspect both teams before reconciling.
4. For a recorded player payment, replay only the original command with its UUID as the original payer. A matching PENDING debit marker, payment terms, XP check, team, eligibility and prior progress allow restoration of the milestone once. Recovery skips inventory removal and personal XP. A later stage or mismatched evidence needs review. A fresh offer for the same task is blocked for the original team or payer while unresolved.
5. Leave ambiguous receipts open. If no debit occurred or every side effect was fully reversed, run `/questweft receipts <uuid> void`. Otherwise correct verified discrepancies exactly once in the responsible system and document each adjustment. Verify balances again before running `/questweft receipts <uuid> settled`. Both commands only acknowledge evidence. Neither edits balances or replays the operation.
6. Restart and repeat the listing. Replaying a final UUID cannot create a new charge. Restore damaged saves and receipts together from a consistent backup.

## Limits of the evidence

PENDING precedes the debit callback. DEBITED precedes the FTB progress callback, which may invoke other mods. CREDITED means that callback returned. Check any automatic awards before resolving. A provider's successful callback alone cannot prove its inventory persisted. A CREDITED provider receipt allows distinct installments while retaining its replay guard. Check the provider's own ledger before any correction.

Native manual and automatic shared XP through `ServerQuestData.claimReward` on hand-in quests have separate receipts. FTB marks the shared claim or resets a repeatable quest before giving XP. Verify the player's `XpTotal` and `ForgeData.questweft:last_shared_xp` independently. If XP was paid, restore a missing original FTB claim before settlement. For a final repeatable reward, FTB clears claims and task progress without a persistent completion counter. Verify the reset and payout against the independent ledger. Never void a paid claim that could be offered again. An interrupted, cancelled or modified payout receives no automatic top-up.

Individual FTB claims, XP levels, third-party reward subclasses, item rewards and direct automation outside that FTB method have no shared XP guard. Player and team checkpoints are separate synchronous saves. Include their cost in performance testing. This procedure describes implementation behavior and operator checks. It does not certify live crash coverage.

## Damaged files and automatic XP

Preserve both the .receipt and .guard files. Each guard has its own header and checksum. It identifies the scope of a damaged or missing receipt so that the console can list DAMAGED operations while unrelated offers continue. A guard can only block a retry. Restore the original receipt from a consistent backup before attempting reconciliation. If neither record can identify the affected offer, the journal refuses new operations until repair and restart. Old receipts receive a guard when first indexed.

A native automatic team XP reward can settle with its payment if the callback confirms the exact player XP change and the FTB claim, the separate XP receipt settles, and the original payment progress is durable. A repeat reset, unverified automatic award or ambiguous player save still needs review. See the [live payment check](repairs/README.md).
