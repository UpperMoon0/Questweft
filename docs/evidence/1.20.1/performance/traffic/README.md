# Storage exports during five resource reloads

The [combined factory workload](../soak/README.md) now has an optional traffic mode. After the original orders delivered 64 sticks and 81 nuggets, the fixture moved one of each from the destination barrel into AE2 and Refined Storage every 30 ticks. Native exporters returned them. The last 180 ticks allowed the queues to drain. This tests repeated export, with one initial craft per grid.

The [audit](audit.txt) checked conservation in 5,736 consecutive [observations](traffic.txt.gz). Both grids had one item queued at each reload, at ticks 330, 1530, 2730, 3930 and 5130. Deliveries advanced on both sides of every reload. Each grid exported 185 items and the barrel finished with its original contents. Each craft objective stayed at one for its owner and zero for the rival.

The two embedded player connections recorded 726 [encoded packets](packets.csv.gz) totaling 14,349 bytes before framing. All 83 progress packets agreed with physical output of 23 gravel and 60 ingots. The storage owner had no network client. The [samples](samples.csv.gz) include 5,990 ordinary ticks with median 9.347 ms, p95 52.422 ms and p99 327.161 ms. **321 ordinary ticks exceeded 50 ms**. The five synchronous reloads took up to 20.091 seconds. The shared host also ran other JVMs. The workload demonstrates correct delivery under load and misses a consistent 20 TPS target.

See [installed hashes](mods.sha256), [server totals](server.txt) and [trace](trace.csv.gz). This capture preceded the final receipt fence and pagination changes, the invalid storage filter diagnostics and the Mekanism selector changes. For the later server build see the [combined verification](../../review/README.md#combined-verification-after-the-second-review).

Build the fixture and prepare the stopped disposable seed as in the combined workload. Use a new output path and original adapter filenames. Only run the first command after accepting the Minecraft EULA. The second audits the committed evidence offline.

```sh
tool=tools/forge-1.20.1/factory-server/soak.py
WEFT_TRAFFIC=true LOOPBACK_EULA=true python3 -B "$tool" "$seed" "$out" "$coreJar" "$createJar" "$mekanismJar" "$ae2Jar" "$rsJar"
python3 -B "$tool" docs/evidence/1.20.1/performance/traffic
```
