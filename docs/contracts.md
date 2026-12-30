# Processing contracts and compound objectives

## Count operations in a rolling window

Select an integration's processing task. Link the machines or select an eligible area. Use the recipe, input and output IDs to narrow the events. Check the adapter guide for which fields the machine actually exposes. If an event lacks a required field, it contributes zero.

| Editor control | Meaning |
|---|---|
| Operations per batch | Number of committed operations in a batch, starting at one |
| Contract batches | Number of batches due before completion, starting at one |
| Rolling window in ticks | Zero keeps cumulative progress. Values from 1 to 72,000 count only operations within the last N server ticks. |

For example, 25 operations per batch, 4 batches and 1,200 ticks requires 100 completions within a trailing minute at 20 TPS. All four batches share the same window. A slow server takes longer in wall-clock time. If an operation produces three items it contributes one completion. Transferring those items has no effect. The objective completes the first time the count reaches its target. A burst can qualify. This does not require holding a rate for an additional duration.

An event at tick 10 in a 20-tick window counts through tick 29. Old events expire on the next operation or online task update. Disconnected teams may see an old reading until the next update. Cumulative progress uses FTB team saves. Questweft saves unfinished rolling buckets in the world alongside team bindings. Their clock is Overworld game time. Time spent with the server stopped does not consume the interval. Running the server while the team is offline does consume it. The next observation discards expired entries. A reset, mismatched published count, invalid snapshot or clock rollback discards the affected history. Restore the FTB save and world together. Old builds have no saved buckets to import. A rolling order needs a valid configuration key of at most 21,840 characters for best, sustained or fixed modes and 21,845 otherwise. Reset progress after changing task settings. Update both client and server together because the processing task packet carries the rate settings, including the best quantity flag.

## Hold a rolling rate

For a threshold that must remain satisfied on every server tick, choose [sustained rolling rates](sustained.md). Leave the interval checkbox clear. Set the quota, trailing window and duration. A rate of 100 items per minute held for five minutes uses 100 units, one batch, a 1200 tick window and a 6000 tick duration. Choose a shorter window if pauses shorter than a minute matter. Setting the duration and window to zero restores cumulative counting.

## Sustain one batch per interval

Enable **One batch per interval** to require a fresh quota in every consecutive period. Enter 1 to 36,000 ticks in the window field. Enabling this mode in the editor changes zero to 1,200 ticks and caps longer windows at 36,000. Invalid imported intervals block credit and display a warning in the default task title. The first qualifying event starts the clock. That tick belongs to the first interval. An event exactly one interval later belongs to the second. Set at least two batches to test more than one period.

For example, configure 100 units, 5 batches and 1,200 ticks. The task requires 100 units in each of five consecutive game minutes at 20 TPS. A burst of 500 contributes 100 toward the first minute. Excess expires immediately. Progress stays at 100 until the next minute starts. The objective completes as soon as the fifth quota is met, which can be early in the fifth minute. This measures repeated quotas. It does not verify an uninterrupted output every tick.

Missing a quota clears the streak on the next observation. A new qualifying event can start a fresh streak. An unfinished period survives a restart on the same world clock. Reset the task after editing the quota or changing modes. Install the same build on both sides because the packet includes the interval setting. Disabling this control preserves the original trailing window behavior.

## Set up recurring payouts

Where FTB Quests exposes repeatable quests, place the processing task in a repeatable quest with a claimable reward. Configure the native repeat cooldown if your FTB release offers it. Claim the reward to start the next cycle. Questweft leaves reward attribution, resets and cooldowns to FTB Quests. Use separate quests for separate payouts. The batch setting produces one completion for the combined order. Forge 1.16.5 lacks the native repeat control in the pinned FTB release. Enable **Renew after team payout** on a single processing task in its own quest. Assign at least one reward and mark every reward as a team reward. Once all payouts are claimed, the next matching operation resets the paid order via FTB and becomes the first operation of the next cycle. Personal rewards, unpaid rewards and multi-task orders prevent renewal. Avoid using a renewing quest as a permanent dependency.

## Combine milestones

Add **Compound objective** to a separate, non-repeatable quest. Enter up to 64 distinct hexadecimal task IDs from other quests, separated by spaces or commas. On Forge 1.12.2 use up to eight hex digits per ID. Other versions accept up to sixteen. Copy the task IDs, not chapter or quest IDs.

| Required completions | Result |
|---:|---|
| 0 | Complete every listed task |
| 1 | Complete any one |
| 2 or more | Complete at least that many distinct tasks |

For example, list three task IDs for running a mill, storing flour and building a bakery. Choose 2 to accept any two of those milestones. Each team uses its own FTB completion records. The check runs every 20 ticks while a team member is online. The conditions are completed milestones and can occur at different times.

Missing IDs, duplicate IDs, nested compounds, references to the same quest and impossible thresholds block progress. Avoid indirect cycles through quest dependencies. Place the compound outside repeatable quests so a payout cannot be farmed from unchanged milestones. Supply player-facing quest text identifying the alternatives.

Use the [Create example](../examples/contracts.snbt) as a NeoForge 1.21.1 quest fragment. Give the task a fresh ID when reusing it. It requires the Create integration and linked millstones. It counts milling operations on wheat, regardless of flour yield.

On 1.16.5, enable renewal for a single-task hand-in with team rewards. After the last reward is claimed, the next eligible payment starts the new cycle. Refused payments leave the old cycle intact.
