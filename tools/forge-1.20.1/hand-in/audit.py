"""Inspect the exact one-stack Forge test fixture, independently of the Java receipt reader."""
from gzip import decompress
from itertools import permutations
from pathlib import Path
import re
import sys
import uuid
from zlib import crc32

PAYER = uuid.UUID("7bbdb0b1-1967-335b-be5d-3c1a10fe3328")
MATE = uuid.UUID("825aeb94-1e3d-361c-9365-6e51a5ac3ebb")
THIRD = uuid.UUID("35965539-d250-36c3-8eaf-78c752a5e3f3")


def require(condition, reason):
    if not condition:
        raise ValueError(reason)


def player(root, person, xp, bread):
    data = decompress((root / "playerdata" / f"{person}.dat").read_bytes())
    require(data.count(b"\x03\x00\x07XpTotal" + xp.to_bytes(4, "big")) == 1, "wrong XP")
    if bread:
        fields = [b"\x01\x00\x05Count" + bytes([bread]), b"\x01\x00\x04Slot\x00",
                  b"\x08\x00\x02id\x00\x0fminecraft:bread"]
        inventory = b"\x09\x00\x09Inventory\x0a\x00\x00\x00\x01"
        require(any(inventory + b"".join(order) + b"\0" in data for order in permutations(fields)),
                f"expected {bread} bread in slot zero and no other stacks")
    return data


def audit_party(root, phase):
    require(phase in ("crash", "move", "recover", "verify"), "unknown party phase")
    first = phase == "crash"
    remaining = 6 if first else 3
    for member, xp, bread in ((PAYER, 7, 9), (MATE, 0, 9), (THIRD, 0, remaining)):
        data = player(root, member, xp, bread)
        tasks = [b"753003"]
        if member == THIRD:
            tasks.append(b"753006")
            if not first:
                tasks.append(b"753008")
        require(all(data.count(b"questweft:v1:" + task) == 1 for task in tasks),
                f"missing party progress for {member}")
        require(data.count(b"\x04\x00\x05units" + (3).to_bytes(8, "big")) == len(tasks),
                f"wrong party units for {member}")
    team, = (text for path in (root / "ftbquests").glob("*.snbt")
             if 'name: "Weft_party#' in (text := path.read_text()))
    progress = re.search(r"task_progress:\s*\{([^}]*)\}", team)
    keys = ["753003"] if first else ["753003", "753006", "753008"]
    require(progress and sorted(re.findall(r"0{10}(753\d{3}): 3L", progress[1])) == keys,
            "wrong persisted party progress")
    require(re.search(r'claimed_rewards:\s*\{\s*"0{32}:0000000000753004": [1-9]\d*L\s*\}', team),
            "wrong automatic party claim")
    print(f"HAND_IN_DISK party {phase} bread=9/9/{remaining} xp=7/0/0 teamTasks={len(keys)} sharedClaims=1")


