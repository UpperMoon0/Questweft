# Building a quest players can verify

## Start with one barrel

1. Install the same core build and dependencies on both sides. Use a copy of the world. Place a barrel on modern Minecraft or a chest on 1.12.2.
2. Combine a compass, redstone and an ingot in a crafting grid. Use iron on Forge 1.12.2 and 1.16.5 and copper on the other targets. Use the linker on your block. Run `/questweft links` to confirm the first link.
3. As a quest editor, add the item stock task, select the primary link and enter `minecraft:bread`. Use minimum 64, duration 1200 and grace 40. Save the task, reopen it and confirm all fields. Give the quest a player-facing description such as “Keep 64 bread in the linked pantry for one minute. You have two seconds to refill it.”
4. Test at 20 TPS. Start with 64 bread. Removing a loaf for 30 ticks pauses the timer. Replacing it resumes the timer. Removing a loaf for 41 consecutive measured ticks resets the streak. A missing reading ends the streak immediately. Leave grace at zero for strict operation.
5. Confirm another team cannot earn progress from that link. Claim conflicts, unloaded targets and invalid filters can all prevent observation. Check the [scope table](scopes.md) before expanding the search.

![Example with a 128 bread target, 1200 ticks and 40 ticks of grace](grace.png)

## Choose the evidence

| Quest text | Suggested configuration | What the player must know |
|---|---|---|
| Keep a shared pantry stocked | Item stock, LINKED, SUM, minimum 64 | Link each barrel and keep the selected chunks loaded |
| One teammate carries 16 apples | Item stock, PLAYER, minimum 16, filter `minecraft:apple` | One online member must hold all 16. Completion belongs to the team |
| Keep 4 buckets of water | Fluid stock, minimum 4000, filter `minecraft:water` or `water` on 1.12.2 | Use a tank exposing a fluid capability |
| Charge a reserve | Energy stock, minimum 100000, filter `@up` | The upper face must expose stored FE |
| Maintain an installed machine | Infrastructure, exact block ID, minimum 1 | Presence alone gives no evidence that the machine runs |
| Mill wheat 100 times in a minute | Create milling, input `minecraft:wheat`, 25 operations, 4 batches, 1200 tick window | A burst can meet a rolling count. Outputs per operation can vary |
| Keep making 100 ingots per minute for five minutes | Item production, LINKED, output `minecraft:iron_ingot`, 100 units, one batch, 1200 tick window, sustain 6000 | Keep the trailing minute above or at 100 units throughout. The furnaces must actually smelt the ingots |
| Transfer 64 loaves through a hopper | Items transferred (gross), SINGLE, output `minecraft:bread`, 64 units, one batch | Link the pushing hopper. A full destination pauses transfers. Circulating loaves count each time |
| Complete two of three milestones | Compound objective, three distinct task IDs, required 2 | Put the milestones in other quests. They can occur at different times |

See [hand-ins and rate records](orders.md) for the delivery command, order status and peak measurements. Use [contracts](contracts.md) for payout and renewal rules. Use the matching integration guide to confirm a callback exists on your version.

## Select one face

Use the item picker to replace a stock ID, or the block picker to choose infrastructure with a block item. The processing editor offers item choices for ingredient and result fields. For fluid stock, 1.20.1 and later also have a fluid picker. A choice replaces the corresponding typed ID when saved. Empty choices leave text intact. Use the text field to clear a filter or supply a registry ID without a matching item. A stock choice keeps the face suffix, including an invalid suffix you still need to correct. Quantities and stack metadata in a picker do not change the objective.

The item, fluid and energy stock filters accept an optional suffix. Use `minecraft:bread@north`, `minecraft:water@down` or simply `@west` for any resource exposed on the west face. Directions are world directions. Choose one of up, down, north, south, east or west. An empty suffix or unknown direction gives no valid reading. With no @ sign the core requests the unsided capability. A vanilla chest uses local slots so a double chest still requires both halves. Player inventories, infrastructure, processing events and integration filters use their own formats.

