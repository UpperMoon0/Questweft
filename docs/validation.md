# Validation scope

## Automated checks

These checks cover the 0.0.1 development preview. Build each target independently and install the core into Maven Local before running the matching adapter builds. The [fixture instructions](api.md) describe the test profiles.

| Target | Core | Create | Mekanism | AE2 | Refined Storage | Total |
|---|---:|---:|---:|---:|---:|---:|
| Forge 1.12.2 | 38 | 5 | 7 | 15 | 13 | 78 |
| Forge 1.16.5 | 34 | 17 | 13 | 14 | 12 | 90 |
| Forge 1.20.1 | 32 | 26 | 14 | 14 | 10 | 96 |
| NeoForge 1.21.1 | 32 | 26 | 14 | 14 | 21 | 107 |
| NeoForge 26.1.2 | 33 | — | — | — | 21 | 54 |

The JVM checks include upstream binary contracts, identity and resource accounting, condition boundaries, malformed compound expressions and one million operation updates per core version. The separate [load harness](../tools/FactoryLoad.java) compares 6,368,372 operations against a reference counter over 3,600 ticks. It covers 10,000 simulated machines and 100 teams. It measures event accounting in isolation. Server TPS, packet volume and loaded-world traversal require separate measurements.

The [contract replay](../tools/ContractReplay.java) exercised each packaged core JAR against an independent queue of absolute timestamps. All five targets matched for one million randomized quantity updates and another 100,000 consecutive interval updates each, including simulated FTB resets, server restarts, tick wrap and window edits. This checks rolling arithmetic in isolation. To reproduce, run `tools/replay-jar.sh path/to/core.jar` from the repository root with the matching JDK on PATH.

In the earlier counter-only benchmark on a shared cloud worker, the busy run measured 29.68 ms at the 99th percentile and 91.92 ms at maximum per simulated tick. With less contention those values were 1.25 ms and 13.24 ms. Both runs matched the reference count. These timings include JVM and scheduler pauses.

The persistent store benchmark also ran 6,368,372 events across 100 teams, with 12 full serialization and reload cycles. Each team matched its reference counter at each tick and after each reload. The largest serialized payload was 835,766 bytes. Accounting took 3.27 ms at the 99th percentile and 8.65 ms at maximum in the latest run. The earlier run with concurrent builds and clients measured 23.03 ms and 266.98 ms respectively. The timing excludes serialization, loaded blocks, FTB progress updates and packets. Results on this contended worker cannot establish server capacity.

The KubeJS dispatch harness tests both Java loader shapes in Node and rejects unsafe numeric amounts. It does not load Rhino. The resource catalog check compares registered IDs, English labels, provider methods, script calls and documentation on each build.

## Game checks

Server fixtures use synthetic teams except for the 1.21.1 loopback profile. Fresh Forge 1.20.1, NeoForge 1.21.1 and NeoForge 26.1.2 processes restored earlier fixture snapshots. These fixtures do not test real accounts disconnecting, rejoining or changing teams in a persistent world.

