"""Compare every stored FTB task with an independent production ledger after shutdown."""
from pathlib import Path
import json
import runpy
import sys

read = runpy.run_path(str(Path(__file__).resolve().parent.parent / "hand-in" / "audit.py"))["read"]


def verify(root, series):
    seen = set()
    for line in series.read_text().splitlines():
        if not line.startswith("Trial "):
            continue
        _, workload, _, trial = line.split(maxsplit=3)
        case = Path(trial).name
        if case in seen or not case.startswith("bench" + workload + "."):
            raise ValueError(f"unexpected run {case}")
        seen.add(case)
        for i, team in enumerate((51, 52)):
            path = root / case / "world/data/ftb_lib/teams/ftbquests" / f"storage{team}.dat"
            expected = {}
            if int(workload) > i:
                expected = {f"{0x761004 + n:08x}": 240 for n in range(8)}
                expected["00761003"] = 3
                if team == 51:
                    expected.update({"00751003": 1, "00751004": 1, "00761002": 2})
            actual = read(path)["Tasks"]
            if actual != expected:
                raise ValueError(f"{case} team {team} expected {expected}, got {actual}")
            print(case, team, json.dumps(actual, sort_keys=True))
    if len(seen) != 6:
        raise ValueError(f"expected six trials, got {len(seen)}")


if __name__ == "__main__":
    verify(Path(sys.argv[1]), Path(sys.argv[2]))
