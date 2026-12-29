"""Read only the dedicated fixture's legacy player and FTB NBT, independent of Questweft."""
import gzip
from pathlib import Path
from struct import unpack
import sys


def read(path):
    with gzip.open(path, "rb") as stream:
        def number(fmt):
            return unpack(">" + fmt, stream.read({"b": 1, "h": 2, "i": 4, "q": 8, "f": 4, "d": 8}[fmt]))[0]

        def string():
            return stream.read(number("h")).decode("utf8")

        def payload(kind):
            if 1 <= kind <= 6:
                return number("bhiqfd"[kind - 1])
            if kind == 8:
                return string()
            if kind == 10:
                obj = {}
                while True:
                    tag = number("b")
                    if tag == 0:
                        return obj
                    key = string()
                    obj[key] = payload(tag)
            subtype = number("b") if kind == 9 else {7: 1, 11: 3, 12: 4}[kind]
            return [payload(subtype) for _ in range(number("i"))]

        if number("b") != 10 or string() != "":
            raise ValueError(path)
        return payload(10)


def audit(world, step, phase):
    payer = read(world / "playerdata/7bbdb0b1-1967-335b-be5d-3c1a10fe3328.dat")
    ftb = world / "data/ftb_lib"
    team = read(ftb / "players/wefta.dat")["TeamID"]

    def progress(name):
        path = ftb / f"teams/ftbquests/{name}.dat"
        data = read(path) if path.exists() else {}
        return data.get("Tasks", {}).get("00751003", 0), data.get("ClaimedTeamRewards", [])

    alpha, claims = progress("alpha")
    if progress("rival") != (0, []):
        raise ValueError("rival earned progress or rewards")
    stack, = payer["Inventory"]
    if (stack["Slot"], stack["id"]) != (0, "minecraft:bread"):
        raise ValueError(stack)
    paid = payer.get("ForgeData", {}).get("PlayerPersisted", {}).get("questweft:v1:751003", {}).get("units", 0)
    actual = stack["Count"], paid, alpha, payer["XpTotal"], claims, team

    shared = step in ("claim", "split", "cancel")
    crash = phase == "crash"
    baseline = crash and step == "before"
    moved = step == "party" and phase == "recover"
    expected = (
        8 if baseline else 5,
        0 if baseline or shared or step == "provider" else 3,
        0 if moved or (crash and step in ("before", "removed", "party", "provider")) else 3,
        0 if baseline or step == "provider" or (crash and step == "claim") else 7,
        [0x751004] if shared and not crash else [],
        "rival" if moved else "alpha",
    )
    if step in ("damaged", "orphan"):
        expected = (5 if crash else 4, 3, 0, 0, [], "alpha")
        control = payer["ForgeData"]["PlayerPersisted"].get("questweft:v1:751005", {}).get("units", 0)
        for owner in ("alpha", "rival"):
            file = ftb / f"teams/ftbquests/{owner}.dat"
            data = read(file) if file.exists() else {}
            if data.get("Tasks", {}).get("00751005", 0) != (1 if owner == "alpha" and not crash else 0):
                raise ValueError("control team mismatch")
        if control != (0 if crash else 1):
            raise ValueError("control payer mismatch")
        print(f"HAND_IN_CONTROL alpha={control}")
    elif step == "cancel":
        expected = (5, 0, 3, 0, [0x751004], "alpha")
    if actual != expected:
        raise ValueError(f"{step} {phase} expected {expected} got {actual}")
    print(f"HAND_IN_DISK {step} {phase} bread={actual[0]} personal={paid} progress={alpha} "
          f"xp={actual[3]} claims={len(claims)} payerTeam={team} rival=0")


if __name__ == "__main__":
    audit(Path("world"), *sys.argv[1:])
