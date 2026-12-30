"""Independent checks of the Forge 1.16.5 single-stack hand-in fixture on disk."""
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
    step = root.name.partition("world-")[2]
    require(step in ("before", "removed", "credited", "xp", "claim", "split", "move", "mismatch", "provider", "auto"), "invalid world")
    require(phase in ("crash", "recover", "verify"), "invalid phase")
    crash = phase == "crash"
    shared = step in ("claim", "split", "mismatch", "auto")
    held = 8 if crash and step in ("before", "xp", "provider") else 5
    xp = 0 if held == 8 or step == "provider" or crash and step == "claim" else 7
    if step == "mismatch":
        xp = 4
    if step == "auto" and not crash:
        held, xp = 2, 14
    progress = 0 if held == 8 or crash and step in ("removed", "move") else 3
    units = 0 if held == 8 or shared or step == "provider" else 3

    data = decompress((root / "playerdata" / f"{PAYER}.dat").read_bytes())
    fields = [b"\x01\x00\x05Count" + bytes([held]), b"\x01\x00\x04Slot\x00",
              b"\x08\x00\x02id\x00\x0fminecraft:bread"]
    inventory = b"\x09\x00\x09Inventory\x0a\x00\x00\x00\x01"
    require(any(inventory + b"".join(order) + b"\0" in data for order in permutations(fields)),
            f"expected {held} bread in slot zero and no other stacks")
    require(data.count(b"\x03\x00\x07XpTotal" + xp.to_bytes(4, "big")) == 1, "wrong XP")
    key = b"\x0a\x00\x13questweft:v1:751003"
    require(data.count(key) == int(units > 0), "unexpected personal receipt count")
    if units:
        require(data.count(b"\x04\x00\x05units" + units.to_bytes(8, "big")) == 1, "wrong personal units")

    team = (root / "ftbquests" / f"{PAYER}.snbt").read_text()
    task = r'"?0000000000751003"?:\s*3' if progress else ""
    require(re.search(r"task_progress:\s*\{\s*" + task + r"\s*\}", team), "wrong team progress")
    claims = re.findall(r'"00000000000000000000000000000000:0000000000751004":\s*[1-9]\d*L', team)
    if step == "mismatch":
        require(crash is False or len(claims) == 1, "missing interrupted claim")
        require('00000000000000000000000000000000:0000000000751005' in team, "missing retained claim")
    else:
        require(len(claims) == int(step == "auto" or shared and not crash), "wrong shared claim count")
    print(f"HAND_IN_DISK {step} {phase} bread={held} personal={units} team={progress} xp={xp} claims={len(claims)}")


if __name__ == "__main__":
    audit(Path(sys.argv[1]), sys.argv[2])
