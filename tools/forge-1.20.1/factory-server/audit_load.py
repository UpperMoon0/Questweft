"""Recheck the raw machine ledgers against all samples without a running server."""
from collections import Counter
import csv
import hashlib
import json
from pathlib import Path
import sys

sys.path.insert(0, str(Path(__file__).resolve().parents[2]))
sys.dont_write_bytecode = True
from factory_compare import compare, require


def audit(root):
    paths = sorted(root.glob("*.csv"))
    report = compare(paths)
    dependencies = hashlib.sha256((root / "mods.sha256").read_bytes()).hexdigest()
    report["traffic"] = {}
    for path in paths:
        meta = json.loads(path.with_suffix(".json").read_text())
        require(meta["controls"]["dependencies"] == dependencies, f"{path}: inconsistent dependencies")
        teams = ("off", "one", "overlap").index(meta["mode"])
        with path.open() as f, (root / "traces" / path.name).open() as ledger:
            rows, trace = list(csv.DictReader(f)), list(csv.DictReader(ledger))
        require(len(rows) == len(trace) == 500, f"{path}: expected 500 paired samples")
        with (root / "traces" / (path.stem + "-packets.csv")).open() as traffic:
            packets = list(csv.DictReader(traffic))
        counts, channels, players = Counter(), Counter(), Counter()
        for packet in packets:
            tick = int(packet["tick"])
            require(1 <= tick <= len(rows) and packet["phase"] == rows[tick - 1]["phase"],
                    f"{path}: packet phase mismatch")
            require(int(packet["bytes"]) > 0, f"{path}: empty frame")
            counts[tick] += 1
            channels[packet["packet"]] += 1
            players[packet["player"]] += 1
        require(set(players) == {"WeftA", "WeftB"}, f"{path}: missing player packet stream")
        # The next drain after chunk acquisition or release could contain output from a skipped tick.
        for phase in ("warmup", "cooldown"):
            first = next(r for r in rows if r["phase"] == phase)
            require(not counts[int(first["tick"])], f"{path}: cannot attribute queued {phase} packets")
        progress = [p for p in packets if p["packet"] == "ftbquests:update_task_progress"]
        require(all(p["player"] == "WeftA" and p["task"] in ("752003", "752004") for p in progress),
                f"{path}: progress sent to rival or for unrelated task")
        require(not channels["architectury:network"], f"{path}: unresolved payload channel")
        require(sum(n for key, n in channels.items() if key.startswith("play/")) > 0,
                f"{path}: missing vanilla traffic")
        for task, column in (("752003", "gravel"), ("752004", "iron")):
            updates = [(int(p["tick"]), int(p["progress"])) for p in progress if p["task"] == task]
            # Both smelting lanes can finish in a single tick, sending two successive progress values.
            expected = []
            previous = 0
            for row, entry in zip(rows, trace):
                current = int(entry[column])
                if teams:
                    expected.extend((int(row["tick"]), n) for n in range(previous + 1, current + 1))
                previous = current
            require(updates == expected, f"{path}: {task} progress {updates} disagrees with physical output {expected}")
        report["traffic"][path.stem] = dict(channels=channels, recipients=players, packets=len(packets),
                                             bytes=sum(int(p["bytes"]) for p in packets))
        last = (0, 0)
        for row, entry in zip(rows, trace):
            label = f"{path.name}:{row['tick']}"
            active = row["phase"] not in ("baseline", "cooldown")
            require(int(entry["vanilla_ns"]) > 0 or entry["server_tick"] == "1",
                    f"{label}: missing previous tick duration")
            require(row["tick"] == entry["sample"], f"{label}: ledger mismatch")
            require(int(row["polls"]) == ((0, 4, 6)[teams] if active else 0), f"{label}: probe count")
            require(int(row["subscriptions"]) == (16 * teams if active else 0), f"{label}: subscription count")
            require(int(row["packets"]) == counts[int(row["tick"])], f"{label}: packet ledger mismatch")
            require((int(entry["io_ns"]) > 0) == (row["phase"] in ("save", "reload")), f"{label}: I/O")
            output = int(entry["gravel"]), int(entry["iron"])
            credited = int(entry["owner_mill"]), int(entry["owner_factory"])
            require(int(entry["rival"]) == 0 and credited == (output if teams else (0, 0)),
                    f"{label}: incorrect attribution")
            if active:
                require(all(x >= y for x, y in zip(output, last)), f"{label}: lost output")
                require(int(row["output"]) == sum(output) - sum(last), f"{label}: physical output mismatch")
                last = output
            else:
                require(output == (0, 0) and int(row["retained"]) == 0, f"{label}: area remained active")
        require(last == (1, 4), f"{path.name}: final output")
        print(path.name, "500 paired samples, 1 gravel, 4 iron, credits", meta["credited"])
    return report


if __name__ == "__main__":
    audit(Path(sys.argv[1]))
