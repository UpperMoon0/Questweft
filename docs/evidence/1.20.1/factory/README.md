# Forge 1.20.1 factory and storage acceptance

## Packaged restart checks for #12

The [disposable fixture and commands](../../../../tools/forge-1.20.1/factory-server/README.md) use Forge 47.4.21, Corretto 17.0.21.1, four independent adapters and Questweft 0.0.1. The [five source revisions](controls.json) identify the gameplay builds. The 19 JAR hashes, initial level hash, launch flags, process exits and snapshots are recorded in [the shared barrel run](both.json). The fixture hash starts with `b5430ee46237`.

Dependencies were Architectury 9.2.14, FTB Library 2001.2.13, Teams 2001.3.2, Quests 2001.4.22, Create 6.0.8-289 slim, Ponder 1.0.91, Flywheel 1.0.5, Registrate MC1.20-1.3.3, MixinExtras 0.4.1, Mekanism 10.4.16.80, AE2 15.4.12 (QRpVsqDI), GuideME UD2nQxJx and Refined Storage 1.12.4 (ZITLFjjf).

The expected checkpoint was one gravel and two ingots, five pending inputs, active orders for 64 sticks and 81 nuggets, and zero order credits. One solid stack of stone occupied each of the 27 barrel slots. The fixture verified this condition before saving and again on resume. It opened three slots only after both root orders had finished internally. The expected final totals were four gravel, four ingots, 64 sticks and 81 nuggets in the barrel, one credit per storage job and no rival credit.

| Path | JVM exits | Gravel / iron at resume | Sticks / nuggets in storage at resume | Order credits at resume | Delivered sticks / nuggets | Final mill / factory / AE2 / RS credits |
| --- | --- | --- | --- | --- | --- | --- |
| Uninterrupted | 0 | 1 / 2 | 0 / 0 | 0 / 0 | 64 / 81 | 4 / 4 / 1 / 1 |
| Clean stop | 0, 0 | 1 / 2 | 0 / 9 | 0 / 0 | 64 / 81 | 4 / 4 / 1 / 1 |
| SIGKILL after save | −9, 0 | 1 / 2 | 0 / 0 | 0 / 0 | 64 / 81 | 4 / 4 / 1 / 1 |

Each path matched the expected totals. The nine nuggets on clean resume came from partial work before the check. Both networks reported busy, the RS task retained its original UUID and the barrel was still full. The fixture never resubmits on reload. Across all paths there was no premature or duplicate credit, rival credit or observed cancellation. Continuous uptime resets on process exit and counts active ticks within the current JVM.

The [disk audit](both-ledgers.json) checks the stopped copies' FTB team SNBT, binary hashes and console markers against the captured JSON. The task IDs ending in 2003, 2004, 2005 and 2006 respectively represent milling, smelting, the AE2 job and the Refined Storage job. Before each restart only the two machine counters were present. FTB did not persist the empty rival team. The runtime rival check read zero at every checkpoint. These fixed team IDs are synthetic and no player was connected.

The forced exit followed explicit FTB and world saves. No run interrupted an in-progress disk write. This scenario tested a blocked downstream destination. Neither network used the barrel as an external storage mount. The test did not unload an active job's chunk or force an upstream cancellation.

Related adapter requests are [Create #3](https://github.com/UpperMoon0/Questweft-Create/issues/3), [Mekanism #3](https://github.com/UpperMoon0/Questweft-Mekanism/issues/3), [AE2 #3](https://github.com/UpperMoon0/Questweft-AE2/issues/3) and [Refined Storage #3](https://github.com/UpperMoon0/Questweft-Refined-Storage/issues/3).

### Separate storage runs

The [AE2 snapshots](ae2.json) and [Refined Storage snapshots](rs.json) came from the same stopped seed and 19 identical binaries as the shared barrel. The restart fixture is recorded at [09b2b85](https://github.com/UpperMoon0/Questweft/commit/09b2b85). For each separate run only the selected network was built. Outputs stayed in internal storage. The millstone and smelting factory were present throughout.

| Network | Uninterrupted | Clean restart | SIGKILL after save |
| --- | --- | --- | --- |
| AE2 | 64 sticks, 1 credit | 64 sticks, 1 credit | 64 sticks, 1 credit |
| Refined Storage | 81 nuggets, 1 credit | 81 nuggets, 1 credit | 81 nuggets, 1 credit |

Every job was busy at both initial checkpoints, with zero finished items or credits. The active Refined Storage order UUID survived each restart. In both separate series the machines resumed with one gravel, two iron and five pending. They finished with four gravel, four ingots, no pending input and eight machine credits. The rival and inactive network received zero. The [AE2 disk audit](ae2-ledgers.json) and [Refined Storage disk audit](rs-ledgers.json) independently read the final FTB counters and the stop-time ledgers from each restarted world.

The three storage selections together exercised nine paths in fifteen dedicated server processes. These runs used the source revisions in [controls.json](controls.json), including core 62194d6. Subsequent changes to the separate load-comparison fixture do not alter these recorded binary hashes.
