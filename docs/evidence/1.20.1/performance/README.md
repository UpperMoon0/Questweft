# Accounting and persistence on Forge 1.20.1

Run the Java 17 core build, then `python3 -B tools/forge-1.20.1/performance/run.py` on Linux with readable `/proc/thread-self/schedstat`. The probe compiles a temporary copy of the repository's PersistenceLoad against the built jar. It leaves every rolling, peak, size, reload and expiry assertion in place and checks the event count. The input core jar SHA-256 was `82e6fe07de43e79f8ed47b5ed0e4fbb767feba1db4dca8ac1d44c01904a8a382`. Window, Quantity and WindowStore match cc614f4.

The [raw run](accounting.txt) used Corretto 17, a 512 MiB heap, two JVM processors and one accounting thread. The shared Cloud machine reported AMD EPYC 9V74, a four CPU quota and a 16 GiB cgroup limit. Other builds and game validation were active. The 100 teams and 10,000 machines generated 127,367,322 operations and 240 reloads over 72,000 ticks.

| Phase | Median ms | p95 | p99 | Maximum | Over 50 ms |
| --- | ---: | ---: | ---: | ---: | ---: |
| Accounting | 0.400 | 1.704 | 4.530 | 250.053 | 7 / 72,000 |
| Serialize and reload | 16.240 | 51.503 | 70.271 | 137.653 | 13 / 240 |

The slowest accounting tick (14,764) used 246.9 ms of thread CPU, sampled 4.46 ms of runnable queue wait and allocated 150,512 bytes. JVM collection time did not advance. Tick 66,038 used 0.61 ms of CPU with a 58 ms collection delta. Queue time and collection time can overlap. The probe reads them just outside each timed section. Linux scheduler updates can cross a sample boundary. Allocation is cumulative thread traffic, not retained memory. The worst combined serialization and reload used 136 ms CPU and 11,082,816 allocated bytes. The largest serialized snapshot was 1,672,016 bytes. Disk IO is excluded.

Keep rolling windows short, avoid synchronizing many large saves and benchmark with the actual world and heap before choosing a player limit. The [paired server runs](../factory/) include machine work, packet counts, unloads and checks for retained subscriptions. Their short embedded connections and this accounting run cannot establish prolonged client capacity.
