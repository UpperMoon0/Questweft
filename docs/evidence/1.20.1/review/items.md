# Automatic team item and XP rewards on Forge 1.20.1

FTB Quests 2001.4.22 can erase a claim when its last automatic reward resets a repeatable quest inside the original hand-in. Native team ItemReward now uses the same durable claim protocol as XPReward. Before marking a claim, reserve a receipt keyed to the payer, team, quest and reward. After delivery, check the exact tagged inventory count in memory and in the player's save, the unique operation marker and the saved claim or single repeat increment. For random bonuses the hook observes every split of the actual roll. The exact total must match both the live and saved inventory deltas. A failed confirmation remains open. Changing the reward ID does not release the fence.

For uncertain delivery, inspect the player inventory, drops, team ledger and receipt before [operator reconciliation](README.md). A player save cannot prove delivery to the ground or an external container. This protocol covers FTB's native team item and XP grants. Third-party reward implementations require their own proof.

## Reproduce

Use the [hand-in runner](../../../../tools/forge-1.20.1/hand-in/README.md#automatic-item-and-mixed-team-payouts) and compare [server and stopped-world checks](items.txt). Each fixture uses two deterministic offline server players, same-tick ordered attempts and explicit retries. Each starts with eight bread per player. The payer spends three bread per cycle. The next process replays the old ID before a second payment and the third verifies both IDs again after restart. The runner checks payment progress and the open journal before manual retries. The disk audit separately checks inventory, XP, completion counts and receipt stages.

| Automatic reward | First stop | Second stop and verification boot | Settled receipts |
| --- | --- | --- | --- |
| Two apples | 5 bread, 2 apples | 2 bread, 4 apples | 4 |
| Two apples plus seven XP | 5 bread, 2 apples, 7 XP | 2 bread, 4 apples, 14 XP | 6 |

The teammate retained eight bread and received zero apples and XP. Each cycle recorded one completion and reset progress to zero. The item-only cycle has one debit and one grant. The mixed cycle adds one XP grant.

## Partial delivery and replacement IDs

The [separate bonus case](bonus.txt) is a manual team claim with 62 apples in the only stack with space for apples. FTB's ItemReward.claim rolls two base apples plus one bonus, then calls Architectury ItemStackHooks.copyWithCount for each split. ItemGrant observes the count argument without changing it. The player retained two apples and the server wrote a one-apple entity owned by the payer. Checking only the configured minimum would have falsely settled the receipt. The independent disk checker reads the entity region, inventory slot and receipt. Neither a teammate's new payment nor a replacement reward is allowed through an unresolved quest-level payout fence. Resolve uncertain claims only after checking the external effect. The receipt's amount is the configured base, not a record of the roll.

The payment sources matched the normal build. The isolated fixture predates the unrelated c068f63 measurement label change. The isolated runner used loopback port 25682 for the bonus, item and mixed cases. The unchanged command defaults to 25681. The [XP-only and reduced manual checks](items-xp.txt) ran on 25681 before the later item split observer and direct replacement claim guard. No account or remote server was involved.
