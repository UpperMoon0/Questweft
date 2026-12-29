"""Compare paired live factory measurements. See docs/factory-comparison.md."""
import argparse
import csv
import json
import statistics
from pathlib import Path

MODES = ("off", "one", "overlap")
FIELDS = ("tick phase elapsed_ns packets heap_after_gc_bytes players machines teams "
          "subscriptions loaded_chunks forced_chunks retained polls output").split()
PHASES = ("baseline", "warmup", "steady", "save", "reload", "cooldown")


def require(condition, message):
    if not condition:
        raise ValueError(message)


def stats(samples):
    times = sorted(t for _, t in samples)
    median = statistics.median(times)
    worst = max(samples, key=lambda pair: pair[1])
    return dict(samples=len(times), median_ms=median / 1e6,
                p95_ms=times[(95 * len(times) - 1) // 100] / 1e6,
                p99_ms=times[(99 * len(times) - 1) // 100] / 1e6,
                worst_ms=worst[1] / 1e6, worst_tick=worst[0],
                over_50_ms=sum(t > 50_000_000 for t in times))


def read_run(path):
    meta = json.loads(path.with_suffix(".json").read_text(encoding="utf8"))
    mode = meta["mode"]
    require(mode in MODES, "unknown workload")
    require(type(meta["repeat"]) is int and meta["repeat"] > 0, "invalid repeat number")
    controls = meta["controls"]
    for name in ("world_sha256", "hardware", "jvm", "minecraft", "loader", "dependencies",
                 "commits", "activity", "chunk_plan"):
        require(controls.get(name), f"missing control {name}")
    for name in ("core", "create", "mekanism", "ae2", "refined_storage"):
        require(controls["commits"].get(name), f"missing commit for {name}")
    samples = {p: [] for p in PHASES}
    packets = {p: 0 for p in PHASES}
    heap = {p: [] for p in PHASES}
    output = 0
    schedule = []
    load = baseline = None
    previous = None
    with path.open(newline="", encoding="utf8") as source:
        rows = csv.DictReader(source)
        require(rows.fieldnames == FIELDS, "unexpected CSV header")
        for i, row in enumerate(rows, 2):
            phase = row.pop("phase")
            require(phase in PHASES, f"line {i}: unknown phase")
            require(None not in row and None not in row.values(), f"line {i}: wrong field count")
            gc = row.pop("heap_after_gc_bytes")
            if gc:
                require(int(gc) > 0, f"line {i}: invalid heap")
                heap[phase].append(int(gc))
            values = {k: int(v) for k, v in row.items()}
            tick = values["tick"]
            require(min(values.values()) >= 0 and values["elapsed_ns"] > 0, f"line {i}: invalid count or duration")
            require(previous is None or tick == previous + 1, f"line {i}: missing or duplicate tick")
            previous = tick
            if not schedule or phase != schedule[-1][0]:
                schedule.append([phase, 0])
            schedule[-1][1] += 1
            samples[phase].append((tick, values["elapsed_ns"]))
            packets[phase] += values["packets"]
            if phase in ("baseline", "cooldown"):
                idle = (values["retained"], values["polls"])
                if baseline is None:
                    baseline = idle
                require(not any(values[k] for k in ("teams", "subscriptions", "loaded_chunks",
                                                     "forced_chunks", "output")) and idle == baseline,
                        f"tick {tick}: area still active or retained state/polling changed")
                continue
            counts = {k: values[k] for k in ("players", "machines", "loaded_chunks", "forced_chunks",
                                              "teams", "subscriptions")}
            if load is None:
                load = counts
            require(load == counts, f"tick {tick}: load changed")
            if phase != "warmup":
                output += values["output"]
    phases = [name for name, _ in schedule]
    require(phases[:3] == ["baseline", "warmup", "steady"] and phases[-1] == "cooldown"
            and set(phases[3:-1]) <= {"steady", "save", "reload"} and all(samples.values()),
            "missing phase or invalid phase order")
    require(heap["steady"] and heap["cooldown"], "missing post-GC samples")
    require(min(load[k] for k in ("players", "machines", "loaded_chunks")) > 0 and output > 0,
            "empty workload")
    teams, subs = load["teams"], load["subscriptions"]
    require({"off": teams == subs == 0, "one": teams == 1 and subs > 0,
             "overlap": teams >= 2 and subs >= teams and meta.get("overlapping_targets", 0) > 0}[mode],
            "tracking counts disagree with workload")
    expected = meta["expected"]
    require(isinstance(expected, dict) and expected == meta["credited"] and len(expected) == teams
            and all(type(v) is int for v in meta["credited"].values())
            and all(type(v) is int and 0 <= v <= output for v in expected.values())
            and (not teams or sum(expected.values()) == output),
            "team credit disagrees with physical output or independent attribution")
    return dict(file=str(path), mode=mode, repeat=meta["repeat"], controls=controls, counts=load,
                output=output, credited=expected, baseline=baseline, schedule=schedule,
                overlapping_targets=meta.get("overlapping_targets", 0),
                phases={p: dict(**stats(samples[p]), packets=packets[p], heap_after_gc_bytes=heap[p])
                        for p in PHASES})


def compare(paths):
    runs = []
    pairs = {}
    counts = {}
    for path in paths:
        try:
            run = read_run(path)
        except (ValueError, KeyError, TypeError, AttributeError, OSError, csv.Error) as error:
            raise ValueError(f"{path}: {error}") from error
        mode = run["mode"]
        group = pairs.setdefault(run["repeat"], {})
        require(mode not in group, f"{path}: duplicate workload in repeat")
        group[mode] = run
        load = run["counts"], run["overlapping_targets"]
        require(counts.setdefault(mode, load) == load, f"{path}: workload changed")
        if runs:
            for key in ("controls", "schedule", "output", "baseline"):
                require(run[key] == runs[0][key], f"{path}: incomparable {key}")
            for key in ("players", "machines", "loaded_chunks", "forced_chunks"):
                require(run["counts"][key] == runs[0]["counts"][key], f"{path}: incomparable {key}")
        runs.append(run)
    require(len(pairs) >= 2 and all(set(g) == set(MODES) for g in pairs.values()),
            "need at least two complete off/one/overlap repeats")
    deltas = {}
    for repeat, group in pairs.items():
        off = group["off"]["phases"]["steady"]
        deltas[repeat] = {mode: {key: group[mode]["phases"]["steady"][key] - off[key]
                                 for key in ("median_ms", "p95_ms", "p99_ms", "worst_ms", "over_50_ms", "packets")}
                          for mode in MODES[1:]}
    return dict(runs=runs, steady_difference_from_off=deltas)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("csv", type=Path, nargs="+")
    try:
        print(json.dumps(compare(parser.parse_args().csv), indent=2))
    except ValueError as error:
        parser.error(str(error))
