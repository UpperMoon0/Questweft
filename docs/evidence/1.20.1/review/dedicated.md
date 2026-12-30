# Dedicated receipt startup and first payment on Forge 1.20.1

The [hand-in tools](../../../../tools/forge-1.20.1/hand-in/README.md) include the optional `load10000` and `load100000` cases. Each uses a new dedicated JVM and disposable world with an existing receipt history. [ReceiptLoad](../../../../tools/forge-1.20.1/receipts/ReceiptLoad.java) generated the history. Only its original numbered operations were hard-linked, each with its matching guard. Of these 95% were already settled. Both runs check the last pending team fence and absence of the first settled fence.

Each command ran from a deterministic WeftA Forge FakePlayer on the first server tick using the actual command dispatcher. WeftA paid three bread. The two teammates then had five and eight bread and neither had received XP. The test called FTB TeamData.claimReward for WeftA with native team XP and automatic claiming disabled. WeftB's retry had to leave the seven and zero XP balances unchanged. FTB reset the quest once. Disk audits independently checked inventories, XP, completion count, reset progress and claims, the two checksums and both new settlement records.

The [log extracts](dedicated.txt) separate the pre-game receipt index from two `System.nanoTime` intervals. The first covers command dispatch through synchronous payment return, the second covers the first native reward call. These include durable player, team and receipt writes. They exclude world generation, test setup, assertions, the retry and post-shutdown disk verification. The command and reward run in sequence on the same tick. Neither interval measures a complete tick. The index is prepared in ServerAboutToStartEvent.

The fixture compiled against [036ede8](https://github.com/UpperMoon0/Questweft/commit/036ede8) in an isolated copy with the cached ForgeGradle server launch and the same [pinned stack](../auto-repeat/README.md). The server had two active JVM processors, a 1900 MiB heap limit and tiered compilation stopped at level 1. It used loopback port 25789 and deterministic offline players. Filesystem caches were not flushed. Concurrent builds and other Cloud jobs shared the host. These are individual measurements.

| Seed pairs | Before gameplay (s) | First delivery (ms) | First native XP (ms) |
| ---: | ---: | ---: | ---: |
| 10,000 | 16.753 | 128.141 | 41.186 |
| 100,000 | 17.494 | 165.256 | 34.888 |

Both first deliveries exceeded the 50 ms tick budget. Each first reward finished within 50 ms. These timings do not isolate class initialization, storage latency or scheduling delays. The similar startup durations under different host loads do not establish constant scan cost. The prepared index removes a directory scan from the first payment and reward. Synchronous checkpointing still makes the first command a potential source of a long tick. These captures precede the later operator listing pagination.