def audit_repeat(root, phase):
    cycles = {"first": 1, "second": 2, "verify": 2}[phase]
    reduced = root.name == "world-reduced"
    pending = reduced and phase != "verify"
    if pending:
        cycles = 1
    bread, xp = 8 - 3 * cycles, 3 if pending else 7 * cycles
    player(root, PAYER, xp, bread)
    player(root, MATE, 0, 8)
    team, = (file for file in (root / "ftbquests").glob("*.snbt") if "0000000000751002" in file.read_text())
    text = team.read_text()
    require(re.search(r"completion_count:\s*\{\s*0000000000751002: " + str(cycles) + r"\s*\}", text),
            "wrong persisted completion count")
    require(not re.search(r"0000000000751003: [1-9]", text) and ":0000000000751004" not in text,
            "stale progress or shared claim")
    receipts = list((root / "questweft/hand-ins").glob("*.receipt"))
    if root.name.startswith("world-load"):
        count = int(root.name.removeprefix("world-load"))
        new = [p for p in receipts if not p.name.startswith("00000000-0000-04b1-0000-")]
        require(len(receipts) - len(new) == count, "wrong seed count")
        receipts = new
    void = reduced and not pending
    require(len(receipts) == cycles * 2 + int(void), "incorrect receipt count")
    stages = []
    kinds = []
    for receipt in receipts:
        data = receipt.read_bytes()
        require(crc32(data[:-8]) == int.from_bytes(data[-8:], "big"), "receipt checksum")
        require(team.stem.encode() in data, "wrong team")
        if void and data[:-8].endswith(b"\x00\x04VOID"):
            require(b"minecraft:bread" in data and str(PAYER).encode() not in data, "wrong provider probe")
            stages.append("VOID")
            continue
        stage = "PENDING" if pending and b"shared_xp" in data else "SETTLED"
        require(data[:-8].endswith(b"\x00\x07" + stage.encode()) and str(PAYER).encode() in data,
                "wrong stage or recipient")
        stages.append(stage)
        for item, amount in (("minecraft:bread", 3), ("shared_xp", 7)):
            if item.encode() + amount.to_bytes(4, "big") in data:
                kinds.append(item)
    require(sorted(kinds) == ["minecraft:bread"] * cycles + ["shared_xp"] * cycles, "wrong receipt pair")
    details = f" pending={stages.count('PENDING')} void={stages.count('VOID')}" if reduced else ""
    print(f"HAND_IN_DISK {root.name.removeprefix('world-')} {phase} bread={bread}/8 xp={xp}/0 "
          f"completed={cycles} settled={stages.count('SETTLED')}{details}")


