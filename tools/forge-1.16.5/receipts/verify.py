"""Cross-check final receipt files independently of Minecraft and Questweft."""
from collections import Counter
from hashlib import md5
from io import BytesIO
from pathlib import Path
import sys
from uuid import UUID
from zlib import crc32

from audit import PAYER, audit, require


def operation(key):
    return UUID(bytes=md5(key.encode("ascii")).digest(), version=3)


def read(path):
    raw = path.read_bytes()
    require(len(raw) >= 8 and crc32(raw[:-8]) == int.from_bytes(raw[-8:], "big"), f"bad CRC in {path}")
    data = BytesIO(raw[:-8])

    def take(length):
        value = data.read(length)
        require(len(value) == length, f"truncated {path}")
        return value

    def number(length):
        return int.from_bytes(take(length), "big")

    def string():
        # All strings in these fixtures are ASCII, also valid Java modified UTF-8.
        return take(number(2)).decode("ascii")

    require(number(4) == 1, f"unknown receipt format in {path}")
    op = UUID(string())
    require(op == UUID(path.stem), f"operation mismatch in {path}")
    player = UUID(string()) if number(1) else None
    require(UUID(string()) == PAYER and number(8) == 0x751002, f"team or quest mismatch in {path}")
    task, item, amount = number(8), string(), number(4)
    require(number(8) == 0, f"unexpected starting progress in {path}")
    stage = string()
    require(not data.read(1), f"extra bytes in {path}")
    return op, (player, task, item, amount, stage)


def verify(world):
    audit(world, "verify")
    step = world.name.partition("world-")[2]
    original = operation("receipt-" + step)
    expected = {}
    if step in ("before", "xp", "provider"):
        expected[original] = (None if step == "provider" else PAYER, 0x751003, "minecraft:bread", 3, "VOID")
        original = operation("fresh")
    expected[original] = (PAYER, 0x751003, "minecraft:bread", 3, "SETTLED")
    if step == "auto":
        expected[operation("renew")] = (PAYER, 0x751003, "minecraft:bread", 3, "SETTLED")
    claims = {"claim": ["VOID", "SETTLED"], "split": ["SETTLED"], "mismatch": ["PENDING"],
              "auto": ["SETTLED", "SETTLED"]}
    payouts = Counter((PAYER, 0x751004, "shared_xp", 7, stage) for stage in claims.get(step, []))
    if step == "mismatch":
        payouts[(PAYER, 0x751005, "shared_xp", 1, "SETTLED")] += 1
    actual = dict(read(file) for file in (world / "questweft/hand-ins").glob("*.receipt"))
    for op, fields in expected.items():
        require(actual.pop(op, None) == fields, f"{step} unexpected payment state for {op}")
    require(Counter(actual.values()) == payouts, f"{step} unexpected reward receipts")
    print(f"HAND_IN_JOURNAL {step} payments={len(expected)} claims={len(actual)} pending={int(step == 'mismatch')}")


if __name__ == "__main__":
    if len(sys.argv) < 2:
        raise SystemExit("Supply one or more world-* directories after all three phases.")
    for root in sys.argv[1:]:
        verify(Path(root))
