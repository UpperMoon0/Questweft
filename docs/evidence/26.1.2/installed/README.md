# Installed Minecraft 26.1.2 checks

Use the [runtime drivers](../../../../tools/installed-26.1.2/) with JDK 25.0.5.1 and NeoForge 26.1.2.76. The installer SHA-256 was `f67bf87ddf8f3095ddbae4c78dbbbf5615e08b6982f4e84159eab951235974ec`. Its patched Minecraft client SHA-256 was `2f94fc87d1c9d17c01bc60eb769f9c790c27b8b78184bc18ec896f028b4d2794`.

## Baseline

At core cc614f4 both packaged dedicated server profiles started, listed the personal hand-in command and empty receipt list, flushed the world and exited normally. Compare [core only](core.server.log) and [the complete supported pack](refined_storage.server.log), with [core hashes](core.sha256) and [Refined Storage hashes](refined_storage.sha256). This used RS adapter d9247da with upstream 3.5.0. KubeJS and FTB Chunks were absent.

The core client opened a copy of the stopped server world in survival. Commands were enabled for setup. The [screen](core-0.png) and [audit](core.client.log) show one successful three-bread payment and its refused replay. The audit followed level.dat's singleplayer_uuid to the player file and found five bread, three units and seven XP. The server logged a flat generator warning. The offline game logged failed online services, a missing optional custom icon and a missing default data.json5. It loaded the supplied chapter and saved the expected player, receipt and team records. The driver now supplies a version 13 data.json5 alongside that chapter.

## Switching dedicated servers

The [core candidate](switch/mods.sha256) included the repeat and receipt changes in b61e41e. One non-operator survival player reconnected over TCP using the same offline UUID and installed client directory. Each connection started fresh client and server processes. Both worlds began as separate copies of the earlier core server save.

| Session | Saved bread | Personal and team units | XP | Evidence |
| --- | ---: | ---: | ---: | --- |
| A, first partial payment and replay | 7 | 1 | 0 | [audit](switch/session-0.log) · [screen](switch/session-0.png) |
| B, same operation ID with a new amount | 5 | 3 | 7 | [audit](switch/session-1.log) · [screen](switch/session-1.png) |
| A, replay and new two-unit payment | 5 | 3 | 7 | [audit](switch/session-2.log) · [screen](switch/session-2.png) |

The [audit](../../../../tools/installed-1.21.1/#upgrade-and-server-switching) checked inventory, XP, personal progress, FTB team JSON5, receipts and guards after each session. All three shutdowns reported zero open receipts. The final screen shows the newer operation after the replay message faded. The quest completion text clips at the top. The run exercised one player at a time. See [dedicated server test players](../../../../tools/repeat-26.1.2/) for same-tick party submissions.

## Refined Storage upgrade and restart

The [upgraded pack](upgrade/refined_storage.sha256) used core a951ea7, Refined Storage adapter 1fc4353 and upstream 3.5.0. The installed client opened a copy of the earlier server world and submitted one payment and its replay. A fresh integrated process reopened the save and retried that operation. The [chat and save audit](upgrade/refined_storage.client.log) verified five bread, three personal units, three team units, seven XP and a single settled receipt before and after the restart. See the [first launch](upgrade/refined_storage-0.png) and [restart](upgrade/refined_storage-1.png).

The client logged a missing Refined Storage disk LED texture reference and unavailable online services. Both sessions reached gameplay and exited normally. This check covers the core transaction with the adapter loaded. It does not interact with a storage grid.

## Integrated host recovery

The [recovery candidate](recovery/mods.sha256) used the new reward checks and paginated receipts. The [driver](../../../../tools/installed-1.21.1/#integrated-host-recovery) injected the pre-credit state in a copy of the baseline integrated world, keeping the actual host NBT and singleplayer_uuid. It copied the PENDING guard over the payment record and cleared the FTB team milestone. This used a controlled save edit without a process crash.

A fresh integrated client retried the same operation. The team regained three units. The host retained five bread, three personal units and seven XP. One SETTLED receipt remained. See the [chat and save audit](recovery/host.log) and [recovery screen](recovery/host.png).
