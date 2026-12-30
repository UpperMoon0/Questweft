# Two-client factory and repeatable controls on Forge 1.12.2

## Connected combined packs

[Long run](connected.txt) and [profiled repeat](profile.txt) include SHA-256 hashes of the actual dedicated-server jars, the two client readings and server observations. Each used Zulu 8u514, Forge 14.23.5.2864 and all five MIT 0.0.1 products. The first used [these revisions](../round-two/installed-builds.txt). The second used core 5332ae1 with later adapter candidates including external storage and chemical accounting. Compare hashes before extrapolating to later builds.

Two mapped clients using software rendering on Xvfb joined the loopback reobfuscated server under deterministic offline UUIDs. Each belonged to a distinct FTB team. Both watched the factory from nearby. No chunk ticket was installed by the fixture. The fixture supplied power, replenished ore, wound the crank, drained finished stacks and advanced the actual machines. AE2 and RS each crafted once, then exported 36 nuggets to their physical destination. The clients stayed connected throughout the measurement interval. Player login and the initial 50 ticks are outside that interval.

| Observation | Long | Profiled |
| --- | ---: | ---: |
| Samples | 7,200 | 2,400 |
| Iron ingots credited per team | 105 | 33 |
| Combined physical ingots | 210 | 66 |
| Primary string collected or present | 292 | 100 |
| Diamonds through three transporters | 144 | 48 |
| Encoded FTB progress messages | 6,118 | 2,038 |
| Median tick, ms | 6.72 | 10.19 |
| p95, ms | 42.32 | 62.38 |
| p99, ms | 283.35 | 316.74 |
| Ticks over 50 ms | 258 | 166 |
| Maximum, ms | 2,503.76 | 1,163.37 |

The long run delivered 60,378 bytes of progress payload before compression and fan-out. This excludes other packets. Both clients independently saw 105. Client sampling was periodic, so the shorter run's second client last logged 27 before disconnect. The final server ledger recorded 33 each. Sixteen subscriptions across two teams generated exactly 115,984 submissions including warmup in the long run. The fixture checks quantities independently against the inventories and checks that every hold stays live. This does not imply one physical capability read per machine for arbitrary filters.

Both runs unbound the two teams, disconnected the clients, observed zero idle subscriptions, zero forced chunks and an unloaded target, then saw the weak reference to a retired factory clear. The long run had 12 explicit collection checkpoints, with last live heap 5,508,480 bytes below the first. The last idle sample was 347,266,952 bytes. Save durations are listed in the logs. Sampling and explicit collection add overhead. This bounds the observation period and does not exclude every leak.

## Timing attribution

[Raw long samples](tickNs.json), [profiled samples](ticks.csv), [JFR intersections](jfr.txt) and [summary](timing.txt) retain the slow tail. The game clock covers a different interval from the Forge START to END marker. The observer clock wraps the sustained submission loop only. The JFR correlator verified all 2,400 marker ordinals and game durations. Server-thread CPU was less than half the marker duration in 164 of the 166 slow samples. In 36 slow ticks server-thread CPU itself exceeded 50 ms. The observer loop exceeded 50 ms of CPU twice, at samples 1013 and 1208. Samples include Bindings.of, FTBU claim collection and target resolution. Sample 2028 took 1,163 ms with 127 ms of server CPU and 1.14 ms of observer CPU. Its recorded stack was in Mekanism's MultiblockManager.tick. The only observed overlapping GC pause lasted 199.6 ms. Samples identify executing code and cannot assign all elapsed time to those frames. CPU gaps include scheduling and possible waits. Other builds and JVMs ran concurrently on the shared four-vCPU host. No timing cause is inferred for individual unprofiled outliers.

For this shared host even two connected teams with eight active measurements each exceeded the 50 ms budget. These are tested workload sizes, not a 20 TPS capacity guarantee. Use longer sample intervals for noncritical snapshots, bound monitored scopes, keep expensive durable hand-ins out of high-frequency processing and profile the deployment before increasing player counts. See also [the lower-contention baseline](../packbench/encoded/README.md). A high-volume simulation is not a connected player limit.

## Same-world controls and failures

The [initial controls](initial.csv), [second set](audit.csv), [second raw log](measured.txt) and [saved data](disk.txt) repeat 2, 0, 1, 1, 0, 2 teams in independent fresh processes with the same stopped seed. See [first saved data](initial-disk.txt). For zero, one and two teams respectively, counts repeated at 0, 87 and 170 encoded packets and 0, 792 and 1,552 payload bytes. The second set reached 1,313.59 ms at two teams and 232.72 ms at zero. The repeated counts are stable while wall times vary.

[Early activation](early-load.txt) caught offline storage before both clients were ready. A [remote observer run](remote-attempt.txt) missed a delivery at tick 850. The later fixture loads the line after login and places both players nearby. The earlier miss remains unexplained. Neither success establishes transport reliability outside the observed area.

## Reproduction

Use the [combined fixture setup](../packbench/README.md) and a fresh copy of the stopped storage seed with digest abc041acb425720e58142926fa117b70bf02025e0733c0621f6b62ae96ac22f9. From tools/forge-1.12.2 export BASE as the combined installation, CORE as the built module, INSTALLED as the parent of all built adapter checkouts and SEED as the stopped seed. Supply cached client dependencies and Xvfb as described in [connected history](../connected-history/README.md). Reserve loopback port 25786 and displays 121 and 122.

```bash
bash soak/run.sh
python3 soak/audit.py "$trial"
PROFILE=1 SAMPLES=2400 bash soak/run.sh
python3 soak/audit.py "$profile"
bash soak/profile.sh "$profile"
python3 soak/timing.py "$profile/ticks.csv"
```

Use the printed disposable directories for trial and profile respectively. The script derives the server fixture from the same PackBench source as the short controls. Use packbench/run.sh for those controls. [Upstream identifiers](providers.txt) record pin-specific class searches and registry constants.
