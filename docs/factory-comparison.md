# Comparing live factory runs

Use [factory_compare.py](../tools/factory_compare.py) to check measurements for [#15](https://github.com/UpperMoon0/Questweft/issues/15). It consumes instrumented server observations. It cannot capture those observations, attribute a slow tick to a mod, or establish capacity on its own.

Prepare one stopped factory save with Create, Mekanism, AE2 and Refined Storage. Keep the original read-only and restore a disposable copy per run. Replay identical offline player inputs and chunk tickets. Rotate the order of these three workloads between repeats.

* `off` runs the machines without active tracking.
* `one` assigns the measured output to one tracking team.
* `overlap` uses at least two teams with overlapping targets. Count each physical output unit once, assigned to the entitled team. Keep zero-credit rivals in the totals.

Use at least two complete repeats per load level. Keep machine counts, production schedule, duration in ticks, hardware, JVM options and mod versions fixed. Run separate comparisons for different load levels. Retain the input recordings, raw CSVs, sidecars and profiles with the report.

## Input contract

Use one CSV per run. Record consecutive ticks with this exact header. Counts and durations are nonnegative integers. The only optional cell is the post-collection heap sample.

```csv
tick,phase,elapsed_ns,packets,heap_after_gc_bytes,players,machines,teams,subscriptions,loaded_chunks,forced_chunks,retained,polls,output
```

1. Start with `baseline` samples from the unloaded area. Measure Questweft's retained entry count and polls per tick in that area.
2. Load the factory and start `warmup` after all players, machines and subscriptions reach the intended configuration. Record the actual counts at each tick. Count tracking teams only.
3. Start `steady` and reset the independent physical counter and credit deltas. Record whole tick elapsed nanoseconds, packets sent and newly committed output units each tick. Tag ticks containing synchronous saves or reloads as `save` or `reload`. Include both operations in each run. Their tick costs include any other work in that tick. Preserve profiler spans separately for isolated I/O duration. Keep totals across both operations.
4. Remove subscriptions, remove chunk tickets and unload the area. Start `cooldown` checks after a fixed cleanup interval, recording the same number of samples each run. During baseline and cooldown the area's loaded chunks, forced chunks, tracking teams, subscriptions and production must all be zero. Polls and retained entries must equal the unloaded baseline. Keep tick numbering consecutive across recorded samples. Record heap after collection at least once in steady operation and again in cooldown.

Alongside each CSV supply a JSON file with the same stem. Replace the placeholders with measured data. Derive `expected` from independent physical counters and ownership records. Derive `credited` from quest progress deltas for the same interval. Both maps are empty in the off workload. This comparison assumes exclusive output attribution and uncapped progress.

```json
{
  "mode": "overlap",
  "repeat": 1,
  "overlapping_targets": 1,
  "expected": {"A": 3, "B": 1},
  "credited": {"A": 3, "B": 1},
  "controls": {
    "world_sha256": "<original archive digest>",
    "hardware": "<CPU, RAM, worker allocation>",
    "jvm": "<JDK build and complete JVM flags>",
    "minecraft": "1.21.1",
    "loader": "NeoForge 21.1.240",
    "dependencies": "<pinned mod manifest digest>",
    "commits": {"core": "<sha>", "create": "<sha>", "mekanism": "<sha>", "ae2": "<sha>", "refined_storage": "<sha>"},
    "activity": "<offline UUIDs and input recording digest>",
    "chunk_plan": "<factory area, tickets, cleanup interval>"
  }
}
```

## Analysis

```sh
python3 tools/test_factory_compare.py -v
python3 tools/factory_compare.py measurements/*.csv > comparison.json
```

The first command runs artificial parser and statistics tests. The second reports every run and the paired steady differences against tracking off. Percentiles use nearest ranks, median averages the two central values for even counts, and exactly 50 ms counts as within budget. Inspect each worst tick and all ticks above 50 ms in the raw recordings with matching JVM, GC and scheduler profiles before interpreting differences. A successful comparison only checks the supplied data. Confirm that files came from independent runs and that the controls describe the actual server.

See the [six live NeoForge 1.21.1 runs](../tools/factory-load-live/README.md) for the measured values, raw traces, checks and limits.
