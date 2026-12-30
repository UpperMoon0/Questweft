# Player hand-ins and rate records

## Pay each player individually

Choose **Personal hand-in** for an order that every member can finish independently. Set an exact output item, quantity, batch count, primary or linked scope and optional XP (0–1,000,000 points). Leave rate, input, recipe and sustained settings off. The team's first link must be loaded and authorized. Use a separate quest without task sequencing if everyone should remain eligible after the first completion.

For example, set three bread and seven XP. In survival or adventure mode, hold two bread and run `/questweft personal 6A04000000000007 2`, then hold one more and run `/questweft personal 6A04000000000007 1`. Replace the example ID with the task ID from your editor. Check `/questweft status 6A04000000000007` for your own count. Overpayments are rejected in full.

FTB Quests displays the highest individual contribution reported to that team. Contributions of one and two show two. A player who reaches three receives seven XP once, and the other player can still finish. Ordinary rewards attached to the quest follow FTB's shared completion rules. Leave them empty for a strictly individual payout.

The server stores the receipt in the player's persisted data under the task ID. It follows the player across team changes. Resetting the shared bar or repeating the quest does not clear receipts. Use a fresh task ID for a new order or a change to the item, quantity, batches or XP. Existing receipts with changed terms block further payment. Use the ordinary hand-in for repeating team contracts.

The inventory, personal receipt and XP share a player save. The FTB milestone is saved separately. After an interruption compare player receipts with team progress before correcting the shared bar. Restoring only one file can undo a debit or leave a stale milestone. Restore a consistent backup of all affected data.

## Hand in 32 loaves

1. Add **Hand in items** in FTB Quests. Choose bread as the exact item, 32 units, one batch and the primary link. A blank item disables payment. Matching uses the registry ID and ignores custom names and components.
2. Tell players to link a block entity with the linker and check the first entry in `/questweft links`. It serves as the team's order terminal. An ordinary linked chest works. It must stay loaded and authorized. No machine integration or script is needed.
3. In survival or adventure mode, hold the bread in the main hand and enter `/questweft deliver 12`. Exactly 12 items are **permanently consumed**. The remaining 20 may come from another team member. The command is a remote hand-in. It does not move goods into the chest or verify any route.
4. Enter `/questweft deliver 20` to finish. An offer of 21 at this stage consumes nothing. Creative and spectator players, insufficient stacks, unloaded terminals, locked tasks, missing links and multiple eligible orders for the same item prevent payment. Stagger identical orders using dependencies. The command always targets the first link even if the task permits all links.

For a crafting objective use production. For railroad freight use Create's route-specific task. For a custom terminal use the [exclusive provider API](api.md). The core's item delivery event remains available for providers reporting goods they have already consumed.

## Record the team’s best minute

Choose item production, set output to `minecraft:iron_ingot`, use 100 units, one batch and a 1,200-tick window. Enable **Keep best rolling quantity** and leave sustained time and consecutive periods off. Link the furnaces. Smelt 80 ingots in one minute, wait a minute, then smelt 25. The best stays at 80. A further 75 inside the second window completes the task. No expired items contribute to that window.

The upward arrow identifies a best-window task. FTB saves the best partial result, capped at the goal. Questweft stores the still-active buckets separately. A reset clears the record. Changing targets or filters requires a quest reset. Simultaneous events from different eligible sources contribute to one team record. A rate is measured in game ticks. One minute is 1,200 ticks at 20 TPS.

## Inspect an order

Use `/questweft status 6A04000000000006` with the processing task's hexadecimal ID. Copy the task ID from the quest editor, or include a command in the quest description. Use the actual ID assigned to the task, not its parent quest ID. The [example fragments](../examples/orders.snbt) use modern IDs. Create legacy tasks in the editor and use their own IDs.

