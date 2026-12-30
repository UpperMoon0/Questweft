# Independent network sums on Forge 1.16.5

[Readings](readings.txt) and [hashes](mods.sha256) come from a single offline Forge 36.2.42 server with both instrumented adapters and an unmodified core. Run the adapter acceptance fixtures with the matching core. The test places two independent powered networks on opposite faces of one barrel and repeats the setup with a fluid tank. Both individual network scans individually see the whole stock. One team owns the links and the other is the rival.

| Tick | Setup | Bread progress | Water progress in mB | Unique endpoints per resource |
| --- | --- | ---: | ---: | ---: |
| 240 | Two networks, one physical store | 0 | 0 | 1 |
| 260 | Separate stores | 64 | 1000 | 2 |
| 280 and 300 | Shared again, including reversed links | 0 | 0 | 1 |

At tick 390 the merged AE grid rejected its duplicate endpoints. Disconnecting one RS cable left 32 bread visible to the other network. After the AE split and RS reconnection at tick 500, both item sums again rejected the overlap. Rival progress stayed zero throughout.

Core creates one set per SUM evaluation for probes implementing `Metrics.MultiProbe`. Identical live networks still resolve once. Different networks check physical keys against the same set. A structural conflict discards the whole aggregate, including earlier contributions. Zero in the table is the resulting FTB progress. The measurement itself is unavailable, so an at-most-zero task cannot complete from it. The set is discarded after the evaluation. This test covers identifiable backing stores and does not prove the identity of opaque third-party proxies.
