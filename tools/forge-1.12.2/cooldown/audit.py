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
expected = {
    "partial-claim": (3, 0, "0,3", "5,4"),
    "unloaded": (3, 4, "0,3", "5,4"),
    "restart": (3, 4, "0,3", "5,4"),
    "reset": (0, 4, "5,3", "5,4"),
    "repaid": (3, 4, "5,3", "2,4"),
    "second-cycle": (0, 7, "8,8", "2,4"),
    "rollback": (0, 2, "8,8", "2,4"),
    "age-99": (0, 2, "8,8", "2,4"),
    "age-100": (0, 0, "8,8", "2,4"),
    "manual-reset": (0, 1, "8,8", "2,4"),
}
for phase in (1, 2):
    log = (trial / f"{phase}.log").read_text()
    assert f"COOLDOWN_PASS round={phase}" in log
    for line in log.splitlines():
        if "COOLDOWN_STATE " not in line:
            continue
        name, *fields = line.split("COOLDOWN_STATE ")[1].split()
        state = dict(x.split("=") for x in fields)
        actual = int(state["progress"]), int(state["window"]), state["xp"], state["bread"]
        assert expected.pop(name) == actual, (name, actual)
        print(name, *fields)
assert not expected, expected
world = trial / "world"
for name, bread in [("WeftA", 2), ("WeftC", 4)]:
    identity = uuid.UUID(bytes=hashlib.md5(f"OfflinePlayer:{name}".encode()).digest(), version=3)
    player = read(world / "playerdata" / f"{identity}.dat")
    actual = player["XpTotal"], sum(stack["Count"] for stack in player["Inventory"] if stack["id"] == "minecraft:bread")
    assert actual == (8, bread), actual
    print(name, identity, "saved XP and bread", actual)
for name in ["alpha", "rival"]:
    file = world / f"data/ftb_lib/teams/ftbquests/{name}.dat"
    data = read(file) if file.exists() else {}
    assert data.get("Tasks", {}) == ({"0075100d": 1} if name == "alpha" else {}), data
    assert not data.get("ClaimedTeamRewards"), data
    print(name, "saved progress", data.get("Tasks", {}), "no active team claims")
payments = []
for file in sorted((world / "questweft/hand-ins").glob("*.receipt")):
    raw = file.read_bytes()
    assert raw[:-8].endswith(b"SETTLED") and file.stem.encode() in raw and file.with_suffix(".guard").is_file()
    assert zlib.crc32(raw[:-8]) == int.from_bytes(raw[-8:], "big")
    event, = [tag for tag in ["minecraft:bread", "shared_xp"] if tag.encode() in raw]
    payments.append(event)
assert sorted(payments) == ["minecraft:bread"] * 3 + ["shared_xp"] * 4, payments
print("PASS three settled payments and four settled shared rewards")
