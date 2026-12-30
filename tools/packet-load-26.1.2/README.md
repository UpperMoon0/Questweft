# Encoded PLAY traffic on NeoForge 26.1.2

This is the connected-client supplement to the [smaller workload](../load-26.1.2/README.md). It uses the [same packet boundary](../packet-load-1.21.1/README.md#counter-boundary) on one real offline TCP connection. Byte counts include the packet ID and body before compression. They exclude framing and network overhead. FTB and Questweft payloads are subsets of total traffic. This profile has its own tick windows and no performance timings.

Use JDK 25, Linux with an X display, Python 3 and a free loopback port 25699. Use the [pinned dependencies](../../docs/acceptance-26.1.2.md) with core 20d309e and RS adapter d9247da. Put only the two trusted RS jars from the workload manifest in the supplied directory. The temporary Gradle project loads core and FTB. The driver runs one test server and one client, each with a single available processor and a 2,700 MiB maximum heap.

~~~sh
cd tools/packet-load-26.1.2
bash prepare.sh
# Set project to the first output line.
project=/path/to/temporary/project
python3 run.py "$project" /path/to/rs-jars > run.log
python3 ../packet_audit.py 26.1.2 run.log
~~~

The fixture checks WeftA's deterministic offline UUID and starts after the client receives the objective. Each trial builds a powered Refined Storage network with an autocrafter and runs a furnace. Sixteen sustained objectives check the network and furnace in one area. A separate processing task counts iron production. The server changes the player’s held item every 20 ticks. In off windows FTB locks the team and no target is bound. Tracked windows enable the team and bind all three blocks. Hover windows also request the online task's tooltip on each client tick, subject to normal throttling. There is one real smelt per window and no autocrafting job.

The trials share one connection. Each includes 40 setup ticks, 260 measured ticks and 40 cleanup ticks. The test removes blocks, resets task progress and clears links before the next trial. Login and teardown traffic are outside the measurement. Results include background PLAY traffic, and the exact packet at a window boundary depends on when the connection's event loop processes it.

The tracked team unlock happens just before the counter snapshot. An unlock message still queued for encoding can fall inside the window. FTB totals include all its observed outer payloads, including task starts and any lock updates.

## Observations

The [raw records](results.txt) and [totals](totals.csv) used JDK 25.0.5.1 on a shared x86-64 Xeon Platinum 8573C Cloud machine with a four-CPU quota and 16 GiB memory limit. Each pair gives packet count and encoded bytes. Subsets are already included in the totals.

| Trial | Mode | Inbound | Outbound | FTB outbound | Questweft inbound | Questweft outbound |
| --- | --- | ---: | ---: | ---: | ---: | ---: |
| 0 | Off | 284 / 617 | 49 / 7757 | 0 / 0 | 0 / 0 | 0 / 0 |
| 1 | Tracked | 335 / 743 | 310 / 15471 | 246 / 14960 | 0 / 0 | 0 / 0 |
| 2 | Hover | 295 / 1096 | 339 / 16413 | 243 / 14801 | 14 / 490 | 14 / 966 |
| 3 | Hover | 295 / 1070 | 352 / 16358 | 242 / 14755 | 13 / 455 | 13 / 897 |
| 4 | Tracked | 277 / 610 | 340 / 15524 | 243 / 14801 | 0 / 0 | 0 / 0 |
| 5 | Off | 276 / 609 | 101 / 748 | 0 / 0 | 0 / 0 | 0 / 0 |

Off windows had very different background traffic. Neither contained FTB or Questweft payloads. The counter does not identify which other packets account for that difference. Use the observed channel volumes rather than subtracting one total from another to estimate tracking costs. No FTB inbound payloads were observed. Hover produced 14 and 13 request/reply pairs at 35 and 69 bytes per request and reply respectively. All active windows published 260 ticks on each sustained objective and credited one ingot. Each off window produced one ingot and no credit. Different workloads and player counts preclude a direct comparison with 1.21.1.

To audit both versions and the malformed-record checks, run `python3 -B -m unittest test_packet_audit` in the parent tools directory.