* **Forge 1.12.2** — The five-module development pack uses FTB Utilities, the unofficial Create backport and mapped mods. The fixture set native stock, compound, item production, fluid production and efficiency fields programmatically, round-tripped them through NBT and packet buffers and opened the editor. It did not click Save. Format 3 metadata restored the English labels. Legacy Create reported a missing vertical framed glass texture. The Gradle client runs lost the daemon on shutdown, including the updated grace editor run. An earlier isolated direct editor run exited normally. The direct editor run was separate from the 20-mod startup. The large pack startup preceded later integration changes. Machine callbacks on this version have binary checks and still need live-world acceptance.
* **Forge 1.16.5** — The mapped development pack reached the native editor. Eight task types passed FTB field save, compressed NBT disk reload and packet round trips. The fixtures cover stock, compound milestones, furnace production settings, efficiency, internal crafting and completed orders in Refined Storage, plus assembly and requested assembly in AE2. The four storage tasks preserved renewal, three batches of 32, a stick output filter and a 1,200 tick window.
* **Forge 1.20.1** — Core GameTests cover a barrel, unopened loot, multiple scopes, team isolation, sequential operations, duplicate rejection, a compound milestone and batch order reset. The editor preserved the bread filter and duration through cancel, save and reload. The combined fixture exercises the team sync packet, storage networks, a 16 RPM Create motor and an empty Mekanism cube.
* **NeoForge 1.21.1** — Core server tests cover the same contract cases. A native editor fixture verified that cancel preserved a 64-item target and saving and reloading changed it to 128 with the bread filter and 1,200-tick duration intact. Machine fixtures cover a running and stopped millstone, wheat to flour, belt pressing, package acceptance, bucket draining and blocked tank retries, interrupted factory power, two lanes, standalone smelting, QIO ownership, chemical replacement and matrix formation, cell and provider readings, shared identity and disassembly, and two Quantum Entangloporters reading one shared buffer. The combined test exercises active AE2 and Refined Storage drives, three anchors across two networks, removal, progress clearing and unlinked barrel discovery inside an FTB Chunks claim.
* **NeoForge 26.1.2** — The offline editor test excluded the FTB translation title setter, which sends a server packet. The task threshold still went through FTB configuration, disk reload and display. The core barrel test verifies two distinct teams through the FTB stream codec, objective file reload and cross-process JSON5 progress recovery. Refined Storage has a separate controller fixture. Create and Mekanism lack qualifying stable releases in the reviewed sources. AE2 has prereleases only.
* **NeoForge 26.2** — The reviewed indices had no stable FTB Quests, Library or Teams artifacts.

All five client fixtures checked the 40-tick grace setting. The Forge 1.12.2 and 1.16.5 fixtures also checked packet alignment. On 1.16.5 the screenshot shows the processing controls, while the log contains the stock settings. The 1.12.2 stock editor and the other modern screenshots show the grace field. These captures cover the configuration change. Later internal rollback, cleanup and legacy player continuity fixes were exercised by subsequent builds.

### Multiplayer, shared reads and rate tests

* The [local multiplayer profile](api.md) uses two software-rendered development clients with distinct FTB teams. Both clients read the quest data received from the server. Team A saw 37 bread and 13 production credits after two submissions sharing a token. Team B saw five bread and zero production. After A rejoined, A saw 19 bread with the original 13 credits and B saw three bread with zero production. The players then formed one FTB party and explicitly linked a hopper. Both clients saw three transfers after three loaves reached the barrel. Both former teams had zero transfer credit. The production callback is synthetic. The hopper pushes use a live block. The listener is restricted to loopback. One concurrent run timed out during client configuration. Another stopped in NeoForge early window initialization. The successful rerun disabled early window control in the temporary client profiles.
* A 1.21.1 server fixture links 256 real barrels. It evaluates 32 tasks twice within one tick, checks 512 items on each and requires exactly 256 probe reads. This checks sharing under a common subscription. It does not establish a production TPS limit.
* A 1.21.1 sequential quest uses two different evidence types for the same operation. The first completion must leave the next step locked for that token. A new operation may advance it. Providers must reuse the same token for all evidence from one operation in a tick.
* Each port checks sustained rates against 6,000 ticks of sliding sums. Tests include multiple events in the same tick, quantity overflow, reset, team isolation, delayed polling, pruning and saved-state recovery. An already earned completion survives a delayed poll. An unfinished rate expires after inactivity.

### Quantity and machine fixtures

