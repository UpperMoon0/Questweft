"""Check the console log, index cursor continuity and persisted row after void."""
from pathlib import Path
import re
import runpy
import sys
import uuid
import zlib
root = Path(sys.argv[1])
log = (root / "operator.log").read_text()
ids = [str(uuid.UUID(int=(0x7112 << 112) + i, version=4)) for i in range(1, 46)]
cursor = ids[19]
assert re.findall(r"PENDING (\S+) player=", log) == ids[:19] + [ids[20]] + ids[20:40]
assert re.findall(r"(\d+) open hand-in receipts", log) == ["44", "44"]
assert log.count(f"Recorded {cursor} as VOID") == 0 and "No open receipt for this operation." in log
for line in log.splitlines():
    if any(s in line for s in ("Prepared hand-in", "open hand-in receipts", "Next page", "Recorded ", "No open receipt")):
        print(line.strip())
folder = root / "world/questweft/hand-ins"
for token in ids:
    raw = (folder / (token + ".receipt")).read_bytes()
    assert zlib.crc32(raw[:-8]) == int.from_bytes(raw[-8:], "big")
    assert raw[:-8].endswith(b"VOID" if token == cursor else b"PENDING")
    assert (folder / (token + ".guard")).is_file()
assert sum(1 for _ in folder.iterdir()) == 200006
read = runpy.run_path(str(Path(__file__).resolve().parents[1] / "hand-in/audit.py"))["read"]
p = read(root / "world/playerdata/7bbdb0b1-1967-335b-be5d-3c1a10fe3328.dat")
assert p["XpTotal"] == 14 and sum(s["Count"] for s in p["Inventory"] if s["id"] == "minecraft:bread") == 2
print("PASS one VOID, 44 PENDING, unchanged 100003 pairs, 14 XP, two bread and correct next page after removal")
