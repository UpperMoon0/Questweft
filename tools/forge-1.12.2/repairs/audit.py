"""Audit an offline pack client session, screenshots and independent player/team saves."""
from pathlib import Path
import hashlib
import re
import runpy
import sys

root = Path(sys.argv[1])
tools = Path(__file__).resolve().parents[1]
read = runpy.run_path(str(tools / "hand-in/audit.py"))["read"]
world = root / "world"
server = (root / "first.log").read_text()
client = (root / "owner.log").read_text()


def require(condition, detail):
    if not condition:
        raise ValueError(detail)


require("BUILD SUCCESSFUL" in client and "DIAG_IDLE_OK" in server and (root / "paid").exists(), root)
for line in server.splitlines():
    if "DIAG_" in line:
        print(line[line.index("DIAG_"):])
prefix = "reopened" if (root / "reopen").is_file() else "repair"
rows = re.findall(r"DIAG_OK " + prefix + r"-(\d+) progress=(\d+) (.*)", client)
first = 13 if prefix == "reopened" else 0
require(len(rows) == 14 - first, rows)
if first:
    require("DIAG_REPLAY nonoperator=denied" in server, root)
for i, expected in enumerate(("Current: 63 items", "Current: 65 items", "Grid offline",
                              "Current: 1 online", "Check the frame", "Current: 1", "Current: 0 RPM", "Current: 16 RPM",
                              "Current: 0 active", "Current: 1 active", "Current: 0 items", "Current: 192 items",
                              "Current: 0 disks", "Current: 3 disks")):
    if i < first:
        continue
    label, progress, text = rows[i - first]
    require(int(label) == i and expected in text and bool(i % 2) == (int(progress) > 0), rows[i - first])
    print(label, progress, text)
    png = tools / f"editor-run/screenshots/{prefix}-{i}.png"
    require(png.stat().st_mtime > (root / "repairs").stat().st_mtime, png)
    print(hashlib.sha256(png.read_bytes()).hexdigest(), png.name)

payer = read(world / "playerdata/7bbdb0b1-1967-335b-be5d-3c1a10fe3328.dat")
team = read(world / "data/ftb_lib/teams/ftbquests/alpha.dat")
bread = sum(x["Count"] for x in payer["Inventory"] if x["id"] == "minecraft:bread")
actual = bread, payer["XpTotal"], team["Tasks"]["0065400b"], team["ClaimedTeamRewards"]
require(actual == (5, 7, 3, [0x65400c]), actual)
print("Disk bread, XP, units and team reward IDs", actual)
for path in sorted(root.glob("*.nbt")) + sorted(root.glob("mods/*.jar")):
    print(hashlib.sha256(path.read_bytes()).hexdigest(), path.name)