* The 1.12.2 editor fixture checked the transformed furnace method and smelted a single ore in a detached tile. It also saved and reloaded the production interval and efficiency fields. This cannot establish server-side credit. The Gradle daemon disappeared after the window closed. The direct JVM run repeated the fixture and exited normally.
* On Forge 1.20.1, NeoForge 1.21.1 and NeoForge 26.1.2, a fueled furnace started with seven manually supplied ingots. Its one raw iron produced one more ingot. Only one counted. A linked hopper had three loaves and a full receiver. Blocked pushes earned zero. Emptying the barrel allowed three transfers without awarding a delivery. The same tests injected committed quantities to check duplicate rejection, energy direction, fluid filtering, movement versus surrender, and highest efficiency. Those injections do not certify third-party event sources.
* The Create 1.21.1 suite passed six tests, including the shared operation token check for the last assembly step. It exercised assembly, smoking, mechanical crafting, package pickup and carriage travel along a test edge. The fixture controls docking and suppresses entity spawning. Verify autonomous routes separately.
* The Mekanism 1.21.1 suite passed nine tests with Generators. These include the iron chain, chemical conversion and SPS reaction checks. SPS processing used forced formation. A full player-built SPS still needs verification.
* The AE2 1.21.1 assembler test counted one operation for nine nuggets and checked retries and team isolation. It does not exercise every multi-step CPU job.
* Refined Storage on 26.1.2 exercised upstream transfer strategies on a controller with test-attached storage. It imported 32, exported seven, returned 25 and removed a device. A second test exercised order cancellation and autocrafting completion. The transfer test does not cover actual block faces. The first run exposed an ambiguous method selector. The retry pinned the transfer descriptor on both NeoForge ports.
* The 1.20.1 furnace fixture initially skipped the FTB object index refresh, then encountered a persisted binding from that failure. It now refreshes the index and clears only the GameTest furnace position before binding a new synthetic team. Production binding rules are unchanged.

## Reproduction caveats

The first repeated NeoForge 1.21.1 GameTest run lost the diagnostic order because GameTestServer created fresh level data and restarted the clock. The rollback guard discarded the old entries. The test-only startup fixture now reads Time from level.dat. The order must still come from the saved Questweft data. Production never overrides the clock. Both updated NeoForge runs passed all seven tests. The second process restored the rolling order and the FTB snapshot. Both combined Forge 1.20.1 runs passed eight tests, including the north-face barrel read and a rolling-order recovery on the second launch. The first full Create test attempt also collided with local core republication. The successful run used a fixed binary snapshot.


A Forge 1.20.1 run that reused a world across different mod configurations failed the Refined Storage identity assertion. Controllers from the previous run activated before the fixture started. Their role in the failure is unconfirmed. The acceptance profiles now isolate worlds by mod list and the storage fixtures remove their controllers and drives after testing. After cleanup, two consecutive full Forge 1.20.1 runs in the same flat world passed all eight tests and restored the team snapshot. Keep the same profile for restart checks. Neither the first legacy title-screen run nor a mapped development client validates installation of every final production JAR.

## How to interpret the evidence

The editor uses temporary tasks. The 1.12.2 and 1.16.5 interval controls survived file and packet round trips. These editor fixtures exercised the configuration objects programmatically. The modern editor fixtures saved and reloaded 6,000 sustained ticks over a 1,200-tick window alongside separate stock and grace checks. The Forge 1.20.1 and NeoForge 1.21.1 fixtures switched from fixed intervals. The screenshots show selected fields. They do not verify every layout or mouse interaction. FTB control and disk checks do not send live edits between two authenticated players. Legacy 1.16.5 used a mapped development pack. The isolated Create and Mekanism machine suites used local core candidates. The combined server runs exercise co-registration with all four integration binaries. Hardware-dependent features and every recipe path have not been exercised in a combined world.

## Remaining acceptance

* Full legacy gameplay parity, additional recipe paths, route verification, net deliveries, partial crafting retries and shared storage exposed through arbitrary proxies.
* A basic rolling count can be met by a burst. Select sustained mode to require the quota in every trailing window. Unfinished rolling histories use saved game time. Older builds have no rolling buckets to recover. A completed milestone can outlive the state it measured.
* Multi-client editor saves against a real server, live reward cycles, party splits, player departures, authenticated reconnections and prolonged production-scale load. Editor fixtures use temporary tasks and local configuration callbacks.
* Live Jenkins reconciliation, verified downstream CI and central publication and promotion. See [NsTut-CICD #1608](https://github.com/UpperMoon0/NsTut-CICD/pull/1608).

Use a disposable world. This preview has no stable release approval.
