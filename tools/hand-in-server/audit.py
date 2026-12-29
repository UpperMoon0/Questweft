"""Independent disk checks for the deliberately tiny shared XP fixture, using Python 3."""
from gzip import decompress
from itertools import permutations
from pathlib import Path
import re
import sys
import uuid

PAYER = uuid.UUID("7bbdb0b1-1967-335b-be5d-3c1a10fe3328")


def require(condition, reason):
    if not condition:
        raise ValueError(reason)


def audit(root, phase):
    require(root.name in ("world-split", "world-claim"), "use a disposable shared reward world")
    require(phase in ("crash", "recover", "verify"), "unknown phase")
    paid = root.name == "world-split" or phase != "crash"
    xp = 7 if paid else 0
    data = decompress((root / "playerdata" / f"{PAYER}.dat").read_bytes())
    # This fixed fixture stores one plain stack. Accept any order of the three typed fields.
    fields = [b"\x03\x00\x05count\x00\x00\x00\x05", b"\x01\x00\x04Slot\x00",
              b"\x08\x00\x02id\x00\x0fminecraft:bread"]
    inventory = b"\x09\x00\x09Inventory\x0a\x00\x00\x00\x01"
    require(any(inventory + b"".join(order) + b"\0" in data for order in permutations(fields)),
            "expected five bread in slot zero and no other stacks")
    require(data.count(b"\x03\x00\x07XpTotal" + xp.to_bytes(4, "big")) == 1, "wrong XP")
    team = (root / "ftbquests" / f"{PAYER}.snbt").read_text()
    require(re.search(r"task_progress:\s*\{\s*0000000000751003: 3L\s*\}", team), "wrong team progress")
    flags = re.findall(r'"00000000000000000000000000000000:0000000000751004": [1-9]\d*L', team)
    require(len(flags) == (0 if phase == "crash" else 1), "wrong shared claim count")
    print(f"HAND_IN_DISK {root.name} {phase} bread=5 progress=3 xp={xp} claims={len(flags)}")


if __name__ == "__main__":
    audit(Path(sys.argv[1]), sys.argv[2])
