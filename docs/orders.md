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

This guard lasts one server tick. It cannot recognize an event replayed with a different token or after a restart. Providers must suppress retries and use their own persistent transaction identifiers for asynchronous delivery. Each player command is a new offer, so another valid command can spend more items on an unfinished order.

Inventory saves, quest progress and reward claims are separate writes. A crash between writes can leave a payment or reward out of sync. Stop further payments for that order, back up the affected world, compare the player's inventory with team progress and reward state, and reconcile any discrepancy once. Restore player data, team data and world state together if rolling back. Avoid automatically retrying an uncertain debit.