The command reads only the caller's FTB team. It reports cumulative credit, fixed-period credit, current rolling credit, best credit or sustained ticks as applicable. Rolling numbers are credited quantities capped at the objective. An empty window can indicate inactivity or expired events. Check the selected scope and links before changing a filter. The command never polls an unloaded machine, changes progress or claims rewards.

## Duplicate notifications and recovery

A server tick gives each attributable operation token one team. The token is compared by Java object identity. A machine can report several kinds of evidence with that token, each once. A payment reserves the entire token, even on refusal. A normal event and a payment cannot share a token, in either order. Notifications submitted during the debit callback are ignored. Issue a fresh token for a new offer after checking its source again.

This guard lasts one server tick. It cannot recognize an event replayed with a different token or after a restart. Providers must suppress retries and use their own persistent transaction identifiers for asynchronous delivery. Without an explicit operation UUID, each player command is a new offer. See the NeoForge operation receipts below.

Inventory saves, quest progress and reward claims are separate writes. A crash between writes can leave a payment or reward out of sync. Stop further payments for that order, back up the affected world, compare the player's inventory with team progress and reward state, and reconcile any discrepancy once. Restore player data, team data and world state together if rolling back. Avoid automatically retrying an uncertain debit.

On Forge 1.20.1 a [repeatable team order](evidence/1.20.1/auto-repeat/README.md) with three bread, seven automatic XP and zero cooldown reset after each payment. Reusing a settled operation ID after restart earned no additional XP. A new ID placed another order. The fixture used two server-side test players on one team. Check your own reward and cooldown settings before enabling repeats.

### NeoForge operation receipts