Never add the six faces together. They often expose the same storage. The same caveat applies to multiple proxy blocks pointing to one network. Use the integration's network task when available. For upper bounds prefer explicit links and avoid proxies. Area and claim totals change when chunks unload.

## Configure a duration

Duration and grace use server ticks. Grace allows up to 72000 consecutive observed misses. It pauses a positive duration streak and gives no credit for a miss. A qualifying tick clears the miss count. Zero duration uses snapshots and ignores grace. An unavailable reading, a changed source set or a gap in sampling breaks continuity. PLAYER can pause during a miss when the same player remains the sole eligible member. With multiple members, a change in observed players breaks continuity. Use linked block stock for predictable refill tolerance. Completed FTB milestones stay complete until reset.

For a complete quest book example, follow the [workshop migration and field checklist](migration.md).

## Upgrade or roll back

1. Stop the server and back up the whole world, FTB quest definitions and deployed mod list together. Save both the previous and candidate JARs separately. The preview version number alone does not identify the build. Compare the SHA-256 hashes.
2. Upgrade server and clients together. The task packets gained grace and sustained duration fields. Older definitions default both to zero. Builds predating persistence have no recoverable partial rolling history. Restore the backup if downgrading because older versions cannot decode sustained order history.
3. Load a copy and inspect links, team membership, filters, rewards, task IDs and quantities. Reset affected objectives after editing requirements. Use the FTB editor to migrate definitions across Minecraft versions. Legacy IDs and newer JSON5 data are different formats.
4. Restart the server during an unfinished rolling contract. Verify the original buckets expire on time. Check a claimed and an unpaid reward separately and make sure a second team stays isolated.
5. For rollback restore the matching world backup, quest files and previous binaries together. Avoid downgrading a modified production save.

## Server operations

Use primary or linked targets for expensive networks. Use bounded areas before considering dimension-wide objectives. Leave duration at zero when a snapshot suffices. Scope selection never forces a chunk to load. Review missing filters and unsupported faces before increasing the search area. Compare server tick times with the quest inactive, active and completed under the same workload. Record team count, loaded block entities, linked networks and packet traffic. The [accounting benchmark](validation.md) excludes world traversal and packet delivery.

| Symptom | Check |
|---|---|
| No reading | Confirm the selected scope, link order, target block, chunk, claim, dimension, face and exact registry ID |
| Progress resets | Check unloading, player changes, source replacement, observation gaps and grace duration |
| Stock rises without processing credit | Confirm an integration supports the machine and filter. Insertion alone cannot prove a recipe finished |
| Recipe task stays at zero | Clear any unsupported recipe or ingredient filters and test a single committed operation |
| Two links count once | One underlying network may expose multiple endpoints |
| Renewal never starts | Confirm the pinned FTB repeat rules and outstanding claims. Check team reward restrictions on 1.16.5 |

## Multiplayer acceptance checklist

The [loopback profile](api.md) checks separate teams, a reconnect and a shared party receiving hopper credit on 1.21.1. Repeat this checklist on the intended pack with its actual permissions and claim configuration.

Use a disposable dedicated server with two clients. Record the mod list, task IDs, server and client logs and the expected credit before changing a quest. These are manual acceptance steps.

1. Create separate teams. Have the first player link a new barrel and the other attempt to link it. Only the first team should see its stock. Check screens on both clients.
2. Move the second player into the first team. Reopen both quest screens. Test a PLAYER goal against two partial stacks and a TEAM goal against their combined amount. Remove the contributing player during a duration check and confirm membership changes restart the timer.
3. Have an editor change the face and grace fields, cancel and reopen. Then save, reconnect and restart the server. Confirm both players see the same saved settings. Repeat with a rolling order and a compound task.
4. With the order partway complete, unload the machine, reconnect, split its network and replace it. Ensure unloading never invents production. Check that a stock replacement cannot continue a prior streak. Wait for old operations to expire.
5. Replay a reward claim and a canceled crafting job. Record exact machine completions, inventory movement and reward grants separately. Verify only the intended team gets a payout, and only one new order starts after a paid cycle.