def audit(root, phase):
    if root.name in ("world-reduced", "world-repeat", "world-load10000", "world-load100000"):
        return audit_repeat(root, phase)
    if root.name == "world-bonus":
        entries = [p.read_bytes() for p in (root / "questweft/hand-ins").glob("*.receipt")]
        require(len(entries) == 2 and sum(e[:-8].endswith(b"PENDING") and b"shared_item" in e
                                          for e in entries) == 1, "partial grant")
        player(root, MATE, 0, 8)
        # Inspect this fresh Forge 1.20.1 world's zlib-compressed Anvil entity chunks.
        import zlib
        apple = b"\x08\x00\x02id\x00\x0fminecraft:apple"
        owner = b"\x0b\x00\x05Owner\x00\x00\x00\x04" + PAYER.bytes
        spill = 0
        for region in (root / "entities").glob("*.mca"):
            raw = region.read_bytes()
            for pos in range(0, 4096, 4):
                offset = int.from_bytes(raw[pos:pos+3], "big") * 4096
                if not offset:
                    continue
                require(raw[offset+4] == 2, "unexpected region compression")
                chunk = zlib.decompress(raw[offset+5:offset+4+int.from_bytes(raw[offset:offset+4], "big")])
                if apple in chunk:
                    require(owner in chunk and b"minecraft:item" in chunk, "missing drop owner")
                    spill += sum(chunk.count(b"\x0a\x00\x04Item" + b"".join(pair) + b"\0")
                                 for pair in permutations([apple, b"\x01\x00\x05Count\x01"]))
        require(spill == 1, "expected one spilled apple")
        data = player(root, PAYER, 0, 0)
        require(any(b"".join(fields) + b"\0" in data for fields in permutations(
            [apple, b"\x01\x00\x05Count\x40", b"\x01\x00\x04Slot\x01"])), "missing 64 apples")
        print("HAND_IN_DISK bonus 64 apples, 1 payer-owned drop, 1 pending grant, unchanged teammate")
        return
    if root.name in ("world-item", "world-mixed"):
        cycles = 1 if phase == "first" else 2
        mixed = root.name == "world-mixed"
        data = player(root, PAYER, 7 * cycles if mixed else 0, 0)
        player(root, MATE, 0, 8)
        for slot, item, count in ((0, b"minecraft:bread", 8 - 3 * cycles), (1, b"minecraft:apple", 2 * cycles)):
            fields = [b"\x01\x00\x05Count" + bytes([count]), b"\x01\x00\x04Slot" + bytes([slot]),
                      b"\x08\x00\x02id\x00\x0f" + item]
            require(any(b"".join(values) + b"\0" in data for values in permutations(fields)), "wrong stack")
        entries = [p.read_bytes() for p in (root / "questweft/hand-ins").glob("*.receipt")]
        require(len(entries) == (2 + int(mixed)) * cycles, "receipt count")
        for entry in entries:
            require(crc32(entry[:-8]) == int.from_bytes(entry[-8:], "big") and entry[:-8].endswith(b"SETTLED")
                    and str(PAYER).encode() in entry, "unsettled or wrong payer")
        require(sum(b"shared_item" in e for e in entries) == cycles, "item receipt count")
        require(sum(b"shared_xp" in e for e in entries) == cycles * int(mixed), "XP receipt count")
        team, = [p for p in (root / "ftbquests").glob("*.snbt") if "0000000000751002" in p.read_text()]
        require(re.search(r"completion_count:\s*\{\s*0000000000751002: " + str(cycles) + r"\s*\}", team.read_text()),
                "completion count")
        print(f"HAND_IN_DISK {root.name} {phase} cycles={cycles} bread={8-3*cycles}/8 apples={2*cycles}/0 "
              f"xp={7*cycles*int(mixed)}/0 settled={len(entries)}")
        return
    if root.name == "world-transfer":
        held = 6 if phase == "move" else 9
        player(root, PAYER, 0, 12)
        player(root, MATE, 0, 12)
        player(root, THIRD, 0, held)
        stages = []
        for path in (root / "questweft/hand-ins").glob("*.receipt"):
            data = path.read_bytes()
            require(crc32(data[:-8]) == int.from_bytes(data[-8:], "big"), "transfer checksum")
            require(str(THIRD).encode() in data, "wrong transfer payer")
            stage, = (name for name in ("SETTLED", "PENDING", "VOID") if data[:-8].endswith(name.encode()))
            stages.append(stage)
        expected = ["PENDING"] if phase == "crash" else ["SETTLED", "PENDING" if phase == "move" else "VOID"]
        require(sorted(stages) == sorted(expected), "wrong transfer stages")
        print(f"HAND_IN_DISK transfer {phase} bread=12/12/{held} xp=0/0/0 stages={sorted(stages)}")
        return
    if root.name == "world-party":
        return audit_party(root, phase)
    if root.name == "world-events" and phase == "live":
        player(root, PAYER, 6, 9)
        player(root, MATE, 7, 0)
        team, = (root / "ftbquests").glob("*.snbt")
        require(re.search(r'claimed_rewards:\s*\{\s*"0{32}:000000000075400C": [1-9]\d*L\s*\}',
                          team.read_text()), "wrong nested claim record")
        print("HAND_IN_DISK events bread=9 payerXP=6 mateXP=7 sharedClaims=1")
        return
    shared = root.name in ("world-split", "world-claim")
    require(shared or root.name in ("world-before", "world-removed", "world-credited", "world-xp"),
            "use a disposable hand-in world")
    require(phase in ("crash", "recover", "verify"), "unknown phase")
    crash = phase == "crash"
    debited = not crash or root.name not in ("world-before", "world-xp")
    bread = 5 if debited else 8
    xp = 7 if debited and not (crash and root.name == "world-claim") else 0
    data = player(root, PAYER, xp, bread)
    personal = 3 if debited and not shared else 0
    require(data.count(b"questweft:v1:751003") == (1 if personal else 0), "wrong personal receipt count")
    require(data.count(b"\x04\x00\x05units" + (3).to_bytes(8, "big")) == (1 if personal else 0),
            "wrong personal units")
    team = (root / "ftbquests" / f"{PAYER}.snbt").read_text()
    progress = 3 if shared or not crash or root.name == "world-credited" else 0
    expected = "0000000000751003: 3L" if progress else ""
    require(re.search(r"task_progress:\s*\{\s*" + expected + r"\s*\}", team), "wrong team progress")
    flags = re.findall(r'"0{32}:0000000000751004": [1-9]\d*L', team)
    require(len(flags) == (1 if shared and not crash else 0), "wrong shared claim count")
    print(f"HAND_IN_DISK {root.name} {phase} bread={bread} personal={personal} "
          f"progress={progress} xp={xp} claims={len(flags)}")


if __name__ == "__main__":
    audit(Path(sys.argv[1]), sys.argv[2])
