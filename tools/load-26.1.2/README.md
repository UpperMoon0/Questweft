# NeoForge 26.1.2 load and credit checks

This smaller workload covers Questweft and Refined Storage on a real headless GameTest server. Each run places two iron furnaces and two independent Refined Storage networks, each with a creative controller and an autocrafter. Each furnace receives one raw iron and one coal. The two teams use deterministic IDs ending in 1 and 2.

| Mode | Active teams | Sustained subscriptions | Cached readings per active tick | Expected credits A / B |
| --- | ---: | ---: | ---: | ---: |
| off | 0 | 0 | 0 | 0 / 0 |
| one | 1 | 16 | 4 | 1 / 0 |
| overlap | 2 | 32 | 8 | 1 / 1 |

Both teams search the same six positions within a 4 × 2 × 2 region. Each team can only use its own links. Eight objectives per active team require exactly one online network and eight require exactly one furnace. The two network endpoints must resolve to the same network, and the other team's network must be distinct. A separate production objective receives normal smelt events from the primary link. The fixture compares every team's credit to its physical furnace output on each active tick and tests every sustained objective against the expected publication interval. It also checks the final FTB task totals on disk after shutdown.

## Reproduction

Run from this directory with Bash, Python 3.10+ and JDK 25. Place the two [pinned JARs](results/inputs.sha256) in their own directory. The first script creates a temporary copy of the core project with a single test fixture and disables JAR packaging. Gradle writes development launch commands without starting a client. The second script starts one JVM at a time and prints the location of the raw runs. Retain the raw directories if you want the full worlds and server logs.

~~~sh
bash prepare.sh
python3 run.py /path/to/temporary/project /path/to/two-jars
python3 -B audit.py /path/to/new-results --export-from /path/to/raw-runs
python3 -B audit.py results
python3 -B test_audit.py
~~~

The original run used Temurin 25.0.5.1+2, an Intel Xeon Platinum 8573C Cloud host, a four-CPU quota and a 16 GiB memory limit shared with other work. Each JVM used two active processors, tier 1 compilation, 512 MiB initial heap and 2304 MiB maximum heap. The 50 core production files matched commit `20d309e51c39203263291d97c47ee8715e34cf6c`. The adapter was Questweft Refined Storage 0.0.1, with Refined Storage 3.5.0. The loader was NeoForge 26.1.2.76, with FTB Library 26.1.2.13, Teams 26.1.2.5 and Quests 26.1.2.10. Each fresh world used seed zero. Minecraft's GameTest runner randomized the test coordinates recorded in [runs.txt](results/runs.txt).

## How to read the traces

Every process has 275 CSV rows. Five idle samples follow placement and network formation. The first 40 active ticks cover startup. Of the remaining 220 active ticks, tick 230 measures a synchronous FTB save and Minecraft save with a flush. The other 219 ticks form the steady sample. The final ten rows start ten ticks after unlinking and removing the machines. Their output columns use -1 to indicate that the furnaces no longer exist. The six transient counters cover the current and previous subscription maps, cached readings and region queries, owner entries and team link maps. Persisted progress is expected to survive removal.

Tick time starts at the highest priority server pre-tick event and ends in the lowest priority post-tick handler. This includes the fixture, checks and other mods. Work time surrounds just the direct task submission loop. Save time covers both save calls. Heap is JVM used heap, sampled once per recorded tick. The fixture requests collection five ticks before each idle and cleanup interval. JVM collection is not guaranteed. The timing summary uses nearest-rank percentiles. The runner uses accelerated GameTest ticks, so these measurements cannot establish interactive server capacity.

This workload exercises real powered networks and furnace production. No storage jobs, players, connected-client packets, resource reloads, process restarts of a saved world or chunk unloads are measured. It is a separate check from the five-module 1.21.1 [dedicated server comparison](../factory-load-live/README.md).

## Observed results

Numbers are milliseconds except the count over 50 ms and heap in MiB. The last column compares the median of each run with the off median of that repeat. Save is isolated synchronous I/O time. Heap shows the last baseline sample, the highest sampled value and the final cleanup sample.

| Run | p50 | p95 | p99 | Worst | >50 ms | Submission p50 | Save | Heap | Median change |
| --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| one-1 | 0.4671 | 1.2176 | 2.626 | 6.7353 | 0 | 0.2714 | 923.368 | 156.18 / 212.45 / 145.36 | 0.2846 |
| overlap-1 | 0.7218 | 2.211 | 3.1313 | 10.1958 | 0 | 0.4819 | 1207.945 | 156.86 / 223.14 / 146.69 | 0.5393 |
| off-1 | 0.1825 | 0.645 | 2.2445 | 4.7909 | 0 | 0.0001 | 1719.194 | 156.5 / 199.84 / 145.01 | 0.0 |
| overlap-2 | 0.7554 | 1.964 | 3.6824 | 8.6972 | 0 | 0.4488 | 1695.213 | 155.69 / 220.83 / 143.76 | 0.2946 |
| off-2 | 0.4608 | 1.9254 | 5.0043 | 56.8897 | 1 | 0.0002 | 1924.517 | 167.92 / 443.92 / 143.77 | 0.0 |
| one-2 | 0.5175 | 2.3427 | 27.3192 | 50.2152 | 1 | 0.2779 | 1030.325 | 156.69 / 212.69 / 145.97 | 0.0567 |

Across [1,650 samples](results/summary.json) all six runs produced two ingots apiece. Each active team received exactly one and ended with all 16 objectives at 260 consecutive ticks. Both off runs awarded zero. The six monitored map sizes returned to the idle baseline of zero in every cleanup row. The test retained the six active team JSON5 files to verify these final values independently.

Two of 1,314 steady ticks exceeded 50 ms. In [off-2](results/off-2.csv), index 158 took 56.89 ms with an empty submission loop. In [one-2](results/one-2.csv), index 45 took 50.22 ms with 45.82 ms inside submission. These spans include scheduling delays. No stack samples were collected, so the cause of either stall remains unknown. Save calls took 0.92–1.92 seconds, including saves with tracking off. The magnitude of run-to-run variation, the different GameTest placements and the shared Cloud host limit the conclusions to the measured runs.
