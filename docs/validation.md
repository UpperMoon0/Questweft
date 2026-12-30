# Validation scope

## Factory trials and timing limits

The [Forge 1.16.5 workshop](evidence/1.16.5/workshop/README.md) exercised links, a blocked furnace, two completed batches and a personal payment with a replayed UUID. Five owner tasks survived restart. The fixture used simulated players. See the [connected chapter trial](evidence/1.16.5/one-minute/README.md) for editor and network behavior and the [separate receipt test](evidence/1.16.5/receipts/README.md) for startup preparation.

In [two Forge 1.16.5 factory runs](evidence/1.16.5/capacity/README.md), 113 and 30 of 3,594 steady ticks exceeded 50 ms. Saves and reloads produced longer stalls. The [NeoForge 1.21.1 two-client trial](../tools/profile-1.21.1/README.md) recorded 137–222 ms p99 on a shared host. Even the disabled control reached 145 ms. These runs establish no safe production capacity. Test representative player counts, overlapping networks and saves on the intended server before increasing the workload.

## Forge 1.16.5 provider removal

The [seven-boot audit](evidence/1.16.5/provider-matrix/README.md) checked the full pack, Core alone, each integration in isolation and the restored pack. Nine definitions and two team ledgers matched their original bytes. Missing objectives stayed inactive. This dedicated-server test used a probe build and no connected players. Removing mods can still destroy world content. Back up the entire instance first.

## Account-free replay

