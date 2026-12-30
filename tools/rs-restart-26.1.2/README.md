# Refined Storage order recovery on NeoForge 26.1.2

This disposable dedicated server test exercises one real Refined Storage crafting order in three copies of the same stopped world. It uses Questweft and the Refined Storage adapter, both 0.0.1. The test mod is compiled separately. **Never install it on a regular server.** One branch deliberately halts the test JVM with exit status 71.

## Reproduction

Use Linux, Bash, Python 3.10+, unzip and JDK 25. Prepare a separate unstarted NeoForge 26.1.2.76 dedicated server. Install only the six runtime mods listed in [the input hashes](results/inputs.sha256). These are FTB Library 26.1.2.13, Quests 26.1.2.10, Teams 26.1.2.5, Refined Storage 3.5.0 and the two Questweft modules. Leave the libraries directory available to the copies. The script requires an accepted EULA, loopback bind, offline mode and no existing world. The recorded server used a flat world, seed 20261229, no structures, simulation and view distances 3 and disabled spawn protection.

~~~sh
cd tools/rs-restart-26.1.2
bash prepare.sh /path/to/empty-server
# Supply the temporary directory printed by prepare.sh.
python3 run.py /path/to/prepared-copy
python3 -B audit.py /path/to/new-results --export-from /path/to/prepared-copy
python3 -B audit.py results
python3 -B test_audit.py
~~~

The controller starts nine JVMs in sequence on 127.0.0.1 port 25702, with one visible processor, tier 1 compilation and 2 GiB maximum heap each. Keep the temporary directory for the full logs, disk data and branch worlds. Each branch copies the seed world, config and mods. Its seed digest hashes the sorted list of relative filenames and SHA-256 hashes of those files. The runtime libraries are shared by symlink.

## Protocol

The seed includes a powered controller, a drive with a real 1k disk, an autocrafter with an encoded iron-ingot pattern and an exporter pointing up into a barrel completely filled with 1,728 stone. A FakePlayer with the deterministic offline identity Weft26 supplies the disk's initial inventory tick. The fixture binds the autocrafter to the first of two fixed FTB team IDs. The rival has no link. The initial nine ingots, disk reference, chapter, objectives, binding and physical blocks must all survive the first shutdown.

Each branch submits one RS task plan using that pattern. The server runs normal crafting ticks. After two operations the fixture marks the autocrafter dirty and synchronously saves FTB data and the world. The uninterrupted control keeps running. The clean branch requests a normal shutdown. The forced branch halts immediately after that save returns. Neither resume phase submits work. The auditor requires the original RS task UUID to remain active at the first observation after a restart.

The fixture reapplies the export filter and invokes the exporter's real work method once per sampled tick in addition to normal ticking. It holds the barrel full for 15 attempts after all 81 nuggets are on disk. It then clears two stone stacks. The exporter must drain the disk into the barrel. Another JVM checks the same world for 25 further attempts after delivery. The final objective totals are read independently from the saved FTB team JSON5.

## Ledger and limits

Each line beginning with RS26 contains the phase, process tick, observed consecutive online ticks, disk UUID, active order UUID or dash, RS state, disk ingots, disk nuggets, pending ingots, pending nuggets, delivered nuggets, stone remaining, owner root credit, owner internal operations, rival root credit, rival internal operations, physical disk used count and explicit export attempts. The two item counts come from the connected network. The fixture reads the drive's single disk independently for its used count. Pending counts come from the live task's internal storage snapshot.

Every sample must account for 81 nugget equivalents across disk, job and barrel. The number of outputs must equal nine times the operation count. An active order must have no root credit. A missing or cancelled order, replacement disk or task, duplicated output, changed barrel while blocked, or rival credit fails the audit. The auditor never assumes an upstream cancellation is lost Questweft credit.

The fixture starts checking network availability at process tick 45. Uptime measures the continuously observed active provider with a network in that JVM. It does not include startup or downtime. Crafting can advance during startup before the first sample. The server keeps the test chunk forced. This run covers restart after a completed synchronous save and a full destination. It cannot establish recovery during a partial write or power loss, natural chunk unload, manual player initiation, multiplayer reconnect, multi-stage cancellation, or a destination shared with another adapter.

## Observed dedicated run

[The comparison](results/summary.json) follows disk `91bc7d10-7606-438a-90fa-44bfd1c9b983` in all three branches. Each branch had its own order ID. Both restarts resumed their original ID, with 45 nuggets and four pending ingots visible in the first sample. The server had already performed three more operations during startup. The control and both interrupted runs observed the same two operations, 18 stored nuggets, seven held ingots, zero job credits and zero deliveries at the active checkpoint.

| Path | Active checkpoint | First observation after process restart | Saved team totals after delivery |
| --- | --- | --- | --- |
| Uninterrupted | [Full control trace](results/control-control.txt) | No interruption | [1 job, 9 operations](results/control-owner.json5) |
| Clean stop | [Shutdown trace](results/clean-clean.txt) | [Same task running](results/clean-resume.txt) | [1 job, 9 operations](results/clean-owner.json5) |
| Forced halt | [Exit 71 trace](results/crash-crash.txt) | [Same task running](results/crash-resume.txt) | [1 job, 9 operations](results/crash-owner.json5) |

The [forced checkpoint team file](results/checkpoint-crash.json5) shows two internal operations and no completed job. It was copied after the forced exit while the next JVM was starting, before FTB loaded. The reproduction script now copies it before launching the next process. The [exit records](results/crash-exits.txt) cover the forced halt and both subsequent JVMs. The controller did not resubmit the order. The same barrel received 81 nuggets after the two slots opened, leaving the drive empty. All 25 post-delivery checks per branch retained 81 nuggets, one credited order, nine operations and no rival credit.

The offline JVMs logged public key lookup failures and a platform-specific debug appender error at startup. All ordinary process exits were zero. The run used no paid accounts or connected clients.
