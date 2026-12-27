# Validation scope

## Automated checks

These checks cover the 0.0.1 development preview. Build each target independently and install the core into Maven Local before running the matching adapter builds. The [fixture instructions](api.md) describe the test profiles.

| Target | Core | Create | Mekanism | AE2 | Refined Storage | Total |
|---|---:|---:|---:|---:|---:|---:|
| Forge 1.12.2 | 17 | 4 | 5 | 8 | 8 | 42 |
| Forge 1.16.5 | 15 | 8 | 8 | 7 | 6 | 44 |
| Forge 1.20.1 | 13 | 11 | 9 | 11 | 4 | 48 |
| NeoForge 1.21.1 | 13 | 11 | 9 | 11 | 11 | 55 |
| NeoForge 26.1.2 | 14 | — | — | — | 11 | 25 |

The JVM checks include upstream binary contracts, identity and resource accounting, condition boundaries, malformed compound expressions and one million operation updates per core version. The separate [load harness](../tools/FactoryLoad.java) compares 6,368,372 operations against a reference counter over 3,600 ticks. It covers 10,000 simulated machines and 100 teams. It measures event accounting in isolation. Server TPS, packet volume and loaded-world traversal require separate measurements.

The [contract replay](../tools/ContractReplay.java) exercised each packaged core JAR against an independent queue of absolute timestamps. All five targets matched for one million randomized updates each, including simulated FTB resets, server restarts, tick wrap and window edits. This checks rolling arithmetic in isolation. To reproduce, run `tools/replay-jar.sh path/to/core.jar` from the repository root with the matching JDK on PATH.

On a shared cloud worker, the busy run measured 29.68 ms at the 99th percentile and 91.92 ms at maximum per simulated tick. With less contention those values were 1.25 ms and 13.24 ms. Both runs matched the reference count. These timings include JVM and scheduler pauses.

## Game checks

Tests run with dedicated game processes and synthetic team data. Fresh Forge 1.20.1, NeoForge 1.21.1 and NeoForge 26.1.2 processes restored earlier fixture snapshots. These fixtures do not test real accounts disconnecting, rejoining or changing teams in a persistent world.

* **Forge 1.12.2** — The five-module development pack uses FTB Utilities, the unofficial Create backport and mapped mods. The fixture set native stock and compound config fields programmatically, round-tripped them through NBT and packet buffers and opened the editor. It did not click Save. Format 3 metadata restored the English labels. Legacy Create reported a missing vertical framed glass texture. Both Gradle client runs lost the daemon on shutdown. The isolated direct editor run exited normally. The direct editor run was separate from the 20-mod startup. The large pack startup preceded the final shared-buffer and storage changes. Machine callbacks on this version have binary checks and still need live-world acceptance.
* **Forge 1.16.5** — The mapped development pack reached the native editor. Four task types passed FTB field save, compressed NBT disk reload and packet round trips. The fixtures cover stock, compound milestones, an internal Refined Storage craft and AE2 assembly. Both processing tasks preserved renewal, three batches of 32, a stick output filter and a 1,200 tick window.
* **Forge 1.20.1** — Core GameTests cover a barrel, unopened loot, multiple scopes, team isolation, sequential operations, duplicate rejection, a compound milestone and batch order reset. The editor preserved the bread filter and duration through cancel, save and reload. The combined fixture exercises the team sync packet, storage networks, a 16 RPM Create motor and an empty Mekanism cube.
* **NeoForge 1.21.1** — Core server tests cover the same contract cases. A native editor fixture verified that cancel preserved a 64-item target and saving and reloading changed it to 128 with the bread filter and 1,200-tick duration intact. Machine fixtures cover a running and stopped millstone, wheat to flour, belt pressing, package acceptance, interrupted factory power, two lanes, standalone smelting, QIO ownership, chemical replacement and matrix formation and disassembly, and two Quantum Entangloporters reading one shared buffer. The combined test exercises active AE2 and Refined Storage drives, three anchors across two networks, removal, progress clearing and unlinked barrel discovery inside an FTB Chunks claim.
* **NeoForge 26.1.2** — The offline editor test excluded the FTB translation title setter, which sends a server packet. The task threshold still went through FTB configuration, disk reload and display. The core barrel test verifies two distinct teams through the FTB stream codec, objective file reload and cross-process JSON5 progress recovery. Refined Storage has a separate controller fixture. Create and Mekanism lack qualifying stable releases in the reviewed sources. AE2 has prereleases only.
* **NeoForge 26.2** — The reviewed indices had no stable FTB Quests, Library or Teams artifacts.

## Reproduction caveats

A Forge 1.20.1 run that reused a world across different mod configurations failed the Refined Storage identity assertion. Controllers from the previous run activated before the fixture started. Their role in the failure is unconfirmed. The acceptance profiles now isolate worlds by mod list and the storage fixtures remove their controllers and drives after testing. After cleanup, two consecutive full Forge 1.20.1 runs in the same flat world passed all seven tests and restored the team snapshot. Keep the same profile for restart checks. Neither the first legacy title-screen run nor a mapped development client validates installation of every final production JAR.

## Remaining acceptance

* Full legacy gameplay parity, additional recipe paths, route verification, net deliveries, partial crafting retries and shared storage exposed through arbitrary proxies.
* A rolling count can be met by a burst. An unfinished rolling history clears after restart. A completed milestone can outlive the state it measured.
* Multi-client editor saves against a real server, live reward cycles, offline players, reconnections and loaded-world performance. Editor fixtures use temporary tasks and local configuration callbacks.
* Live Jenkins reconciliation, verified downstream CI and central publication and promotion. See [NsTut-CICD #1608](https://github.com/UpperMoon0/NsTut-CICD/pull/1608).

Use a disposable world. This preview has no stable release approval.
