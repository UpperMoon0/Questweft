# Active RS orders with a connected player on NeoForge 26.1.2

Use JDK 25, an X display, the pinned NeoForge dependencies and a directory with the two jars in [the input manifest](sources.sha256). From the repository root run `python3 tools/profile-26.1.2/active.py 26.1.2 PACK`. The driver builds a private copy of the encoded [packet test](../packet-load-26.1.2/README.md) with a dedicated GameTest server and one offline client. Only the temporary profile adds the pack to its compile classpath. The manifest identifies the exact source snapshot. The newer uncommitted cadence controls were outside this run.

Each of [six windows](active.txt) recreated the powered controller, drive, disk and autocrafter alongside a smelting furnace. Each job spent 181 ticks in progress, consumed 18 iron ingots and stored 162 nuggets. Each furnace physically produced one ingot. The order was submitted through the RS pattern provider with an internal pattern. This tests the active scheduler, storage and machine, without using a client crafting terminal. There is one team. The common log format's rival field on this port is a placeholder. The 1.21.1 driver measures a second team.

| Mode | Windows × ticks | Job and furnace credit per window | Outbound FTB packets / bytes | Questweft hover pairs |
| --- | --- | --- | --- | --- |
| Off | 2 × 800 | 0 and 0 | 0 / 0 twice | 0 |
| Tracked | 2 × 800 | 1 and 1 | 680 / 41859 and 676 / 41654 | 0 |
| Hover | 2 × 800 | 1 and 1 | 677 / 41700 twice | 59 and 46 |

All 16 overlapping timed subscriptions reported 800 ticks when enabled. The active window includes a deliberate 45 ms game-test park each tick. Median wall intervals ranged from 53.5 to 88.7 ms. P99 ranged from 172.5 to 574.7 ms on the contended four-CPU host. Observed used heap ranged from 207 to 273 MB before collection. These observations support correct counting under this specific load. They cannot establish a 20 TPS capacity, a retained heap limit or a safe machine count. Reduce concurrent timed checks when packet traffic or tick deadlines are constrained. Instant sampling, journal durability, restart and high-volume synthetic workloads have separate measurements.
