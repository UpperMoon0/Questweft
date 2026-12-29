"""Check the two-client saves independently and extract a self-contained event trace."""
from pathlib import Path
import hashlib
import re
import runpy
import sys
import uuid

work = Path(sys.argv[1])
read = runpy.run_path(str(Path(__file__).resolve().parents[1] / "hand-in/audit.py"))["read"]
server = (work / "first.log").read_text()
owner, rival = ((work / f"Weft{name}.log").read_text() for name in "AB")
assert "BUILD SUCCESSFUL" in owner and "BUILD SUCCESSFUL" in rival
assert "PAIR_OWNER_OK" in owner and "PAIR_RIVAL_OK bread=8 xp=0" in rival
assert "DIAG_IDLE_OK" in server and "PAIR_RIVAL_COMMAND" in server
assert int(re.search(r"PAIR_OK ticks=(\d+)", server).group(1)) >= 1200
for line in server.splitlines():
    if "PAIR_" in line or "DIAG_" in line:
        print(line.split("]: ")[-1])
assert re.findall(r"DIAG_OK repair-(\d+) ", owner) == list(map(str, range(14)))
for log in owner, rival:
    for row in log.splitlines():
        if "DIAG_OK " in row or "DIAG_SEND " in row or "DIAG_DUPLICATE_ACK " in row or "_OK bread=" in row:
            print(row.split("]: ")[-1])
    assert log.count("DIAG_DUPLICATE_ACK 1") == 1
seen = set()
for ident, text in re.findall(r"PAIR_RIVAL_UI (\d+) (.*)", rival):
    if ident not in seen:
        print("Rival", ident, text)
        seen.add(ident)
assert seen == set(map(str, range(0x654003, 0x65400a)))
world = work / "world"
ftb = world / "data/ftb_lib"
for name, team, expected in (("WeftA", "alpha", (5, 7, 3, [0x65400c])), ("WeftB", "rival", (8, 0, 0, []))):
    player = uuid.UUID(bytes=hashlib.md5(("OfflinePlayer:" + name).encode()).digest(), version=3)
    data = read(world / f"playerdata/{player}.dat")
    assert read(ftb / f"players/{name.lower()}.dat")["TeamID"] == team
    path = ftb / f"teams/ftbquests/{team}.dat"
    record = read(path) if path.exists() else {}
    tasks = record.get("Tasks", {})
    if team == "rival":
        assert not any(tasks.values())
    total = sum(x["Count"] for x in data["Inventory"] if x["id"] == "minecraft:bread")
    result = total, data["XpTotal"], tasks.get("0065400b", 0), record.get("ClaimedTeamRewards", [])
    assert result == expected, result
    print("Saved", player, team, "bread XP progress claims", result)
for jar in sorted((work / "mods").glob("*.jar")):
    print(hashlib.sha256(jar.read_bytes()).hexdigest(), jar.name)
