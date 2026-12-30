# Two playable chapters for Forge 1.16.5

Use Forge 36.2.42, FTB Quests 1605.3.7-build.199, FTB Library 1605.3.5-build.724, FTB Teams 1605.3.0-build.157, Architectury 1.32.68, Item Filters 1605.2.5-build.9 and matching Questweft 0.0.1 builds on both sides. The preview version number did not change when the new tasks were added. Match the build hashes. Do not install the test probes.

Stop Minecraft and back up the world and config together. Copy one or both files from [chapters](chapters) to `config/ftbquests/quests/chapters/` in the server or single-player instance. Keep the filenames. If an existing pack uses any of these hexadecimal IDs, remap the conflicting IDs and compound references before importing. Do not overwrite an existing chapter. Start the server and open the FTB quest book. No scripts or imported player files are needed.

## First workshop

[Import the core-only chapter](chapters/000000000072B000.snbt). You need a furnace, a barrel, a hopper, fuel, two iron ore and three bread. Craft a Quest Linker with a compass, iron ingot and redstone dust. Stand close and use it in your main hand on each of the three blocks. Use it again to remove a link. Place the blocks yourself on land your team can use. Avoid other linked furnaces and hoppers during this exercise.

1. Point the hopper down into the barrel. Leave space in the barrel. Send three bread through it, take them out and send them through again. Gross throughput reaches six. You still have three bread.
2. Fuel the furnace and smelt the two ore. Warm up requires 100 uninterrupted ticks of actual cooking. A burning furnace with no input or a full incompatible output slot cannot maintain the hold. Each finished iron ingot counts toward the two batches. The compound checks these three milestones in separate quests.
3. Run `/questweft links`. Stand within six blocks of the barrel and run `/questweft primary X Y Z` using its coordinates. This moves an existing team link to the front without dropping the others. The first link is the payment terminal and the center for radius goals.
4. Hold the three bread and run `/questweft personal 72B104 3`. This consumes the bread and grants seven XP points once per player. Check `/questweft status 72B104`. A teammate must make their own contribution. The FTB bar shows a team milestone.

[Server evidence and recovery notes](../../docs/evidence/1.16.5/workshop/README.md)

## One Minute Factory

[Import the nine objectives](chapters/000000000071A001.snbt). Install all four adapters and [the pinned upstream mods](../../docs/evidence/1.16.5/editor.md). Link a barrel, millstone, Basic Smelting Factory, ME Drive and RS Disk Drive to one team. Keep the target chunks loaded. Each goal has its own 1,200-tick timer, one minute at 20 TPS.

* Put ten bread in the barrel. A separate objective checks that a barrel is loaded.
* Supply the millstone with at least 32 RPM. Keep the smelting factory powered and processing. Supply enough ore and drain its outputs.
* Power an ME Drive with a valid ME Controller on its network. An active ad hoc network can meet the online condition before meeting the controller condition.
* Power an RS Disk Drive with a controller. Mount a 1k storage disk and fill it to at least 50%. Use just one matching disk to avoid aggregation ambiguity.

Hover the task for the current value, target and remaining ticks. A broken network or a gap with zero grace interrupts a pending hold. These examples use linked targets and total aggregation. A provider that is absent during chapter load must be restored with its adapter before its task can advance. The [reader run](../../docs/evidence/1.16.5/one-minute/README.md) uses scripted fixtures to supply power and inventory. It verifies server timing and synchronized client readings.

## Editing and migration

The editor uses registry IDs such as `minecraft:iron_ore`, 16-digit hexadecimal FTB object IDs and integer quantities. Task references are different from block IDs. Preserve all object IDs across saves. Keep the same player UUIDs and matching FTB team files. A 1.12.2 numeric ID, an 8-digit object reference or a modern data-component filter needs review in a staging copy. Do not blindly rename an existing recipe, chapter or resource.

Review [scope and ownership](../../docs/scopes.md), [order windows and payouts](../../docs/contracts.md), [provider extensions](../../docs/evidence/1.16.5/policy/README.md) and [hand-in reconciliation](../README.md#hand-in-recovery-on-forge-1165). Back up the world before changing providers. [Quest preservation](../../docs/evidence/1.16.5/provider-matrix/README.md) cannot restore physical machine contents. Test on a copy before rolling back.

## Tuning a Forge 1.16.5 pack

Use the task's native FTB tags. A single `questweft_sample_7` tag requests an instant reading every seven ticks. The accepted range is 1 through 20. A malformed or conflicting override falls back to the provider interval. Leave the default for slow inventory checks. Sustained objectives always sample every tick.

For a hold, **Grace** of zero resets the streak on the first miss. A value of five pauses it during up to five consecutive valid readings below target, then resets on the sixth. Paused ticks never add progress. A missing source, denied access or a disconnected network breaks the hold. Changing the target, comparison, duration, scope or filter starts a new hold. Use `/questweft highlight` to mark up to 32 loaded, accessible team links within 32 blocks in your current dimension. Only the requester receives the particles.

For rolling orders, the quota is the count times the number of batches. The window uses game ticks. A stopped server adds no elapsed ticks. Ordinary windows lose expired units. **Keep best rolling quantity** retains the best published result even when the current rate falls. Consecutive periods and sustained rates are separate modes. When changing a filter, scope or quota, expect a new rolling history. Reset native progress explicitly before reusing a completed task or a personal best for a different goal. Back up the save and reconcile paid orders first. A reset does not reverse a payment or reissue XP.

For a renewable order, put one shared task in its own quest and give it team rewards. Enable renewal and add `questweft_cooldown_10` for a ten-second delay from native quest completion. The delay uses wall time. Wait for the last reward to be claimed. Invalid or conflicting cooldowns and a clock earlier than completion prevent renewal. On a hand-in use manual claims or a verified positive automatic team XP reward with a player. A pending XP receipt blocks another payment by the same team or payer even after the reward has been removed. See [operator recovery](../../docs/evidence/1.16.5/receipts/README.md).

A [two-stage example](../../tools/forge-1.16.5/workshop/000000000072B030.snbt) is available for integrations implementing [CommittedChain](../src/main/java/dev/nstut/questweft/api/CommittedChain.java). Install the provider first. Two ordinary inventories containing matching items cannot establish which machine made them.
