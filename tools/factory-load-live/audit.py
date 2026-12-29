"""Recheck the raw machine ledgers against all samples without a running server."""
import csv
import hashlib
import json
from pathlib import Path
import sys

sys.path.insert(0, str(Path(__file__).resolve().parent.parent))
sys.dont_write_bytecode = True
from factory_compare import compare, require


def audit(root):
    paths = sorted(root.glob("*.csv"))
    report = compare(paths)
    dependencies = hashlib.sha256((root / "mods.sha256").read_bytes()).hexdigest()
    for path in paths:
        meta = json.loads(path.with_suffix(".json").read_text())
        require(meta["controls"]["dependencies"] == dependencies, f"{path}: inconsistent dependencies")
        teams = ("off", "one", "overlap").index(meta["mode"])
        with path.open() as f, (root / "traces" / path.name).open() as ledger:
            rows, trace = list(csv.DictReader(f)), list(csv.DictReader(ledger))
        require(len(rows) == len(trace) == 500, f"{path}: expected 500 paired samples")
        last = (0, 0)
        for row, entry in zip(rows, trace):
            label = f"{path.name}:{row['tick']}"
            active = row["phase"] not in ("baseline", "cooldown")
            require(row["tick"] == entry["sample"], f"{label}: ledger mismatch")
            require(int(row["polls"]) == ((0, 4, 6)[teams] if active else 0), f"{label}: probe count")
            require(int(row["subscriptions"]) == (16 * teams if active else 0), f"{label}: subscription count")
            require(int(row["packets"]) == 0, f"{label}: unexpected network traffic")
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
