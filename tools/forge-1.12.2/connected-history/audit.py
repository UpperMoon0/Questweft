"""Cross-check chat received by two mapped clients against terminal world state."""
import hashlib
import re
import runpy
import sys
import uuid
import zlib
from pathlib import Path

root = Path(sys.argv[1])
world = root / "world"
read = runpy.run_path(str(Path(__file__).resolve().parents[1] / "hand-in/audit.py"))["read"]
for jar in sorted((root / "mods").glob("*.jar")):
    print(hashlib.sha256(jar.read_bytes()).hexdigest(), jar.name)
server = (root / "server.log").read_text()
match = re.search(r"Prepared hand-in index in (\d+) ns, 45 blocking receipts", server)
assert match and "Stopping server" in server
for line in server.splitlines():
    if any(s in line for s in ("Prepared hand-in index", "joined the game", "left the game", "Done (", "Stopping server")):
        print(line.strip())
clients = []
for name, amounts in [("WeftA", (14, 2)), ("WeftB", (0, 0))]:
    uid = uuid.UUID(bytes=hashlib.md5(f"OfflinePlayer:{name}".encode()).digest(), version=3)
    log = (root / (name + ".log")).read_text()
    assert "HISTORY_PASS" in log and "BUILD SUCCESSFUL" in log
    assert f"HISTORY_JOIN {name} uuid={uid}" in log
    for line in log.splitlines():
        if "HISTORY_" in line and "HISTORY_CHAT" not in line and not line.rstrip().endswith("HISTORY_SEND /questweft receipts"):
            print(line[line.index("HISTORY_"):].strip())
    player = read(world / "playerdata" / f"{uid}.dat")
    actual = (player["XpTotal"], sum(s["Count"] for s in player["Inventory"] if s["id"] == "minecraft:bread"))
    assert actual == amounts, actual
    print(name, "NBT XP and bread", actual)
    clients.append(log)
a, b = clients
assert "HISTORY_CHAT PENDING" not in b
ids = re.findall(r"HISTORY_CHAT PENDING (\S+) ", a)
assert ids == [str(uuid.UUID(int=(0x7112 << 112) + i, version=4)) for i in range(1, 46)], ids
assert a.count("HISTORY_CHAT Existing operation.") == 2
assert a.count("HISTORY_CHAT Recorded " + ids[19] + " as VOID") == 1
assert a.count("HISTORY_CHAT No open receipt for this operation.") == 1
print("Owner verification warnings", a.count("HISTORY_CHAT Payment and reward checks are starting."))
for stream in [a, b]:
    for line in stream.splitlines():
        if any(s in line for s in ("HISTORY_CHAT Recorded ", "HISTORY_CHAT No open receipt", "HISTORY_CHAT You do not have permission", "HISTORY_CHAT Existing operation.")):
            print(line[line.index("HISTORY_CHAT"):].strip())
assert re.findall(r"HISTORY_PAGE \d count=(\d+)", a) == ["20", "20", "5"]
for team in ["alpha", "rival"]:
    file = world / f"data/ftb_lib/teams/ftbquests/{team}.dat"
    saved = read(file) if file.exists() else {}
    assert not saved.get("ClaimedTeamRewards") and not saved.get("Tasks"), saved
folder = world / "questweft/hand-ins"
assert sum(1 for _ in folder.iterdir()) == 200006
for operation in ids + ["8b04d5e3-775d-398e-b845-5efc5ca404d5", "12340000-0000-4000-8000-000000000009"]:
    raw = (folder / (operation + ".receipt")).read_bytes()
    assert zlib.crc32(raw[:-8]) == int.from_bytes(raw[-8:], "big")
    assert raw[:-8].endswith(b"VOID" if operation == ids[19] else b"PENDING" if operation in ids else b"SETTLED")
print("PASS 100003 pairs including 44 outstanding after one operator void, two payments replay-safe, both teams reset")
