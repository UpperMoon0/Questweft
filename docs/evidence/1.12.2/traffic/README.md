# Forge 1.12.2 packet counts and accounting profiles

For [#7](https://github.com/UpperMoon0/Questweft/issues/7), one offline client and a dedicated server exchanged **33 Questweft requests and 33 replies**, totaling 2,475 framed bytes across seven monitored objectives. A separate 512 MiB simulation passed all 127,367,322 operations and 240 reloads twice. Four accounting ticks exceeded 50 ms on the first run. None did on the repeat.

## Live measurements

The [repairs audit](repairs.txt) covers a fresh flat world and two successive connections as the same deterministic non-operator, WeftA. Fourteen tooltip and progress assertions passed. The initial delivery and its duplicate reached the server in chat commands. Between connections the server found no players or subscriptions. A third delivery with the same UUID after reconnect left a settled receipt, five bread, seven XP, three units and a single team reward in the independent save audit.

The [relay](../../../../tools/forge-1.12.2/traffic/count.py) counted complete Minecraft frames read from each peer on loopback. It handled the negotiated compression and classified play-state custom payloads by channel. In the [frame log](frames.txt) each row gives connection number, milliseconds from relay startup, client direction (up to server, down to client), framed length including the VarInt prefix, decoded packet length including packet ID, decimal packet ID, channel and Questweft task ID. A dash marks an unclassified field. The capture excludes TCP/IP headers and retransmissions. It retains no message bodies.

| First connection, 18.524 s | Pairs | Combined framed bytes |
| --- | ---: | ---: |
| Chest stock | 4 | 300 |
| Create Legacy mill RPM | 5 | 375 |
| Mekanism crusher activity | 4 | 300 |
| AE2 stored iron | 7 | 525 |
| Refined Storage disks | 4 | 300 |
| Refined Storage online | 4 | 300 |
| Mekanism induction matrix | 5 | 375 |

Each request measured 26 bytes and each reply 49. At one continuous hover per player, the 500 ms client refresh interval implies roughly 150 bytes per second per player for this channel alone. The [channel totals](summary.txt) include the handshake, world and unrelated provider traffic. The first connection carried 3,880 bytes upstream and 60,159 downstream across all channels. The payment replay connection opened no tooltip and recorded no Questweft custom packets. The client reset that connection during shutdown after the replay passed. Its totals count frames read at the relay and may include a last undelivered Create frame. The original relay exited with a broken pipe on that teardown. The checked-in runner reports this reset on stderr and still requires the independent gameplay audit.

This covers one active client with all four adapters on a short session. It cannot establish concurrent capacity or a sustained factory rate. See the [separate two-team factory trial](../packbench/encoded/README.md) for overlapping observers with simulated identities, saves, cleanup and server profiling.

## Accounting and outliers

The [simulation](simulation.txt) and [scheduler repeat](scheduled.txt) ran on a shared AMD EPYC 9V74 host with a four-CPU quota and 16 GiB container limit, Zulu 8u514, one active JVM processor, Serial GC and a 512 MiB maximum heap. Other Cloud builds and server trials could compete for resources. Both repeated the repository PersistenceLoad workload using Forge 1.12.2 Window, WindowStore and Quantity. The script instruments a temporary source copy and prints input hashes. Both trials checked the rolling count and peak for 100 teams over 10,000 machines and 72,000 simulated ticks. Each reloaded and verified 240 in-memory snapshots, largest 1,672,016 bytes. Idle expiry and retained peaks passed.

| Metric | First | With Linux scheduler probe |
| --- | ---: | ---: |
| Accounting wall p99 / maximum, ms | 0.873 / 99.976 | 0.787 / 20.160 |
| Accounting thread CPU p99 / maximum, ms | 0.738 / 81.495 | 0.667 / 17.948 |
| Accounting thread allocated bytes | 14,597,281,336 | 14,522,290,008 |
| Collections overlapping accounting / reported ms | 165 / 1,165 | 158 / 806 |
| Save + reload + checks p99 / maximum, ms | 29.741 / 33.518 | 24.869 / 35.804 |

The first run's slowest tick, 19,984, used 0.50 ms of thread CPU and overlapped a collection reporting 99 ms. Tick 20,587 overlapped another reporting 75 ms. Ticks 16,256 and 20,741 each consumed roughly their entire 81.49 and 58.16 ms in CPU without a collection. On the repeat, tick 42,279 took 20.16 ms with 6.03 ms thread CPU, 12 ms collection time and zero recorded runnable wait. Tick 53,905 showed 3.85 ms runnable wait. The probes bracket slightly different intervals. Linux updates scheduler counters at context switches and MXBean GC time uses whole milliseconds. These numbers cannot be added as an exact decomposition.

The allocation counters measure cumulative churn on the accounting thread. They exclude the separate snapshot phase and do not measure retained heap. The simulation excludes disk, provider sampling, networking and real world ticks. Keep save and accounting headroom separate, preserve the hover throttle, and measure GC pauses and CPU outliers on the target server before sizing concurrent teams.

## Reproduction

Minecraft 1.12.2, Forge 14.23.5.2864 and MIT 0.0.1 production builds used core a58a10b, Create 85dc89c, Mekanism 4ca1f59, AE2 7851699 and Refined Storage 2351279. The server hashes match the [prior repair session](../corrections/reconnect.txt). Use the [pinned dependencies](../packbench/README.md#setup) and [repair setup](../corrections/README.md#what-to-reproduce) including the test JARs, five drafts, cached Gradle dependencies and disposable editor-run with the splash disabled. Set JAVA_HOME to Zulu 8u514. Use a fresh private Xvfb display at 1280×800×24. The MCP stable 39 client uses the development build. The dedicated server uses reobfuscated JARs, a 1 GiB heap and offline mode. Ports 25585 and 25586 must be free on loopback.

From tools/forge-1.12.2 run the following commands serially.

```bash
export DISPLAY=:112 LIBGL_ALWAYS_SOFTWARE=1 ALSOFT_DRIVERS=null LP_NUM_THREADS=2
export JAVA_TOOL_OPTIONS=-XX:ActiveProcessorCount=2
bash traffic/run.sh
python3 traffic/audit.py ../../docs/evidence/1.12.2/traffic/frames.txt
bash traffic/profile.sh
bash traffic/profile.sh sched
```

The runner starts the relay and substitutes the backend port in a temporary copy of repairs/run.sh. Scheduling probes require Linux /proc/thread-self/schedstat. Timings and frame counts can vary with rendering and host load.

## Concurrent clients

Two separate development clients joined the same dedicated server on independent Xvfb displays. Both used deterministic offline UUIDs and lacked operator access. The [event and disk audit](pair.txt) records **1,332 simultaneous ticks**. Every hundred ticks the server reported 14 subscriptions. The server verified zero subscriptions after logout.

WeftA checked each of the same fourteen states for at least 85 client ticks before the next transition. WeftB cycled through all seven objectives on team 32 without links. Each showed the linker instruction. The server checked that all seven task counters and the payment stayed at zero for that team. Both clients sent the same three-bread operation UUID. WeftA submitted it twice and WeftB replayed it after settlement. Both got a duplicate acknowledgment. Independent disk reads confirmed the following.

| Player | Bread before → after | XP before → after | Team payment | Team claims |
| --- | ---: | ---: | ---: | ---: |
| WeftA | 8 → 5 | 0 → 7 | 3 | 1 |
| WeftB | 8 → 8 | 0 → 0 | 0 | 0 |

The [frame capture](pair-frames.txt) and [channel totals](pair-summary.txt) show 130 requests and 130 replies on the first connection and 131 requests and 129 replies on the second. Two requests lacked a matching reply in the counts. The counters do not establish why. Both clients reset their connections at shutdown. The relay counts trailing frames received before noticing that a socket closed. FTB Quests 1202.9.0.15 broadcasts team progress messages to all connected clients. Rival gameplay isolation does not imply privacy of that upstream traffic.

Minecraft's tick time array recorded p50 3.04 ms, p95 9.67 ms, p99 47.87 ms and maximum 276.88 ms during concurrent play. This includes device placement, inventory changes and payment saves. The timer excludes the fixture's Forge end-tick work. This mixed test has no tracking-disabled control. The shared host ran both clients and server together. Keep the two-player result separate from the controlled [factory comparison](../packbench/README.md). This roughly one-minute overlap leaves prolonged multiplayer and large concurrent factories unverified.

Reproduce with the same pinned server JARs and the Gradle project caches populated by the single-client run. The pair script reads the core client tree from revision 981adb6, which includes the diagnostics fixture for a58a10b. Both isolated copies use independent game directories and Java 8 with one active processor, 1,500 MiB heap cap and tiered compilation capped at level 1. The dedicated server uses two active processors, the same compilation limit and a 1 GiB cap. Both Xvfb displays must be free. The initial setup attempts lacked ForgeGradle's per-project access-transformer cache and tried to download Minecraft metadata. The script copies fg_cache and downloadMCMeta and skips both network tasks.

```bash
# From tools/forge-1.12.2, using the stopped single-client run for the matching JARs
BASELINE="$PWD/diag-run.XXXXXX" bash traffic/pair.sh
# Substitute the new directory printed by pair.sh
python3 traffic/pair_audit.py diag-run.pair.XXXXXX
python3 traffic/audit.py ../../docs/evidence/1.12.2/traffic/pair-frames.txt --pair
```
