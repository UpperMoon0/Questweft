# Combined factory and two-team load on Forge 1.20.1

The first run stopped at [tick 551](before.txt). Create retained a cached recipe across data reload while its adapter discarded the identity. The next gravel appeared physically with no task credit. The rerun used the replacement Create adapter (SHA-256 starts with f13e7c39), core 036ede8 and earlier AE2, Refined Storage and Mekanism binaries from the [packaged restart installation](../../factory/README.md). See [all jar hashes](mods.sha256). The check still compares each physical count with the owner's task after every active tick.

The [server log](server.txt) and [audit](audit.txt) cover 6,060 samples, including 6,000 workload ticks with five synchronous saves and five resource reloads. A creative motor drove a Create millstone and a powered Mekanism basic smelting factory ran two lanes. The mill and factory finished the observation interval at 23 gravel and 60 ingots. Two embedded server players belonged to separate teams. Only WeftA received progress. Another fixture owner ran one AE2 order for 64 sticks and one Refined Storage order for 81 nuggets on real grids. Both orders started busy and delivered once. Both grids were online for 6,039 observations. This exercises one pair of orders followed by idle connected grids.

* All 83 FTB task progress packets matched the physical output tick, task ID and running count. Across both players the fixture recorded 726 packets totaling 14,349 encoded bytes before framing, compression or TCP. The storage owner has no network client. These are embedded connections, so they do not measure network latency.
* Each steady sample had 32 overlapping subscriptions, six cached readings and one explicitly ticketed test chunk. Ten cooldown samples after release had zero test chunk loads, forced tickets, tracked entries, subscriptions and readings. The tracked count covers the eight maps listed by FactoryLoad. Post-GC heap fell from 437,232,872 to 425,401,840 bytes. Two points cannot exclude a slow leak.
* For 5,990 ordinary ticks the server event interval had median 10.548 ms, p95 59.185 ms, p99 279.073 ms and maximum 3,336.928 ms. **435 exceeded 50 ms**. The five saves took 267 ms at median and the five reload ticks 18.60 seconds at median. The elapsed interval includes scheduling and all mods between Forge tick events. The [trace](trace.csv.gz) also preserves server tick timing and the explicit I/O interval.
* This was a contended Cloud machine (AMD EPYC 9V74, four-CPU quota, 16 GiB cgroup). Other game and build processes shared the host. The server used Corretto 17, two active processors, tiered compilation capped at 1 and a 3 GiB heap. Do not plan capacity from this run. Stage reloads outside active play, limit region size and repeat on the intended host before increasing team counts. See [the separate accounting profile](../README.md) for CPU and scheduling measurements.

## Reproduce

Use the [fixture setup](../../../../../tools/forge-1.20.1/factory-server/README.md) to build the fixture and prepare a stopped, loopback-only disposable seed. From the core checkout, use Java 17 and Python 3.11. After accepting the EULA, supply an unused output directory and optional matching replacement jar paths. The launcher copies the seed before changing any mods.

```sh
tool=tools/forge-1.20.1/factory-server/soak.py
LOOPBACK_EULA=true python3 -B "$tool" "$seed" "$out" "$coreJar" "$createJar"
python3 -B "$tool" docs/evidence/1.20.1/performance/soak
```

The second command independently checks [all samples](samples.csv.gz), [packets](packets.csv.gz), physical progress and delivery without launching Minecraft.
