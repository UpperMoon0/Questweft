"""Check the two-server trial independently of Java task and journal implementations."""
from pathlib import Path
import hashlib
import runpy
import sys
import uuid
import zlib

trial = Path(sys.argv[1])
read = runpy.run_path(str(Path(__file__).resolve().parents[1] / "hand-in/audit.py"))["read"]
for path in sorted((trial / "mods").glob("*.jar")):
    print(hashlib.sha256(path.read_bytes()).hexdigest(), path.name)
outstanding = set()
for phase in (1, 2):
    log = (trial / f"{phase}.log").read_text()
    marker = f"XPREPEAT_PASS round={phase} outstanding="
    assert log.count(marker) == 1
    receipt = str(uuid.UUID(log.split(marker)[1].split()[0]))
    outstanding.add(receipt)
    for player in ["WeftA", "WeftC"]:
        retry = f"XPREPEAT_RETRY {player} accepted=false receipt=false feedback="
        assert log.count(retry) == 1 and receipt in log.split(retry)[1].splitlines()[0]
    for line in log.splitlines():
        if "XPREPEAT_" in line:
            print(line[line.index("XPREPEAT_"):].strip())
assert len(outstanding) == 1
world = trial / "world"
for name, xp, bread in [("WeftA", 5, 3), ("WeftC", 0, 6)]:
    identity = uuid.UUID(bytes=hashlib.md5(f"OfflinePlayer:{name}".encode()).digest(), version=3)
    player = read(world / "playerdata" / f"{identity}.dat")
    actual = player["XpTotal"], sum(stack["Count"] for stack in player["Inventory"] if stack["id"] == "minecraft:bread")
    assert actual == (xp, bread), actual
    print(name, identity, "saved XP and bread", actual)
data = read(world / "data/ftb_lib/teams/ftbquests/alpha.dat")
assert not data.get("Tasks") and not data.get("ClaimedTeamRewards"), data
print("Saved team reset with no progress or claims")
files = list((world / "questweft/hand-ins").glob("*.receipt"))
assert len(files) == 2
for file in sorted(files):
    raw = file.read_bytes()
    assert file.stem.encode() in raw and file.with_suffix(".guard").is_file()
    assert zlib.crc32(raw[:-8]) == int.from_bytes(raw[-8:], "big")
    if file.stem in outstanding:
        assert b"shared_xp" in raw and raw[:-8].endswith(b"PENDING")
    else:
        assert b"minecraft:bread" in raw and raw[:-8].endswith(b"SETTLED")
assert outstanding.issubset({file.stem for file in files})
print("PASS one settled payment, one pending manual claim, no second debit")
