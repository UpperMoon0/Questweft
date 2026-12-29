"""Join JFR marker timings to each trial's game clock and post-codec counts."""
import csv
import tempfile
import json
from pathlib import Path
from statistics import median
import sys


def require(ok, reason):
    if not ok:
        raise ValueError(reason)


def validate(source, out):
    with (out / "summary.csv").open() as stream:
        trials = list(csv.DictReader(stream))
    logs = (out / "measured.txt").read_text().splitlines()
    clocks = [json.loads(line.split("tickNs=")[1]) for line in logs if "tickNs=" in line]
    require(len(trials) == len(clocks) == 6, "incomplete trials")
    fields = ["cpu_ns", "observer_wall_ns", "observer_cpu_ns"]
    stats = ["median_ms", "p95_ms", "max_ms", "total_ms"]
    with (out / "ticks.csv").open("w") as ticks, (out / "cost.csv").open("w") as costs:
        writer = csv.writer(ticks, lineterminator="\n")
        boundaries = ["trial,marker_packets,marker_bytes,unmarked_packets,unmarked_bytes"]
        summary = csv.writer(costs, lineterminator="\n")
        summary.writerow(["trial", "teams", "repeat", "scope", *stats])
        for index, trial in enumerate(trials, 1):
            with (source / f"ticks-{index}.csv").open() as stream:
                rows = list(csv.DictReader(stream))
            if index == 1:
                writer.writerow(["trial", *rows[0]])
            require([int(r["sample"]) for r in rows] == list(range(1, 201)), index)
            require([int(r["game_ns"]) for r in rows] == clocks[index - 1], index)
            for row in rows:
                require(all(int(row[k]) > 0 for k in fields + ["marker_ns"]), row)
                require(int(row["observer_cpu_ns"]) <= int(row["cpu_ns"]), row)
                require(int(row["observer_wall_ns"]) <= int(row["marker_ns"]), row)
                packets, size = int(row["packets"]), int(row["payload_bytes"])
                # 50 warmup ticks precede sample 1. Published streaks run
                # from 60 through 240. All machine credits fit one progress byte.
                streak = 50 + int(row["sample"])
                observations = int(trial["subscriptions"]) if streak % 20 == 0 else 0
                require(packets >= observations, row)
                require(size == packets * 8 + (2 * observations if streak > 127 else 0), row)
                writer.writerow([index, *row.values()])
            # Forge permits other callbacks between our END and START handlers.
            # Account for the difference separately, never assign it to a tick.
            count = sum(int(r["packets"]) for r in rows)
            size = sum(int(r["payload_bytes"]) for r in rows)
            outside = int(trial["encoded_packets"]) - count
            other = int(trial["payload_bytes"]) - size
            require(0 <= outside <= (0, 7, 10)[int(trial["teams"])] and other == outside * 8, index)
            boundaries.append(f"{index},{count},{size},{outside},{other}")
            for field in fields:
                ns = sorted(int(r[field]) for r in rows)
                values = [median(ns), ns[189], ns[-1], sum(ns)]
                summary.writerow([index, trial["teams"], trial["repeat"], field[:-3],
                                  *(round(v / 1e6, 6) for v in values)])


    (out / "boundaries.csv").write_text("\n".join(boundaries) + "\n")


def replay(evidence):
    """Reproduce the cost table from the published marker extract without a JVM."""
    with tempfile.TemporaryDirectory() as directory:
        temp = Path(directory)
        for name in ["summary.csv", "measured.txt"]:
            (temp / name).write_bytes((evidence / name).read_bytes())
        with (evidence / "ticks.csv").open() as stream:
            reader = csv.DictReader(stream)
            fields = reader.fieldnames[1:]
            rows = list(reader)
        for index in range(1, 7):
            with (temp / f"ticks-{index}.csv").open("w") as stream:
                writer = csv.DictWriter(stream, fields, extrasaction="ignore")
                writer.writeheader()
                writer.writerows(row for row in rows if row["trial"] == str(index))
        validate(temp, temp)
        for name in ["ticks.csv", "cost.csv", "boundaries.csv"]:
            require((temp / name).read_bytes() == (evidence / name).read_bytes(), name)
        print("Verified all 1,200 tick markers against game clocks, packet totals and CPU summary")


if __name__ == "__main__":
    if len(sys.argv) == 2:
        replay(Path(sys.argv[1]))
    else:
        validate(Path(sys.argv[1]), Path(sys.argv[2]))
