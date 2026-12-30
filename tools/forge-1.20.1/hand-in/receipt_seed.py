"""Link only immutable, numbered ReceiptLoad fixtures into a new local world."""
import os
from pathlib import Path
import sys

root, step = Path(sys.argv[1]), sys.argv[2]
if step not in ("load10000", "load100000") or not (root / "disposable-hand-in-world").is_file():
    raise ValueError("Expected a disposable receipt load fixture")
count = int(step[4:])
source = Path(os.environ["HAND_IN_RECEIPTS"]) / str(count)
target = root / ("world-" + step) / "questweft/hand-ins"
target.mkdir(parents=True)
for i in range(1, count + 1):
    for suffix in ("receipt", "guard"):
        name = f"00000000-0000-04b1-0000-{i:012x}.{suffix}"
        entry = source / name
        if entry.is_symlink() or not entry.is_file():
            raise ValueError(entry)
        os.link(entry, target / name)
print(f"HAND_IN_SEED {step} receipts={count} guards={count}")
