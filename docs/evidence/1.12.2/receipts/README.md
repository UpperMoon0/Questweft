# Forge 1.12.2 receipt startup and first transactions

## Synchronous control

The [original run](first.txt) and [instrumented repeat](probe.txt) use the same core JAR, SHA-256 `213d79818ed5fe6b89790c124a0a74456f69e74bf2ed9a095bdddeebb6827971`. Both run on a local dedicated Forge 14.23.5.2864 server with Java 8u514, two visible processors, tier 1 compilation and a 1 GiB heap. The repeat used a restored Cloud workspace. Each log identifies the test fixture and dependency hashes. The first fixture predates the optional lookup loop.

| Trial | Pairs | Index ms | JVM to first tick ms | First shared XP ms | First hand-in ms | Second shared XP ms |
| --- | ---: | ---: | ---: | ---: | ---: | ---: |
| First | 10,000 | 591.2 | 7,795 | 72.9 / 52.3 | 45.0 / 11.8 | 20.0 / 2.3 |
| First | 100,000 | 5,984.9 | 12,335 | 105.3 / 67.5 | 49.6 / 15.4 | 25.6 / 3.2 |
| Probe | 10,000 | 5,739.3 | 22,222 | 165.5 / 128.8 | 120.8 / 84.8 | 41.4 / 5.7 |
| Probe | 100,000 | Watchdog | No first tick | — | — | — |

Transaction cells give wall time / current server thread CPU time. Wall time includes synchronous saves and checkpoint waits. CPU time excludes other threads and wait time. The difference does not isolate a single cause. The server reports index construction during FMLServerStartingEvent before the first gameplay tick. BENCH_READY measures JVM uptime at the end of that tick. Minecraft's earlier “Done” line can precede Forge's startup hook.

At 10k, the first lookup took 17.0 µs. The following 10,000 lookups took 2.46 ms together, p50 80 ns, p99 821 ns, max 43.1 µs. At 100k the restored workspace hit the [default 60-second watchdog twice](watchdog.txt) before gameplay. Both stacks show HandInJournal.scan during Questweft.starting. The second attempt used the same trial after the first shutdown. An independent audit was reading the original run concurrently. Storage conditions matter and these are individual measurements, not a predicted startup time.

**The first full reward exceeded 50 ms.** A full boot-time directory scan risks triggering the watchdog and does not guarantee a 50 ms budget for durable claims or payments. No running server in this comparison contained unresolved receipts. The direct lookup sample tests misses in the index of blocking operations after loading a settled history. File cache state was uncontrolled.

## Background verification

The [revised run](background.txt) used core `d7586c22c7d62f6b292ca149db1dddee24fb85c9e5f05416348a91979bdcb507`. The overworld load handler starts a worker. The running server can tick during the scan. A conflict check while the index is incomplete must raise Preparing. The fixture waits until both index readiness and tick 20 before using real operations. BENCH_QUERY gives that tick. Scan time overlaps JVM initialization and gameplay.

| Pairs | Worker ms | First tick uptime ms | Query tick | First lookup µs | Lookup p99 µs | First shared XP ms | First hand-in ms | Second shared XP ms |
| ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| 10,000 | 2,317.7 | 20,753 | 20 | 27.2 | 1.152 | 388.4 / 306.8 | 109.0 / 65.9 | 47.6 / 10.8 |
| 100,000 | 14,883.4 | 15,819 | 277 | 31.2 | 1.151 | 212.4 / 175.2 | 66.7 / 35.0 | 54.6 / 10.9 |

Both servers rejected the initial check during preparation and completed the payment and reward sequence once ready. The 100k server ticked for 13.7 seconds between first tick and first accepted query. The 10,000 alternating lookup samples took 10.37 ms and 7.21 ms in total, respectively. Neither first complete claim nor first complete payment met 50 ms. The new directories were freshly populated from the stopped seed and do not reproduce the earlier cold filesystem state. The worker did not run for a full watchdog interval during either passing run. These measurements distinguish the low index lookup cost from the much higher end-to-end operation cost. They do not establish a capacity limit.

## Operator command on the final candidate

The [final listing trial](listing.txt) used core `dbf8d6523a75d67d6261bdcdaa10a384102bddd36273aaa4fac6702046ec5a99`. After the first shared XP reward and before the first hand-in, the server executed `/questweft receipts` as the console. The timer includes command dispatch, permission checks, first-page retrieval and console output. Both successful commands reported zero open receipts. The fixture independently checked `after(null, 21)` and `openCount()` after stopping the timer. Both servers rejected the early lookup during startup and passed the inventory, XP, replay and disk checks.

| Pairs | Worker ms | First tick uptime ms | Query tick | Lookup p99 µs | First shared XP ms | First listing ms | First hand-in ms | Second shared XP ms |
| ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| 10,000 | 1,825.5 | 15,111 | 20 | 0.891 | 177.22 / 136.87 | 6.38 / 6.39 | 65.93 / 29.88 | 44.11 / 6.30 |
| 100,000 | 14,795.4 | 15,196 | 264 | 1.082 | 151.61 / 106.11 | 10.12 / 10.13 | 61.96 / 36.40 | 43.88 / 6.46 |

This measures the common empty first page against a large settled history. It does not exercise a full page of open or damaged receipts.

## Procedure

Start in [tools/forge-1.12.2](../../../../tools/forge-1.12.2/) with the [repeat trial prerequisites](../traffic/repeat.md), Java 8 and the same production JAR at seed and restart. To upgrade the test world as in the listing trial, keep the synchronous seed, populate both sizes, set MODULE to the absolute revised Forge module path, run `bash receipts/compile.sh "$base/updated"` and copy its `mods/repeat.jar` to each trial’s mods directory before starting with PROBE=true. The runner selects the core JAR from MODULE. The server binds loopback port 25765. Each preparation requires a new directory and free disk space for 220,000 files. The current fixture requires the background-index and paged listing APIs. Use PROBE=true for the lookup sample. Substitute the fresh path printed by the preparation command.

```bash
bash receipts/prepare.sh
base=diag-run.receipts.XXXXXX
python3 receipts/populate.py "$base"
PROBE=true bash receipts/run.sh "$base"
python3 receipts/audit.py "$base"
```

The [fixture](../../../../tools/forge-1.12.2/receipts/ReceiptBench.java) loads a stopped world with five bread and an unclaimed repeatable team reward. The [generator](../../../../tools/forge-1.12.2/receipts/populate.py) expands one legitimate settled payment into distinct synthetic operation UUIDs and paired guards with fresh CRCs. This measures history size, not the cost of making 100,000 payments. At or after tick 20, once verification is complete, the deterministic WeftA Forge FakePlayer claims seven XP, delivers three bread under a fresh operation, then claims another seven XP. Both payments are replayed and a duplicate reward claim attempted. No TCP client participates.

The [independent audit](../../../../tools/forge-1.12.2/receipts/audit.py) reads stopped player and team NBT and checks pair counts and filenames. It verifies CRC, header, UUID, payer, guard payload and stage for the four actual operations and three synthetic pairs. Set FULL=true for all pairs as used in first.txt. Expected totals are two bread, 14 XP, zero task progress, no active team claim and three additional settled operations per trial.