The [UUID test](../tools/UuidReplay.java) passed against the Forge 1.12.2, 1.16.5, 1.20.1 and NeoForge 1.21.1, 26.1.2 packaged cores. Each run used 10,000 deterministic player pairs. Recreating an equal UUID did not bypass the duplicate guard. A rival team and a newly assigned party could not reuse the original token. Completed, excess and underfunded personal offers were refused. This is a JVM test of the event ledger and payment rules. Minecraft save and network behavior require the [separate loopback profile](api.md#account-free-multiplayer-checks).

### Two-player save and reconnect

On NeoForge 1.21.1 with FTB Quests 2101.1.42, Library 2101.1.41 and Teams 2101.1.12, two local clients connected to a disposable GameTest server. The server checked the expected offline UUIDs. One player spent one of five bread, edited a stock goal to 96 and disconnected. The other client observed 96. The first player reconnected with four bread, one personal unit and the edited goal.

In one party, payments of one and two units produced a shared bar of two. Each player then finished their own order for seven XP. Leaving and trying to pay again did not repeat the reward. A separate shared contract received four offers and four claims, resulting in one debit and one payout. Both clients observed the same three hopper transfers, and only the remaining party saw two more after the split.

The server reported a passing GameTest and saved all dimensions. A separate check of the compressed player files found the partial receipt in the first player's previous save and three units in each final save. The launcher now checks those fields at disconnect and shutdown. These checks do not simulate a power loss during the filesystem write.

## Installed combined packs

Install the listed loader in a disposable directory with the [pinned FTB dependencies](compatibility.md), Questweft and all available adapters and their dependencies. The 1.20.1 fixture also installed GuideME and MixinExtras 0.4.1. Use a separate world for each mod list. Start the loader's dedicated server on loopback, wait for startup, run `help questweft`, `save-all` and `stop`. The table identifies the tested core by the first 12 hexadecimal digits of its SHA-256. All runs below used normal packaged JARs, without development source sets.

| Loader | Core digest prefix | Adapters | Server result |
| --- | --- | ---: | --- |
| Forge 14.23.5.2864 | `39e2492d707e` | 4 | Started, listed personal orders, saved and stopped |
| Forge 36.2.42 | `1a2cb42a2af2` | 4 | Started, listed personal orders, saved and stopped |
| Forge 47.4.21 | `d9d93ff9e722` | 4 | Started, listed personal orders, saved and stopped |
| NeoForge 21.1.240 | `3dbfd684fa9f` | 4 | Started, listed personal orders, saved and stopped |
| NeoForge 26.1.2.76 | `1de089f30884` | 1 | Started, listed personal orders, saved and stopped |

The installed client on each row reached the main menu under software rendering and exited normally. Client and dedicated server manifests matched for every tested mod, including all 22 Questweft runtime artifacts. Each client used a synthetic offline UUID. The software renderer reported unsupported GLSL 4.60 on 1.20.1 and 1.21.1. The menu checks do not establish compatibility with every in-world shader. Authentication, Realms and update services were unavailable. These checks do not require online services. The launcher must exclude the actual vanilla client filename from the Forge or NeoForge module path where the loader supplies an ignore list. An initial attempt on 1.20.1 and 1.21.1 substituted the loader profile name and caused a duplicate Minecraft module error.

The 1.12.2 menu reported 19 active mods. Java 8 treated the legacy AE2 signature as unsigned because its signing algorithm is disabled. No security policy was relaxed. Forge also reported missing `minecraft:textures/block/texture.png` and `create:textures/block/palettes/vertical_framed_glass.png` resources. Client startup does not verify gameplay, integrated saves or the editor on that installed pack.

## Automated checks

JVM counts and artifact replays apply to the packaged candidates. In-game evidence combines runs across development revisions. The modern standalone editor, KubeJS and selected machine fixtures predate the player hand-in and best-window changes. The 1.21.1 connected test covers the newer commands and stock edit synchronization. All profiles use disposable worlds or temporary tasks.

These checks cover the 0.0.1 development preview. Use the [staged core binaries](api.md) when repeating adapter builds. The [fixture instructions](api.md) describe the test profiles.

| Target | Core | Create | Mekanism | AE2 | Refined Storage | Total |
|---|---:|---:|---:|---:|---:|---:|
| Forge 1.12.2 | 50 | 11 | 8 | 17 | 13 | 99 |
| Forge 1.16.5 | 47 | 18 | 17 | 15 | 12 | 109 |
| Forge 1.20.1 | 45 | 28 | 18 | 15 | 10 | 116 |
| NeoForge 1.21.1 | 45 | 28 | 18 | 15 | 21 | 127 |
| NeoForge 26.1.2 | 46 | — | — | — | 21 | 67 |

The JVM checks include upstream binary contracts, identity and resource accounting, condition boundaries, malformed compound expressions and one million operation updates per core version. The separate [load harness](../tools/FactoryLoad.java) compares 6,368,372 operations against a reference counter over 3,600 ticks. It covers 10,000 simulated machines and 100 teams. It measures event accounting in isolation. Server TPS, packet volume and loaded-world traversal require separate measurements.

The [contract replay](../tools/ContractReplay.java) exercised each packaged core JAR against an independent queue of absolute timestamps. All five targets matched for one million randomized quantity updates, 100,000 peak updates and 100,000 consecutive interval updates each, including simulated FTB resets, server restarts, tick wrap and window edits. This checks rolling arithmetic in isolation. To reproduce, run `tools/replay-jar.sh path/to/core.jar` from the repository root with the matching JDK on PATH.

In the earlier counter-only benchmark on a shared cloud worker, the busy run measured 29.68 ms at the 99th percentile and 91.92 ms at maximum per simulated tick. With less contention those values were 1.25 ms and 13.24 ms. Both runs matched the reference count. These timings include JVM and scheduler pauses.

An earlier persistent store benchmark ran 6,368,372 events across 100 teams, with 12 full serialization and reload cycles. Each team matched its reference counter at each tick and after each reload. The largest serialized payload was 835,766 bytes. Accounting took 3.27 ms at the 99th percentile and 8.65 ms at maximum in that run. The earlier run with concurrent builds and clients measured 23.03 ms and 266.98 ms respectively. The timing excludes serialization, loaded blocks, FTB progress updates and packets. Results on this contended worker cannot establish server capacity.

The longer run used 72,000 simulated ticks, 10,000 machines and 100 teams. Rolling and peak counters matched across 127,367,322 operations and 240 save and reload cycles. The largest snapshot occupied 1,672,016 bytes. On a low-priority process sharing CPU with Minecraft instances and builds, the 99th percentile reached 91.88 ms with a 1.39 s maximum. With fewer competing processes, the same 64 MiB test recorded 6.12 ms at the 99th percentile and 606.56 ms at maximum. The accounting thread used 4.44 ms of CPU at the 99th percentile and 490.31 ms at maximum. Both runs exceeded the 50 ms tick budget on the slowest tick. Repeat on the intended server before choosing capacity. Run `bash tools/factory-load.sh 72000` to exercise the same workload.

A third run with `QUESTWEFT_HEAP=512m bash tools/factory-load.sh 72000` matched the same counts and snapshot sizes. Accounting took 1.61 ms at the 99th percentile. Two of 72,000 ticks exceeded 50 ms. Tick 230 was the slowest at 80.08 ms. CPU time reached 1.42 ms at the 99th percentile and 77.15 ms at maximum. Worker load also changed, so these differences cannot be attributed to heap size alone. All three runs exclude serialization time.

The KubeJS dispatch harness tests both Java loader shapes in Node and rejects unsafe numeric amounts. Separate KubeJS and Rhino server runs on 1.20.1, 1.21.1 and 26.1.2 executed the native script smoke test. Forge 1.12.2 loaded the same script in the client with its legacy logger and Nashorn runtime. A 1.16.5 development client with Rhino 1605.1.5-build.75 and KubeJS discovered the plugin. A test-only ServerScriptManager instance executed the server script on the title screen. This checks discovery and dispatch without a connected 1.16.5 server. The scripts checked operation identity and rejection of fractional amounts. The Java event path is exercised separately. The resource catalog check compares registered IDs, English labels, provider methods, script calls and documentation on each build.

## Game checks

The GameTest profiles use synthetic teams except for the 1.21.1 loopback profile. Fresh Forge 1.20.1, NeoForge 1.21.1 and NeoForge 26.1.2 processes restored earlier fixture snapshots. These fixtures do not test real accounts disconnecting, rejoining or changing teams in a persistent world.

* **Forge 1.12.2** — The five-module development pack uses FTB Utilities, the unofficial Create backport and mapped mods. The fixture set native stock, compound, item production, fluid production and efficiency fields programmatically, round-tripped them through NBT and packet buffers and opened the editor. It did not click Save. Format 3 metadata restored the English labels. Legacy Create reported a missing vertical framed glass texture. The Gradle client runs lost the daemon on shutdown, including the updated grace editor run. An earlier isolated direct editor run exited normally. The direct editor run was separate from the 20-mod startup. The large pack startup preceded later integration changes. Machine callbacks on this version have binary checks and still need live-world acceptance.
* **Forge 1.16.5** — The mapped development pack reached the native editor. Eight task types passed FTB field save, compressed NBT disk reload and packet round trips. The fixtures cover stock, compound milestones, furnace production settings, efficiency, internal crafting and completed orders in Refined Storage, plus assembly and requested assembly in AE2. The four storage tasks preserved renewal, three batches of 32, a stick output filter and a 1,200 tick window.
* **Forge 1.20.1** — Core GameTests cover a barrel, unopened loot, multiple scopes, team isolation, sequential operations, duplicate rejection, a compound milestone and batch order reset. The editor preserved the bread filter and duration through cancel, save and reload. The combined fixture exercises the team sync packet, storage networks, a 16 RPM Create motor and an empty Mekanism cube.
* **NeoForge 1.21.1** — Core server tests cover the same contract cases. A native editor fixture verified that cancel preserved a 64-item target and saving and reloading changed it to 128 with the bread filter and 1,200-tick duration intact. Machine fixtures cover a running and stopped millstone, wheat to flour, belt pressing, package acceptance, bucket draining and blocked tank retries, interrupted factory power, two lanes, standalone smelting, QIO ownership, chemical replacement and matrix formation, cell and provider readings, shared identity and disassembly, and two Quantum Entangloporters reading one shared buffer. The combined test exercises active AE2 and Refined Storage drives, three anchors across two networks, removal, progress clearing and unlinked barrel discovery inside an FTB Chunks claim.
* **NeoForge 26.1.2** — The title screen has no bound world item components. After the first attempt failed when constructing a registry-backed stack, the picker test used a local holder for bread with empty components. The offline editor test excluded the FTB translation title setter, which sends a server packet. The task threshold still went through FTB configuration, disk reload and display. The core barrel test verifies two distinct teams through the FTB stream codec, objective file reload and cross-process JSON5 progress recovery. Refined Storage has a separate controller fixture. Create and Mekanism lack qualifying stable releases in the reviewed sources. AE2 has prereleases only.

All five client fixtures checked the 40-tick grace setting. The Forge 1.12.2 and 1.16.5 fixtures also checked packet alignment. On 1.16.5 the screenshot shows the processing controls, while the log contains the stock settings. The item selection tests replaced apple with bread while retaining the north-facing filter. These captures cover the configuration change. Later internal rollback, cleanup and legacy player continuity fixes were exercised by subsequent builds.

### Multiplayer, shared reads and rate tests

* The [local multiplayer profile](api.md) uses two software-rendered development clients with distinct FTB teams. Both clients read the quest data received from the server. Team A saw 37 bread and 13 production credits after two submissions sharing a token. Team B saw five bread and zero production. A edited the threshold from 64 to 96 using the native FTB configuration and edit packet. B saw 96. The server revoked the temporary editor permission. After reconnecting, A still saw 96. After eight further production credits, A saw 19 bread and 21 cumulative credits. The server reported eight in the live window and 13 as the best. B saw three bread with zero production. The server rejected an excess offer, then debited three of five loaves in survival. The second team received zero credit. Two hand-ins of three loaves and two reward claims yielded six XP and reset the order twice. The players then formed one FTB party and explicitly linked a hopper. Both clients saw three transfers after three loaves reached the barrel. Both former teams had zero transfer credit. After B left, A saw five total transfers. B saw zero transfers and 11 bread in a newly linked personal barrel. The production callback is synthetic. The hopper pushes use a live block. The listener is restricted to loopback. One concurrent run timed out during client configuration. Another stopped in NeoForge early window initialization. The successful rerun disabled early window control in the temporary client profiles.
* A 1.21.1 server fixture links 256 real barrels. It evaluates 32 tasks twice on each of 100 ticks. It alternates between 512 and 513 items, requiring exactly 25,600 probe reads. Instantaneous stock checks share a per-tick aggregate for matching teams, regions, filters, metrics and aggregation modes. Timed checks still compare source identities. The last round also checks that the highest value is independent of the sum. Removing a linked barrel invalidates the total until explicit unlinking. The remaining 255 barrels then contribute 510 items.

On the shared development worker, timings for the 64 measurement calls per tick were as follows. Each run lasted 100 ticks. Different concurrent loads, JIT warm-up and scheduler pauses affect the results. The fixture uses real barrels with a simple slot probe. The numbers exclude world setup, the rest of the server tick and the final unlink assertions.

| Stock aggregation | Mean per tick | Slowest tick |
|---|---:|---:|
| Separate aggregates, run 1 | 30.11 ms | 96.07 ms |
| Separate aggregates, run 2 | 24.52 ms | 403.84 ms |
| Shared aggregate, first run | 2.52 ms | 116.63 ms |
| Shared aggregate, second run | 1.42 ms | 7.27 ms |
| Shared aggregate, removal fix | 2.90 ms | 27.22 ms |
| Combined pack with hand-ins, run 1 | 3.28 ms | 17.65 ms |
| Combined pack with hand-ins, run 2 | 1.82 ms | 6.15 ms |

This checks sharing under a common subscription. It does not establish a production TPS limit.

* A 1.21.1 sequential quest uses two different evidence types for the same operation. The first completion must leave the next step locked for that token. A new operation may advance it. Providers must reuse the same token for all evidence from one operation in a tick.
* On 1.20.1 and both NeoForge ports, the exclusive payment fixture covers the wrong source, ambiguous orders, excessive quantities, a failed debit, reentry, duplicate submissions and exact completion.
* Each port checks sustained rates against 6,000 ticks of sliding sums. Tests include multiple events in the same tick, quantity overflow, reset, team isolation, delayed polling, pruning and saved-state recovery. An already earned completion survives a delayed poll. An unfinished rate expires after inactivity.

### Quantity and machine fixtures

* The 1.12.2 editor fixture checked the transformed furnace method and smelted a single ore in a detached tile. It also saved and reloaded the production interval and efficiency fields. This cannot establish server-side credit. The Gradle daemon disappeared after the window closed. The direct JVM run repeated the fixture and exited normally.
* On Forge 1.20.1, NeoForge 1.21.1 and NeoForge 26.1.2, a fueled furnace started with seven manually supplied ingots. Its one raw iron produced one more ingot. Only one counted. A linked hopper had three loaves and a full receiver. Blocked pushes earned zero. Emptying the barrel allowed three transfers without awarding a delivery. The same tests injected committed quantities to check duplicate rejection, energy direction, fluid filtering, movement versus surrender, and highest efficiency. Those injections do not certify third-party event sources.
* The Create 1.21.1 suite passed eight tests. A powered mill exercised local stress readings. The saw ran with test-supplied rotation and shortened processing time. It processed a filtered shaft recipe and rejected packages and non-matching inputs. The suite includes the shared operation token check for the last assembly step. It exercised assembly, smoking, mechanical crafting, package pickup and carriage travel along a test edge. A separate scheduled route on 1.20.1 and 1.21.1 reached its destination and consumed exactly three loaves. Ineligible parcels remained intact. The fixture supplies a conductor and suppresses carriage entity spawning. Full player-built routes remain open.
* The Mekanism 1.21.1 suite passed fourteen tests with Generators. They verified cable splits and reconnection, gas and item network identity, 250 mB of pipe delivery and idle reset. These include combining, sawing, the iron chain, chemical conversion and SPS reaction checks. SPS processing used forced formation. A full player-built SPS still needs verification.
* A Forge 1.16.5 integrated client ran AE2 and Refined Storage together for 420 ticks. AE2 recorded one assembly and one request, and the multistage CPU completed one eight-stick job. Cancelling a partial Refined Storage job left one operation and zero completed orders. The retry added nine operations and one completed order. The other team received no credit. This run used a combined harness. The separate test profiles compiled.
* The AE2 1.21.1 assembler test counted one operation for nine nuggets and checked retries and team isolation. The 1.20.1 and 1.21.1 CPU fixtures also exercised a multistage job through completion. Cancellation and an intermediate save must not count as completion.
* Refined Storage on 26.1.2 exercised upstream transfer strategies on a controller with test-attached storage. It imported 32, exported seven, returned 25 and removed a device. A second test exercised order cancellation and autocrafting completion. A multistage crafting fixture on Forge 1.20.1 and both NeoForge versions distinguished nine intermediate operations from one completed order. The transfer test does not cover actual block faces. The first run exposed an ambiguous method selector. The retry pinned the transfer descriptor on both NeoForge ports.
* The 1.20.1 furnace fixture initially skipped the FTB object index refresh, then encountered a persisted binding from that failure. It now refreshes the index and clears only the GameTest furnace position before binding a new synthetic team. Production binding rules are unchanged.

## Shared storage and payment regressions

The unit suite on each port checks cross-team reuse of the same operation object, reuse across different evidence types and exclusive payments, late callbacks, tick wrap, equivalent views and conflicting amounts. The comparison uses object identity. Equal quantities alone never merge inventories.

* Forge 1.12.2 ran the opt-in editor fixture in a fresh survival world on an integrated server. A non-operator could pay but could not use administrative unbind. Six loaves became two after four credited units. A failed debit, duplicate callback, excess offer and further payment after completion gave no extra progress. To repeat, use a disposable game directory, the editorTest Gradle profile and the client JVM option `-Dquestweft.paymentTest=true`. Check for `QUESTWEFT_PAYMENT_12_OK`.
* Forge 1.20.1 and NeoForge 1.21.1 and 26.1.2 use two real barrels with a test resolver declaring one an alias. The two linked views of 32 loaves must show 32. After the alias is rebound to another team, that team must receive zero. The same suites exercise exclusive payment reuse in both directions and nested delivery callbacks. This simulated alias does not validate every external storage mod.
* Two local NeoForge 1.21.1 clients sent four competing payment offers on a shared order and four reward claims. The server accepted one debit and one XP payout. After leaving, the former party member could not spend against the old terminal. New offers contributed two units to the party and one to the departed member's team. This checks ordinary server ordering within a running world. It does not establish crash atomicity or authenticated multiplayer behavior.

### Interrupted debit and recirculation

Forge 1.20.1 (8/8), NeoForge 1.21.1 (7/7) and NeoForge 26.1.2 (3/3) passed the updated server suites. A provider deliberately removed an item and threw before confirming the debit. The task gave no credit and refused that operation again within the tick. A subsequent valid operation succeeded. An exception cannot undo an external provider's inventory change. This test simulates a callback fault, not a process crash or a durable transaction.

A blocked hopper retained three bread. After the destination was cleared, the test returned the transferred stack to the hopper and let it push the same three bread again. Gross throughput increased by six. Delivery did not increase, and the furnace credited just the one newly smelted ingot.

## Reproduction caveats

The first repeated NeoForge 1.21.1 GameTest run lost the diagnostic order because GameTestServer created fresh level data and restarted the clock. The rollback guard discarded the old entries. The test-only startup fixture now reads Time from level.dat. The order must still come from the saved Questweft data. Production never overrides the clock. Both updated NeoForge runs passed all seven tests. The second process restored the rolling order and the FTB snapshot. Both combined Forge 1.20.1 runs passed eight tests, including the north-face barrel read and a rolling-order recovery on the second launch. The first full Create test attempt also collided with local core republication. The successful run used a fixed binary snapshot.


A Forge 1.20.1 run that reused a world across different mod configurations failed the Refined Storage identity assertion. Controllers from the previous run activated before the fixture started. Their role in the failure is unconfirmed. The acceptance profiles now isolate worlds by mod list and the storage fixtures remove their controllers and drives after testing. After cleanup, two consecutive full Forge 1.20.1 runs in the same flat world passed all eight tests and restored the team snapshot. Keep the same profile for restart checks. Neither the first legacy title-screen run nor a mapped development client validates installation of every final production JAR.

## How to interpret the evidence

The editor uses temporary tasks. The 1.12.2 and 1.16.5 hand-in and best-window controls and interval settings survived file and packet round trips. The 1.16.5 hand-in retained the team renewal setting. These editor fixtures exercised the configuration objects programmatically. The modern editor fixtures saved and reloaded 6,000 sustained ticks over a 1,200-tick window alongside separate stock and grace checks. The Forge 1.20.1 and NeoForge 1.21.1 fixtures switched from fixed intervals. The screenshots show selected fields. They do not verify every layout or mouse interaction. FTB control and disk checks do not send live edits between two authenticated players. Legacy 1.16.5 used a mapped development pack. The isolated Create and Mekanism machine suites used local core candidates. The combined server runs exercise co-registration with all four integration binaries. Hardware-dependent features and every recipe path have not been exercised in a combined world.

## Remaining acceptance

* Full legacy gameplay parity, additional recipe paths, player-built rail routes, additional delivery providers, additional partial crafting retries and shared storage exposed through arbitrary proxies.
* A basic rolling count can be met by a burst. Select sustained mode to require the quota in every trailing window. Unfinished rolling histories use saved game time. Older builds have no rolling buckets to recover. A completed milestone can outlive the state it measured.
* Multi-client editor saves and live reward cycles outside the 1.21.1 loopback profile, cross-server team changes and prolonged production-scale load. The 1.21.1 network fixture also exercises server persistence after native creation callbacks.
* Live Jenkins reconciliation, verified downstream CI and central publication and promotion. The original internal tracking reference was NsTut-CICD #1608.

Use a disposable world. This preview has no stable release approval.

## Follow-up evidence for #11 through #15

Use Java 21 for Minecraft 1.21.1 and NeoForge 21.1.240. Keep 0.0.1 and the [factory dependency versions](factory-restart.md). The [first combined and two-client excerpts](evidence/1.21.1/live-checks.txt) cover the work leading to 7bd6c90. [Follow-up results and binary hashes](evidence/1.21.1/review-checks.txt) cover the new filter rules, diagnostic reasons and receipt checks. Packaging and development GameTests use separate Gradle invocations. The integration builds used a local Maven directory containing the 0.0.1 core candidate and no remote publication.

| 1.21.1 module | Source checkpoint | Unit tests passed |
| --- | --- | ---: |
| Core | 20d309e | 52 |
| Create | [c007b2f](https://github.com/UpperMoon0/Questweft-Create/commit/c007b2f6e8f1f9388b65303fd79d39a81bcd3676) | 28 |
| Mekanism | [830c6fb](https://github.com/UpperMoon0/Questweft-Mekanism/commit/830c6fb3279f27da7498d10e603fde8e0b4934ab) | 18 |
| AE2 | [6e693b4](https://github.com/UpperMoon0/Questweft-AE2/commit/6e693b4209b6bb387c1eb5d2727fdbaa82ae59f9) | 15 |
| Refined Storage | [d9247da](https://github.com/UpperMoon0/Questweft-Refined-Storage/commit/d9247daafd239594a368efd8335d38eeff01fbea) | 21 |

All 134 tests ran without skips. Build each checkout separately. For adapter builds append `-PquestweftMaven=file:///absolute/path/to/local/maven`. Run the isolated Mekanism check in its checkout with the same property and `-Pacceptance :neoforge-1.21.1:runGameTestServer`. For the core combined run supply the directory containing all four adapter binaries and their pinned upstream dependencies, excluding FTB, Architectury and core.

```sh
./gradlew --max-workers=2 :neoforge-1.21.1:build
./gradlew --max-workers=2 -Pacceptance -PpackDirectory=/absolute/path/to/pack :neoforge-1.21.1:runGameTestServer
bash tools/replay-hand-ins.sh neoforge-1.21.1/build/libs/questweft-neoforge-1.21.1-0.0.1.jar
python3 -B -m unittest discover -s tools -p 'test_factory*.py'
```

* **#11** — [Recovery and operator procedure](orders.md) and [dedicated server interruptions](../tools/hand-in-server/README.md). The host test wrote conflicting compressed NBT snapshots with seven XP in the host record and fourteen in the guest file. It selected the correct record in each case and refused a missing host record. An integrated client crash has yet to be exercised.
* **#12** — [Packaged Create and Mekanism restarts](factory-restart.md) and [active network orders](storage-restart.md). Compare each run with its own hashes. The binaries predate later UI and receipt refinements.
* **#13** — [Editor procedure and coverage limits](editor-validation.md). Target type rules are supplied by the individual adapters.
* **#14** — All seven combined tests and sixteen isolated Mekanism tests passed. AE2 and Refined Storage rejected an unsupported filter, lost power and recovered when power returned. Dismantling a Mekanism matrix returned a structure failure. Repair restored its identity. A missing chemical ID returned a filter failure. These are original probe results. A separate check used a measured zero, an unknown value and a 90% full disk against a 75% maximum. Only a measured value below a minimum can trigger the low-stock hint. For a paused streak of 39/100, the reply reports 61 ticks remaining and 59/60 grace after the first miss. The reply arithmetic uses a constructed reply. A separate live streak reached 39, paused for one miss and resumed at 40. Client and server must both use the revised observation protocol.
* **#15** — The [six live factory runs](../tools/factory-load-live/README.md) include the workload, counts, timing distributions, sampled outliers and raw data. Core 3a78cb4 also passed 46 unit tests on NeoForge 26.1.2 with JDK 25. That run covers the idle cleanup change. The newer [26.1.2 server run](evidence/26.1.2/server.txt) includes 51 core tests and 21 adapter tests across the two Gradle builds. See the [editor captures](../neoforge-26.1.2/README.md#scripted-editor-check).

### Live tooltip evidence

Use JDK 21 and a local display. Generate the development launch files in the core checkout, then run the offline harness. It starts a disposable server and two named clients on loopback. The observer has no operator role.

```sh
./gradlew --max-workers=2 -PmultiplayerTest :neoforge-1.21.1:runClient :neoforge-1.21.1:runGameTestServer
QUESTWEFT_CAPTURE_HOVER=1 python3 tools/loopback.py
```

On cf1f1ff, WeftB kept the quest open through [missing link](evidence/1.21.1/stock-link.png), [denied](evidence/1.21.1/stock-denied.png), [measured zero](evidence/1.21.1/stock-zero.png), [5 of 64](evidence/1.21.1/stock-5.png) and [3 of 96](evidence/1.21.1/stock-3.png). WeftA saw 37 and 19 instead, edited the target and saw 96 again after reconnect. The first three states took 111 client tooltip callbacks and 63,573,899 ns in aggregate. This includes warmup. It excludes rendering, server processing, network latency and the later hover phases.

A later run with core b435d07 and the revised harness also captured the [prerequisite](evidence/1.21.1/stock-blocked.png) and [absent chunk](evidence/1.21.1/stock-unloaded.png). The quest stayed open during repairs. The server verified that viewing the task left the distant chunk absent. The processing tooltip showed the same four failures as stock. Only the repaired target showed a rate of zero items in 20 ticks. Separate server assertions preserved two recent outputs while a link was missing. The 193 timed stock callbacks took 104,644,999 ns in total, separate from the processing callbacks. The server hid status from spectators and when the prerequisite was blocked.

After the multiplayer run exits, pass its first printed directory to the second invocation. The restart mode copies the saved server directory without editing the quest files and uses the same offline observer on a new connection.

```sh
python3 tools/loopback.py --restart /absolute/path/to/completed/loopback/run
```

The first server accepted the author's real FTB edit from 64 to 96 and synchronized it to WeftB. The restarted server loaded 96 from the saved chapter before opening the listener. With 95 bread WeftB reported 95/96 incomplete. With 97 it reported 96/96 complete. This covers the one-time stock task. The [creation fixture](editor-validation.md) covers the separate sustained drafts.

A [1.21.1 proxy check](../tools/proxy-1.21.1/README.md) kept an authorized endpoint linked and changed the owner of the underlying barrel. WeftDiag saw 8 items, a permission message without the rival count, then 12 items. A corresponding [26.1.2 capture](../tools/client-26.1.2/evidence/private.png) also concealed the foreign stock. Both use test identity resolvers.

### Known outstanding checks

| Issue | Scope still to verify on 1.21.1 |
| --- | --- |
| #11 | [Native claim and split replay](../tools/hand-in-server/events-replay.txt) covers separate dedicated server restarts. A real integrated host interruption and external providers with their own transaction evidence remain untested. Unknown grants and providers without debit proof require operator reconciliation. The [party command rerun](../tools/hand-in-server/party-command.txt) covers verified automatic settlement, offline reassignment and recovery after saving team credit. |
| #12 | The forced exit follows a completed save. An interrupted write and independent rollback of upstream storage are untested. See [network runs](storage-restart.md) for the exact physical destinations and [machine runs](factory-restart.md) for output and rival totals. |
| #13 | The [1100 × 720 menu run](../tools/editor-network-1.21.1/README.md) checks seven placements by scripted mouse events and fourteen target states with a second player after restart. [Removal and reinstallation](../tools/missing-pack/README.md) cover RS and its adapter together. Other provider removals and preservation of prior progress remain untested. |
| #14 | The [non-operator screen captures](../tools/diagnostics-1.21.1/README.md) cover supply loss and repair on both networks and casing loss and repair on a Mekanism matrix. Rejoining during every failure and running down a battery without disconnecting the supply remain untested. A narrow 1.21.1 window cannot establish legacy layout fit. |
| #15 | The [two-client packet comparison](../tools/packet-load-1.21.1/README.md) measures new connected trials. Packet and timing results come from separate processes. No isolated hardware attribution, active storage jobs under load, long soak or capacity extrapolation. |

NeoForge 26.1.2 supports core and Refined Storage only. The four-integration comparison cannot run there. See [26.1.2 results by issue](acceptance-26.1.2.md) for the dedicated factory comparison, recovery, active RS restart, remote editing and tooltip repair checks. Forge 1.12.2, 1.16.5 and 1.20.1 are being verified separately. These results make no claims for those builds.

## Additional preview fixtures

The [Forge 1.20.1 bakery](evidence/1.20.1/examples/README.md) loaded a separate chapter from disk and exercised two barrels, a compound and an API debit. The typed provider test observed seven items and 125 mB. These results do not establish import of the workshop fixtures.

The [Forge 1.12.2 relay](evidence/1.12.2/traffic/README.md) recorded 33 request and reply pairs, 2,475 framed bytes, with one client. The separate accounting simulation exceeded 50 ms on four ticks in its first run and none in its repeat. Neither test establishes a live multiplayer capacity limit.

## NeoForge workshop imports

The [1.21.1 run](../tools/workshop-1.21.1/results.txt) and [26.1.2 run](../tools/workshop-26.1.2/results.txt) imported the five-quest chapter and the optional Java condition. Both worlds first ran without KubeJS or Rhino and then reopened with both. Owner progress remained 40, 40, 1, 2, 4 and 1. Rival progress stayed zero. The fixture submitted server-side measurements for deterministic player identities and paid through the surrender API. A real furnace produced the ingot. The script's unit checks ran, but its recipe callback was not exercised. See [installation and play](../examples/README.md#play-five-quests-on-neoforge).
