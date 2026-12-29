# Encoded PLAY traffic with two clients

This is a separate live comparison for [#15](https://github.com/UpperMoon0/Questweft/issues/15). It leaves the [original clients](../loopback.py) and the [dedicated server trials](../factory-load-live/README.md) intact. The packet counts come from new TCP connections. They cannot be added to an individual timing sample from another server.

## Reproduction

Use Linux, JDK 21, Bash, Python 3, an X display and a free loopback port 25698. Use a disposable workspace. The [reference mod directory](../editor-network-1.21.1/pack.sha256) includes all four adapters and upstream dependencies. Supply only these trusted jars. The project supplies the remaining mods. NeoForge 21.1.240, FTB Library 2101.1.41, Teams 2101.1.12, Quests 2101.1.42, core 20d309e, Create c007b2f, Mekanism 830c6fb, AE2 6e693b4 and RS d9247da were used.

~~~sh
cd tools/packet-load-1.21.1
pack=/path/to/adapter-pack
bash prepare.sh "$pack"
# Use the first output line as project.
project=/path/to/temporary/project
python3 run.py "$project" "$pack" > run.log
python3 ../packet_audit.py 1.21.1 run.log
~~~

The driver launches one server and two offline clients. Each sees one CPU and at most 2,700 MiB Java heap. Each client has a different offline UUID and FTB team. The server verifies both identities and waits for both clients to receive the quest. Each window has 40 warmup ticks, 440 measured ticks and 40 cleanup ticks. Trials use the same connected players and area within one process. They reset tasks, unlink teams and remove the blocks between windows. Client login, setup, cleanup, world save and reload are outside the comparison. The test parks for 45 ms per server tick to allow client processing. This fixture measures traffic, not tick time.

A motor drives a Create millstone. A powered Mekanism basic smelting factory uses two input slots. The server changes both players’ held items every 20 ticks. Sixteen timed infrastructure tasks look for the two machine types in the same area. Their threshold of 100,000 keeps them unsatisfied, matching the dedicated workload. Processing tasks report actual output. In off windows both FTB teams are locked and neither is linked. One enables only the machine owner. Overlap also enables a second team linked to a barrel within the area. The second team cannot take the first team's production. Hover repeats overlap while each client calls the native tooltip handler every client tick on one infrastructure task. The normal request throttle remains active. AE2 and RS are installed and idle.

## Counter boundary

[PacketMeter](PacketMeter.java) observes the actual encoded ByteBuf after the PLAY encoder and before the decoder on each server connection. It reads a duplicate, preserving the original buffer and indexes. Sizes include packet IDs and bodies. They exclude frame lengths, compression, encryption and TCP/IP headers. One nonempty encoded buffer counts as one packet. Direction is relative to the server. Counts include all game traffic. The FTB subset includes ftbquests, ftblibrary and ftbteams outer custom payload channels. The Questweft subset includes questweft channels. Wrapped payloads are attributed to their outer channel. Keepalives and other vanilla messages can cross window boundaries. Snapshots use codec observation time, without estimating packet counts from submit calls or progress deltas.

## Observations

The [per-player readings](results.txt) and [window totals](totals.csv) were captured with JDK 21.0.13.1 on a shared x86-64 Xeon Platinum 8573C Cloud machine, four-CPU quota and 16 GiB memory limit. Each pair below gives the packet count and encoded bytes summed across the two server connections. Subsets are already counted in the totals.

| Trial | Mode | Inbound | Outbound | FTB outbound | Questweft inbound | Questweft outbound |
| --- | --- | ---: | ---: | ---: | ---: | ---: |
| 0 | One | 52 / 1284 | 292 / 7408 | 10 / 582 | 0 / 0 | 0 / 0 |
| 1 | Overlap | 51 / 1258 | 291 / 7360 | 7 / 420 | 0 / 0 | 0 / 0 |
| 2 | Off | 47 / 1154 | 283 / 6911 | 0 / 0 | 0 / 0 | 0 / 0 |
| 3 | Overlap | 52 / 1301 | 290 / 7311 | 7 / 420 | 0 / 0 | 0 / 0 |
| 4 | Off | 47 / 1188 | 282 / 6922 | 0 / 0 | 0 / 0 | 0 / 0 |
| 5 | One | 47 / 1171 | 288 / 7349 | 7 / 420 | 0 / 0 | 0 / 0 |
| 6 | Hover | 80 / 2371 | 330 / 10015 | 7 / 420 | 38 / 1330 | 38 / 2622 |
| 7 | Hover | 84 / 2510 | 327 / 10072 | 7 / 420 | 40 / 1400 | 40 / 2760 |

Averaging the two repetitions, outbound traffic was 6,916.5 bytes off, 7,378.5 for one team, 7,335.5 with overlapping areas and 10,043.5 while hovering. The FTB subset went to the owner only. FTB inbound counts were zero. Each Questweft observation request used 35 bytes and each reply 69 bytes. The first one-team window included three more FTB payloads than the repeat. These are observed totals, including background variation. They cannot establish causal costs for every task or player.

Every trial produced one gravel and four ingots. In active trials only WeftA's team received those five credits. Neither team received credit while off. The driver submitted all 16 scans per enabled team and checked for team sample presence during tracking and absence after cleanup. It did not count individual subscriptions in this packet fixture. These thresholds do not exercise frequent streak updates. See the [26.1.2 connected run](../packet-load-26.1.2/README.md) for continuously advancing objectives on a different workload.
