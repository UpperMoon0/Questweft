"""Recheck the ten-case log, retained fault files and final ledgers before sharing evidence."""
from pathlib import Path
import hashlib
import sys

from audit import audit


def require(condition, detail):
    if not condition:
        raise ValueError(detail)


def collect(log):
    cases = "before removed credited claim split party provider damaged orphan cancel".split()
    roots = [Path(line) for line in log.splitlines() if "/hand-run/" in line]
    require(len(roots) == len(cases), roots)
    hashes = {}
    for case, root in zip(cases, roots):
        require(root.name.startswith(case + ".") and (root / "disposable-hand-in-world").is_file(), case)
        pack = {p.name: hashlib.sha256(p.read_bytes()).hexdigest() for p in sorted((root / "mods").glob("*.jar"))}
        require(len(pack) == 5 and (not hashes or pack == hashes), pack)
        if not hashes:
            hashes = pack
            for name, value in pack.items():
                print(value, name)
        print("\n", case, sep="")
        for phase in ("crash", "recover", "verify"):
            lines = (root / f"{phase}.log").read_text().splitlines()
            marker = f"HAND_IN_HALT {case} " if phase == "crash" else f"HAND_IN_PASS {case} {phase}"
            require(sum(marker in line for line in lines) == 1, (case, phase))
            for line in lines:
                if "HAND_IN_" in line:
                    print(phase, line[line.index("HAND_IN_"):])
            saved = (root / f"{phase}.audit").read_text()
            require(f"HAND_IN_DISK {case} {phase} " in saved and saved in log, saved)
            if phase == "verify":
                audit(root / "world", case, phase)
            else:
                print(saved, end="")
        if case in ("damaged", "orphan"):
            original, = (root / "world/questweft/hand-ins").glob("*.original")
            receipt = original.with_suffix(".receipt")
            require(original.with_suffix(".guard").is_file(), original)
            if case == "orphan":
                require(not receipt.exists(), receipt)
            else:
                a, b = original.read_bytes(), receipt.read_bytes()
                require(a[:-1] == b[:-1] and a[-1] ^ b[-1] == 1, receipt)
            print("GUARD_OK", original.stem, case)
    print("HAND_IN_SERIES_OK")


if __name__ == "__main__":
    collect(Path(sys.argv[1]).read_text())