The command and recovery flow applies to NeoForge 1.21.1 and 26.1.2. File paths and integrated host details below describe 1.21.1. For 26.1.2, follow the [player and JSON5 storage notes](../neoforge-26.1.2/README.md#receipt-recovery).

For a payment you may need to replay, generate a unique random UUID **before** sending it. Keep the UUID and original command in an independent ledger. For example, send one of the following commands, replacing the example UUID with your own.

```text
/questweft deliver 3 15b8b51c-9667-4dd7-8e08-c67b26631ed8
/questweft personal 6A04000000000007 1 a7ea185b-4417-4678-958d-41cc19cc2d41
```

Omitting the UUID generates a new offer each time. A UUID is consumed once the server records a valid offer. Reusing it across players, teams or tasks cannot charge again. Invalid offers rejected before recording can become valid later. If the server stops, resend only the exact original command with the original UUID. Never generate a replacement UUID to retry.

The world stores one receipt per recorded operation in `questweft/hand-ins`. Retain these files with the save, including void and settled receipts. They prevent replay. The first journal lookup after startup rebuilds the list of blocked orders. Each operation also has a separately checksummed `.guard` file containing its original pending request. Keep both files. The index creates guards for intact older receipts on first load. If a receipt is damaged, the guard keeps the matching task or reward blocked for the original team or payer. It never proves a debit, a grant or permission to resume. Other rewards continue. A receipt with no trustworthy guard, including damage before migration, requires restoring a consistent backup. The server caches that index failure until restart. Operator listings label a missing or unreadable receipt with a valid guard as DAMAGED. Never infer the stage from the guard. Restore consistent evidence before resuming or resolving it. Each accepted player payment synchronously checkpoints the payer before updating team progress and reads back the save files. Include these costs in capacity tests.

| Stage | Evidence and action |
| --- | --- |
| PENDING | The request was recorded before the debit callback. The callback might already have removed items. If the payer's saved debit marker and terms match, the original team and progress still match, and eligibility is intact, replay can restore the missing team milestone once. This never charges or awards personal XP again. |
| DEBITED | The player's saved marker or a provider callback confirmed removal. Updating FTB may already have triggered other mods. Check the original team before correcting anything. |
| CREDITED | The progress callback returned. Check team persistence, provider state and any automatic rewards. A verified native shared XP auto-claim settles with the completing payment. The server requires exact XP, the persisted FTB claim and the saved task milestone. If an eligible automatic reward lacks proof, review the completing payment. Later personal contributions to that completed milestone do not retrigger this check. A successful external callback alone cannot prove durable provider state. |
| SETTLED or VOID | The receipt is final. A second resolution has no effect. Settling a player hand-in confirms the hand-in only. Later manual FTB reward claims use separate saves. |

An open player receipt blocks fresh offers on the same task for the original team or payer, even after a party change. An interrupted external callback blocks that team's task until reviewed. A CREDITED external receipt permits subsequent distinct operations. A provider that needs restart protection must supply a stable UUID token. An ordinary object has only in-tick identity. A false callback result asserts that nothing changed. Throw on uncertain removal and stop submitting further offers. The server may throw an unchecked I/O exception if the journal fails after provider removal.

### Native team XP claims on NeoForge

A shared FTB XP reward on a quest containing a hand-in has a separate receipt. Its item field is `shared_xp`, the task field holds the reward ID, the amount is XP and the prior value is the completion count. The receipt starts after FTB's pre-claim event approves the native payout. A veto creates no receipt, so a teammate can retry. An outstanding receipt still blocks the original team or payer for the same reward ID after a task is removed or reward scope changes. A pending claim blocks all team members from repeating it. A successful payout saves the player and verifies both the XP snapshot and FTB claim or repeat count before settling. For an integrated host the checkpoint saves the world and requires the marker in `level.dat` → `Data.Player`. A different or missing host record leaves the receipt open even when the player file looks current.

The server compares the actual XP delta and saved total with the approved amount. A cancelled or reduced award leaves the operation open. Personal payments with a discrepant XP snapshot withhold the team milestone. FTB can record a shared claim even when an event reduced the payout. Check both balances against the original ledger before reconciling. No automatic top-up occurs.

If XP was paid but FTB still offers the reward, keep the claim blocked. Verify the payout against the pre-claim balance, restore the original team's FTB claimed flag or repeat state through the responsible system, and save it before settling. The operator command checks for that saved FTB record. If independent evidence proves no payout and FTB still offers the reward, void the interrupted claim before one fresh claim. Do not void an uncertain claim. The [dedicated fixture](../tools/hand-in-server/README.md) exercises the two outcomes. Custom reward subclasses, item rewards and individual FTB claims remain outside this guard.

### Operator review on NeoForge

1. Pause further payments and rewards on the order. Back up the complete save. Run `/questweft receipts` from the console or with permission level 2. It lists open operation IDs, payer or provider, original team, quest, task, offer and prior team progress.
2. Compare your pre-payment ledger with the player's `playerdata/<uuid>.dat` (for an integrated host, `level.dat` → `Data.Player`), the original team's `ftbquests/<team>.snbt` and the provider log for this exact operation. The latest player checkpoint records `NeoForgeData.questweft:last_debit`. Later payments can replace it. Check inventory, individual units, XP, team progress, repeat resets and claimed rewards separately. Never substitute the payer's new team.
3. Leave ambiguous cases open. If no debit occurred or the transaction was fully reversed, run `/questweft receipts <uuid> void`. If independently verified evidence shows a missing debit, credit or payout, first reconcile it once through the responsible system, record the correction in the ledger and verify the resulting balances. Only then run `/questweft receipts <uuid> settled`. Both commands only acknowledge the result. Neither changes inventory, progress or rewards.
4. Repeat the listing after a restart. No settled or void receipt should reappear. If receipts are damaged, restore the journal and affected saves from a consistent backup. Do not delete individual receipt files.

This procedure handles interruptions across separate saves. It cannot prove external inventory persistence, guarantee atomic native FTB reward claims, or protect against independent file restores. Check the corresponding port documentation for Forge coverage.

The [dedicated restart fixture](../tools/hand-in-server/README.md) checks personal payments with server-side test players and records inventory, individual progress, team progress and XP across process exits. Use the separate [loopback profile](api.md#account-free-multiplayer-checks) for networked clients.
