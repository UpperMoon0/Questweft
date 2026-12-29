# Dedicated NeoForge 26.1.2 factory comparison

## Setup

Use JDK 25, Bash, Python 3, unzip, Linux with a display and a free TCP port 25700. Start with the **unstarted** loopback server in [the RS restart setup](../rs-restart-26.1.2/README.md#reproduction) using the same six mod jars, JDK 25.0.5.1, NeoForge 26.1.2.76, FTB Library 26.1.2.13, Teams 26.1.2.5, Quests 26.1.2.10 and RS 3.5.0. Use Questweft core 20d309e and the RS adapter d9247da. Both are MIT 0.0.1. Use that revision of the development core for the client project to reproduce the exact version. Only these two Questweft modules support this target.

~~~sh
cd tools/dedicated-load-26.1.2
python3 seed.py /path/to/unstarted-server
# seed is the first path printed. Retain it unchanged.
bash prepare.sh
# profile is the temporary Gradle project on the first line.
python3 run.py "$profile" "$seed"
# raw is the first output line. Export to an unused directory.
python3 -B audit.py /tmp/new-results "$raw"
python3 -B audit.py results
python3 -B test_audit.py
~~~

Use trusted jars only. The runner copies the stopped seed once and adds test classes to a disposable copy of the core jar. Do not distribute this jar or put it in an existing world. The two graphical development clients reuse their JVMs and reconnect to six separately launched dedicated servers. They wait for server readiness and acknowledge receipt of the tasks. They run with one available CPU each, a 512 MiB starting heap, 1800 MiB maximum heap and tier 1 compilation. The server uses the same limits plus Java Flight Recorder with profile settings. The test machine had a four-CPU quota on an Intel Xeon Platinum 8573C and 16 GiB cgroup memory. Other Cloud verification work shared the machine.

The stopped flat seed includes two vanilla furnaces and two distinct powered networks, each with a creative controller and an autocrafter. The recorded seed used the console steps in seed.py manually, including a harmless rejected gamerule command that is omitted from the script. Random ticks are disabled. The runner enforces peaceful difficulty on every copy. A pilot at easy difficulty allowed a slime to kill a player. It was rejected, and the driver now checks both players stay alive and connected. As with the [headless study](../load-26.1.2/README.md), overlapping areas do not convey ownership of the other team's machines.

## What the samples measure

* WeftA and WeftB use the offline UUID derived from each name. Each enabled team owns one furnace, one controller and one autocrafter. Both clients receive all objectives. The server changes their held item every 20 ticks. FTB locks teams with tracking off. Ten ticks after the initial lock let automatic login submissions drain.
* Each run records 20 baseline ticks, requests one forced chunk at 100,100 and waits until the factory position is ticking. The ticket wait is excluded. The next 40 ticks allow network formation. At sample 60, the driver binds the machines, starts 16 timed objectives per active team and warms up for another 40 ticks. Eight objectives require one furnace and eight require one network. The two endpoints of the network count once.
* At sample 100, each furnace receives one coal and one raw iron. Each network receives one iron block. The driver submits a two-stage RS task plan to each real autocrafter, using a test-supplied storage source. Unpacking produces nine ingots, then nine final crafting operations produce 81 nuggets. The fixture checks physical output against three LINKED processing objectives every tick. The separate [restart study](../rs-restart-26.1.2/README.md) uses a physical disk and exporter.
* Samples 100–379 cover 280 active ticks including submissions. Sample 330 flushes FTB and Minecraft state. Sample 350 reloads server resources. The other 278 ticks per run feed nearest-rank percentiles. Pre-to-post event time includes the test code and other mods. The last assertions and CSV formatting are outside the timer. Packet totals span the entire 280-tick interval including the reload, so a locked team can see control traffic. See [counter boundaries](../packet-load-1.21.1/README.md#counter-boundary) and the [separate steady traffic comparison](../packet-load-26.1.2/README.md).
* At sample 380 both teams are locked and unlinked and the sole forced ticket is removed. No block is removed. The next 160 ticks allow natural unload. Samples 540–559 require the area to be absent, zero forced chunks, and the same zero subscription, reading, search, binding and owner counts as the baseline. The output fields are zero placeholders outside active samples, so the checks do not reload the area. FTB progress survives. Heap checkpoints are used heap near the end of baseline and cleanup after explicit GC requests.
* The [audit](audit.py) verifies the recorded samples and both offline players' saved JSON5 task totals for every trial. It checks 320 elapsed ticks on all 16 active objectives per team. Untracked teams must have empty progress. Java Flight Recorder samples are extracted using [Samples.java](../factory-load-live/Samples.java). The exported TSV records epoch milliseconds, pause duration in nanoseconds and either GC or up to eight sampled server frames. The summary associates samples with each worst tick, every tick above 50 ms, and both I/O operations. Sparse frame and GC overlap cannot establish causation.

## Recorded results

The [six trials](results/summary.json) used [one stopped world](results/inputs.json) with 400 recorded ticks and two simultaneous offline connections per trial. Both furnaces and both RS jobs finished every time, producing two ingots and 162 nuggets per trial. Each active team retained one smelt, nine final operations and one job. No locked team gained credit. The eight negative tests reject wrong players, missing or foreign credit, missing subscriptions or packet fields, stale polling, remaining forced chunks and missing reloads.

Times are milliseconds. Heap values are MiB. The last two columns count outbound packets and encoded bytes summed across both connections. FTB is a subset of total traffic.

| Trial | p50 | p95 | p99 | Max | Above 50 ms | Save | Reload | Heap before / after | All packets / bytes | FTB packets / bytes |
| --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| one-1 | 13.329 | 80.326 | 151.752 | 257.255 | 26 | 655.324 | 8878.659 | 162.06 / 172.16 | 800 / 506289 | 240 / 14497 |
| overlap-1 | 14.173 | 92.547 | 385.641 | 515.35 | 25 | 674.185 | 11285.154 | 158.5 / 169.68 | 1032 / 520502 | 478 / 28916 |
| off-1 | 11.976 | 41.798 | 158.384 | 239.86 | 12 | 422.827 | 9136.629 | 157.5 / 171.6 | 1601 / 500973 | 2 / 78 |
| overlap-2 | 17.168 | 101.136 | 413.028 | 582.771 | 28 | 408.592 | 11143.092 | 157.67 / 171.71 | 1165 / 522170 | 478 / 28916 |
| off-2 | 15.256 | 100.99 | 152.935 | 199.861 | 39 | 464.168 | 13655.459 | 160.22 / 172.19 | 552 / 492130 | 2 / 78 |
| one-2 | 18.224 | 93.018 | 269.965 | 355.831 | 29 | 512.842 | 16102.41 | 160.9 / 171.58 | 827 / 507221 | 243 / 14677 |

Both off windows sent one 39-byte FTB packet per player. No Questweft tooltip payloads appeared during these trials. Neither client opened a tooltip. The dedicated windows include the save and reload in their packet counts. The timing samples also include explicit task submissions and fixture bookkeeping. The overlap runs' longest ordinary ticks exceeded half a second. Even off, one run exceeded 50 ms on 39 ticks. Of 159 ordinary ticks over budget, nine overlapped a recorded GC pause. Sampled frames included vanilla block storage lookups and method-handle calls. Collection, simulation, scheduling and the workload all contribute to these timings. They cannot be separated with this design.

Every trial released the ticket, unloaded the factory and returned all six monitored map sizes to zero. Heap ended higher in every mode, including off. These short observations cannot rule out a slow leak or establish a sustainable player count.
