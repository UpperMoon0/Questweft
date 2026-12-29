# Forge 1.16.5 connected-player packet counts

This supplements the [factory profile](../factory.md) for Questweft #15. See [the disposable fixture and reproduction steps](../../../../tools/forge-1.16.5/packets). The packet trials shared Cloud resources with #13 editor testing. Interpret only the packet counts and functional checks here. The fixture does not establish timing overhead or a safe capacity.

A dedicated Forge 36.2.42 server loaded a fresh copy of the stopped flat-world seed for each row. Two Java 8u514 clients reconnected on loopback with deterministic offline UUIDs. Each client received the chapter, quest and 18 tasks before the 60-tick settling period. [WeftA](WeftA.txt) and [WeftB](WeftB.txt) show the connections and quest syncs. The instrumented core used the Forge sources from `16ee35f`. [Jar hashes](sha256.json) cover the server mods and additional mapped client mods.

The factory ran a Create millstone and two lanes of a Mekanism basic smelting factory. AE2, Refined Storage and their Questweft adapters loaded in every JVM. No storage network, storage job or storage subscription was present. Both players stayed near spawn, outside the factory's tracking distance. Held items changed every 20 active ticks. During active tracking each unlocked team submitted 16 overlapping infrastructure scans. Only WeftA owned the two machine links. With two tracking teams WeftB linked a barrel. Locked teams could not auto-submit.

Each run covers 500 sampled ticks, including 10 before loading, 40 warmup, 438 steady, one synchronous save, one resource reload and 10 after unloading. The target chunk was loaded and forced for exactly 480 sampled ticks. Distinct readings count cached requests at tick end. At baseline and cooldown, subscriptions, readings and retained entries in the monitored maps were zero.

## Observations

The table sums both players. In and out are relative to the server. The final three columns count custom channels within outbound packets. The protocol counters are upstream of the server's Netty packet handler. They count decoded incoming and pre-encoding outgoing Minecraft packets. The first interval in each sampled segment starts at the server tick start. Subsequent intervals run from one packet counter drain to the next near the end of the server tick. They include the time between ticks. Login, chunk activation waits and the 160-tick release interval are excluded. Late asynchronous traffic can cross boundaries.

| Trial | Active subscriptions | Cached readings | In | Out | create:network | architectury:network | fml:play |
| --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| off-1 | 0 | 0 | 73 | 1447 | 50 | 0 | 2 |
| one-1 | 16 | 4 | 57 | 352 | 50 | 22 | 2 |
| overlap-1 | 32 | 6 | 67 | 346 | 48 | 24 | 2 |
| overlap-2 | 32 | 6 | 58 | 689 | 50 | 24 | 2 |
| one-2 | 16 | 4 | 73 | 301 | 50 | 22 | 2 |
| off-2 | 0 | 0 | 59 | 1434 | 52 | 0 | 2 |

In each repeat, each client received 0, 11 or 12 Architectury packets with zero, one or two tracking teams respectively. Those packets arrived at the activation boundary and at or one sample after the three physical output changes. WeftA also sent one Architectury packet during the one-2 baseline. The probe records the shared channel name without decoding the message type, so attribution to a particular mod or task remains uncertain.

Total outbound traffic was highest in the two untracked trials. Even before activating the factory, off-1 sent 103 packets and off-2 sent two. Player spawn positions, background world activity and asynchronous network delivery can vary between copies. These six runs cannot establish that adding tracking reduces overall traffic.

The physical ledger changed at samples 250, 301 and 450 in each run. Each run produced one gravel and four ingots. Both off trials credited zero. Every tracked trial matched WeftA's credits to both physical counts on all 480 active ticks. WeftB's credits stayed zero throughout.

The [audit summary](summary.json) separates directions by player and phase. Each run directory contains per-player `packets.csv`, nonzero channel rows in `payloads.csv`, sample counters including combined traffic in `samples.csv`, the output ledger in `trace.csv` and selected server events. From the repository root, verify the raw rows and regenerate the summary with

```sh
d=docs/evidence/1.16.5/packets
python3 -B tools/forge-1.16.5/packets/audit.py "$d" | diff "$d/summary.json" -
```
