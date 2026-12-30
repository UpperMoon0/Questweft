# Two-client packet probe for Forge 1.16.5

This supplements the [factory load runs](../../../docs/evidence/1.16.5/factory.md) with packet counts from real connections. Keep this fixture out of distributed jars. Use a disposable Forge 36.2.42 server template with an accepted EULA, jars, libraries and the pinned mods from the factory test. Include all four packaged adapters but omit the production core. Set `MAPPED_MODS` to the directory of corresponding mapped adapters and upstream dependencies used for editor validation. ForgeGradle provides FTB, Architectury and Item Filters on the client classpath.

Run on a private Linux display with an available loopback port 25693. The server runs in offline mode. The clients have fixed offline identities, dummy tokens, software rendering and a localhost discard proxy for HTTP(S). Neither test username needs an account. Set `JAVA8` to the Java 8 JDK root. Use the usual Gradle JVM for compilation and the 1.16.5 cached client assets.

```sh
f=tools/forge-1.16.5/packets
d=$(mktemp -d)
mkdir "$d/gradle"
cp gradle/release.gradle "$d/gradle/"
cp LICENSE "$d/"
bash "$f/build.sh" "$d/export" -Porg.gradle.java.installations.paths="$JAVA8"
python3 -u "$f/run.py" "$SERVER" "$d/export" "$d/results"
python3 -B "$f/audit.py" "$d/results" "$d/evidence" > "$d/summary.json"
python3 -B "$f/audit.py" "$d/evidence" | diff "$d/summary.json" -
```

The runner creates a flat world with two processing objectives and sixteen sustained area objectives before any client enters. It stops the seed server, copies the seed for each workload and starts a new server JVM per copy. Two mapped client JVMs reconnect automatically. Both must see all 18 objectives and the server waits 60 ticks before sampling. Teams start locked. During the active phase the fixture unlocks only tracking teams, runs the same scripted submissions and changes held items on both players every 20 ticks. It locks both teams again when releasing the target. The players stay at spawn, beyond tracking range of the factory.

Each connection has a server-side Netty handler just before `packet_handler`. It counts Minecraft packet objects in each direction. The packet buffers remain untouched. Incoming means client to server. Custom channels come from Forge's `ICustomPacket.getName()`. Every row of `packets.csv` gives one player's counts for a sampled tick. `payloads.csv` lists only nonzero custom channel counts. `samples.csv` records the sum of both directions, so use the separate outgoing column in `packets.csv` when comparing packets sent. `trace.csv` preserves physical and credited totals through the active interval.

One synchronized drain across the two meters occurs each server tick at the end of the measured work. The next bucket includes packets between ticks. Counters reset before baseline, warmup and cooldown to exclude login, target chunk startup and the 160-tick unload wait. Asynchronous writes may land after the tick that requested them. The counts describe Minecraft protocol objects, without TCP segmentation, retransmissions or byte counts. The fixture includes server tick timings for context. Use the separate factory runs for profiler observations.

## Transport and grid churn

For the prolonged test, run the same commands with `--prolonged` on both `run.py` and `audit.py`. Use an X server or `xvfb-run -a -s '-screen 0 1600x1000x24 -nolisten tcp'` for the runner. The harness uses two Java 8 clients, one dedicated server and a loopback-only port. Each JVM has a 1,728 MiB maximum heap and sees two processors. The third objective tracks Mekanism logistical transporter deliveries. The two controllers stay powered while the drives are removed for 80 ticks every 1,200 ticks. The owner and rival remain connected. There are 12,000 workload ticks with ten saves and ten synchronous reloads. Avoid simultaneous builds or launches on a four-CPU host. A reload longer than a connection timeout can end a trial.

Optionally run `python3 -B tools/forge-1.16.5/capacity/scheduler.py SERVER_PID "$d/results/overlap-1"` during the active server launch. After shutdown use `python3 -B tools/forge-1.16.5/capacity/summarize.py "$d/evidence"` to summarize packet counts, GC and CPU time. The prolonged exporter gzip-compresses CSV files with a fixed header time. It leaves the raw world and logs in the disposable run directory.
