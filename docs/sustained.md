# Sustained rolling rates

Use **Maintain rolling rate (ticks, 0 disables)** in the FTB Quests editor to require a minimum quantity in every sliding window for a chosen duration. This setting is available on event-based orders, including supported integrations, across the five Questweft targets. Efficiency uses a peak ratio and has no rate setting.

## Example for pack authors

To require 100 iron ingots per minute for five minutes at 20 TPS, choose the item production task and bind a verified production source. Select the appropriate team scope. Set the following fields in the same task.

| Field | Value |
|---|---|
| Output | `minecraft:iron_ingot` |
| Count or units | 100 |
| Batches | 1 |
| Window | 1200 ticks |
| Maintain rolling rate | 6000 ticks |
| One batch per interval | Off |

For a recipe completion task, Count measures operations. For item production it measures actual output items. Set a window of 20 ticks for a per-second rate. Enabling sustained mode with no window selects 1200 ticks. Valid widths are 1 through 72000 ticks. Enabling fixed intervals disables sustained mode and enabling sustained mode disables fixed intervals. Set both modes off to keep an ordinary rolling order.

The editor resolves the three timing fields together. If both modes are selected, a changed positive duration takes priority. Checking fixed intervals while leaving an existing duration unchanged selects fixed intervals. To return to cumulative counting in one save, clear the duration and window and turn fixed intervals off. The editor applies the default window only if a timed mode remains active.

The fields in a saved task are `count`, `batches`, `window`, `sustain` and `consecutive`. The rolling quota is count multiplied by batches. Omitting `sustain` preserves the previous order behavior. The native editor writes the setting to the quest file and sends it over the network. Use matching client and server builds.

## What players see

The title shows the quota, window and duration in game ticks. Each confirmed event contributes to the current window. The progress bar reserves its first point for a live order with recent activity. Subsequent points count completed ticks meeting the quota. For a 6000-tick challenge the maximum is 6001. A reading of 1201 means one minute sustained at 20 TPS. The first point lets the server distinguish a manual reset from a partially filled window.

The streak begins as soon as the quota is reached. A single burst can cover at most one window. A missed tick breaks the streak. Events still in the window can help start the next streak. If you need production spread across shorter periods, reduce the window and adjust the quota. A rolling rate permits pauses between individual completions while the trailing sum stays high enough.

## Timing, resets and storage

At game tick T the server finalizes the previous tick using events from T minus the window width through T minus one, inclusive. Events received later in tick T can still replace expiring quantities. Several events or team members in one tick cannot add extra elapsed time. When checks are skipped, the server uses event expiry times to determine how long the previous rate remained valid. Once the final qualifying tick has elapsed, a compact record preserves completion until the next eligible check, even after logout or a server restart. Resetting the order cancels this credit. Unfinished histories expire after the window plus one tick.

Each world saves orders separately by team, task and settings, including event ages and completed streak ticks. Stopping the server pauses game time. A progress reset clears previous credit on the next evaluation. Reset unfinished tasks when editing their meaning, especially if changing progress units. Existing order histories remain readable. Back up the world before downgrading because older builds cannot decode sustained histories.

The server keeps at most one bucket per active tick and retains only the newest quota of units. A surplus replaces older units first. This preserves the exact threshold test without storing every event or summing quantities beyond a signed 64-bit value.
