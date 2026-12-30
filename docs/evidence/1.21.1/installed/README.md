# Installed Minecraft 1.21.1 checks

Use the [runtime drivers](../../../../tools/installed-1.21.1/) with JDK 21.0.13.1 and NeoForge 21.1.240. This run used installer SHA-256 `ba097848594e25fec65326ebc978845b2c30ad77455e21dfe6b38993bde0db8d`. The installed client used the official forgeclient target. The client processor output SHA-256 was `8e3563a078289f0f07ee6f87f1c8651294387639c8355983ee207cb753f08b7f`.

## Baseline

At core cc614f4, all six dedicated processes returned zero, including the four isolated adapters. Compare the [full jar manifest](all.sha256) and [combined startup](all.server.log) with the [core-only manifest](core.sha256) and [startup](core.server.log). Adjacent .sha256 and .server.log pairs cover AE2, Create, Mekanism and Refined Storage separately. Runtime sources match AE2 6e693b4, Create c007b2f, Mekanism 830c6fb and Refined Storage d9247da. The upstream versions were AE2 19.2.20 (file 7Ac6mXbf), Create 6.0.10-280, Mekanism 10.7.20.86 and RS 2.0.13 (file sHHQkypn). KubeJS and FTB Chunks were absent.

The installed core client opened a copy of this server's world and used a survival character with local commands enabled for setup. [Screenshot](core-0.png) and [command and disk audit](core.client.log) show one completed payment and a refused replay. Both the host in level.dat and playerdata file contained five bread, three units and seven XP after normal close. The screenshot's long quest title clips in the toast. The chat shows the status and refused operation. No online account was used. The game logged failed online service calls and the server logged a warning about flat generator settings. Those messages did not prevent world startup or saving.

## Existing adapter compatibility

The [combined client](workshop/all.client.log) used the earlier four adapter jars with the 87a5a06 core build. See the [manifest](workshop/all.sha256) and [screen](workshop/all-0.png). The first attempt missed setup inputs and stayed at zero units. After adding command feedback checks, a fresh copy completed one three-unit order and rejected the replay in the same client session. This run covered binary loading and a core transaction. It did not exercise each adapter's device logic.

## Switching dedicated servers

The [core candidate](switch/mods.sha256) included the receipt changes in b61e41e. The installed client and both servers used identical jars and the same deterministic non-operator identity. Each connection ran over TCP with a fresh process pair and a reused client game directory. Both worlds began as separate copies of the earlier core server save.

| Session | Saved bread | Personal and team units | XP | Evidence |
| --- | ---: | ---: | ---: | --- |
| A, first partial payment and replay | 7 | 1 | 0 | [audit](switch/session-0.log) · [screen](switch/session-0.png) |
| B, same operation ID with a new amount | 5 | 3 | 7 | [audit](switch/session-1.log) · [screen](switch/session-1.png) |
| A, replay and new two-unit payment | 5 | 3 | 7 | [audit](switch/session-2.log) · [screen](switch/session-2.png) |

The [driver and audit](../../../../tools/installed-1.21.1/#upgrade-and-server-switching) verified the saved inventories, personal and FTB progress, XP, exact operation IDs, settled receipts and guards. All three shutdowns reported zero open receipts. The last screen captures the completion toast partway offscreen. The audit includes earlier chat feedback that had faded by capture time. This test covers sequential reconnects with one player. Same-tick party coverage uses [dedicated server test players](../../../../tools/repeat-1.21.1/).

## Combined upgrade and restart

The upgraded pack used core a951ea7 with AE2 ba4b25a, Create b4eb7cd, Mekanism c47f702 and Refined Storage 1fc4353. The [17 input hashes](upgrade/all.sha256) include all four adapters and their upstream dependencies. The installed client opened a copy of the earlier combined server world, paid once and replayed the same ID. A fresh integrated JVM opened that save and retried the ID again. The [independent save audit and chat log](upgrade/all.client.log) confirm five bread, three personal units, three team units, seven XP and a single settled receipt after each shutdown. Compare the [initial session](upgrade/all-0.png) and [restart](upgrade/all-1.png).

The software renderer logged a GLSL compatibility error and optional class lookups failed during startup. Both sessions reached the world, processed commands and exited normally. This is a core payment test with the combined adapter set loaded.

## Integrated host recovery

The [recovery candidate](recovery/mods.sha256) used the new reward checks and paginated receipts. The [driver](../../../../tools/installed-1.21.1/#integrated-host-recovery) injected the pre-credit state in a copy of the baseline integrated world. It preserved the real host NBT, restored the PENDING guard as the payment record and cleared the FTB team milestone. This was a controlled save edit without a process crash.

Retrying the original UUID in a fresh client restored three team units. Both the host save and player file retained five bread, three personal units and seven XP. Only one receipt remained and it was SETTLED. See the [chat and save audit](recovery/host.log) and [recovery screen](recovery/host.png).
