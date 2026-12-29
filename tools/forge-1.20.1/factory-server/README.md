# Disposable Forge factory measurements

Use Java 17, Python 3.11 or newer and a new local Forge 1.20.1-47.4.21 installation. Build the five independent 0.0.1 gameplay JARs using their matching Forge modules. Install those JARs and the 13 dependencies pinned in [build.gradle](build.gradle) under the server's `mods` directory. The fixture has no runtime role outside these disposable copies. Use a self-contained installation without symlinks or external listeners.

From the Questweft repository root, set `SERVER` to the fresh installation and `OUT` to an unused result location outside the server. Accept the Minecraft EULA only when authorized for the disposable server. The seed script refuses a pre-existing world, configuration file or EULA file. It binds to loopback on port 25675, installs a flat world data pack and stops the server after generation.

```bash
fixture=tools/forge-1.20.1/factory-server
./gradlew -p "$fixture" --max-workers=2 build
cp "$fixture/build/libs/weftfixture-0.0.1.jar" "$SERVER/mods/weftfixture.jar"
python3 -B "$fixture/test_run.py" -v
bash "$fixture/prepare.sh" "$SERVER" --accept-eula
for mode in off ae2 rs both
do
    python3 -B "$fixture/run.py" "$SERVER" "$OUT/$mode" --storage "$mode"
    python3 -B "$fixture/audit_restarts.py" "$OUT/$mode"
done
```

## Active work across process exits

The controller creates three copies per requested mode. One process runs the control. The clean path sends `stop` and resumes. The forced path sends SIGKILL immediately after an explicit save and resumes. Each path captures before, resume and finish snapshots. Inspect `results.json` and the separate process logs. The controller-only Python tests use a stub process.

Four cobblestone feed a motor-driven millstone. Four raw iron feed two lanes of a basic smelting factory. The fixture replenishes power every tick. The owner must get four credits per machine and the rival must receive zero. A full result requires unchanged physical output at the resume checkpoint, conservation of all eight inputs, and final agreement between stacks and FTB task counters.

The `ae2` and `rs` modes independently submit eight oak logs for 64 sticks and nine iron ingots for 81 iron nuggets. The `both` mode submits both jobs and adds a barrel full of stone between the two exporters. The fixture checks that every slot remains full at both initial checkpoints. Once the root jobs finish internally, it opens three slots and advances the exporters through their real work methods. It sums internal stock and barrel contents to check conservation. Only the two root jobs should earn a credit each. No missing job is resubmitted. A missing output alone cannot establish an upstream cancellation.

## Live tracking comparison

Supply a JSON object with `hardware` describing the machine and `commits` mapping `core`, `create`, `mekanism`, `ae2` and `refined_storage` to the revisions used for the installed JARs.

```bash
python3 -B "$fixture/run.py" "$SERVER" "$OUT/load" --load-controls controls.json
python3 -B tools/factory-load-live/audit.py "$OUT/load/results"
```

Six serial copies exercise zero, one and two tracking teams twice. Each active team subscribes to sixteen overlapping area objectives around the two machines. Two Forge FakePlayers with UUIDs from `OfflinePlayer:WeftA` and `OfflinePlayer:WeftB` alternate held items. The fixture asserts no connected clients and logs zero gameplay packets. This setup does not measure networked player costs. Both storage integrations are installed but idle in the comparison.

The traces pair elapsed time between Forge tick callbacks with physical output, task counters and the previous completed vanilla tick duration. The comparison separates save and resource reload rows from steady ticks. Flight Recorder observations describe sampled frames and GC overlap. They cannot by themselves establish causality. After releasing the forced chunk, the fixture waits 160 ticks and requires no retained subscriptions, polls or loaded factory chunk. See the raw CSVs, per-run JSON, trace annotations, dependency hashes and `summary.json` under the result directory.
