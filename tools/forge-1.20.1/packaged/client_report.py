"""Collect brief evidence for the integrated client, preserving the original F2 image."""
from pathlib import Path
import re
import shutil
import sys

from dedicated import digest, root

destination = root / "docs/evidence/1.20.1/packaged"


def report(label, game):
    if label not in ("core", "upgrade", "kube", "kiln") and not re.fullmatch(r"installed-(core|Create|AE2|Mekanism|Refined-Storage|all)", label):
        raise ValueError(label)
    log = game / "console.log"
    text = log.read_text(errors="replace")
    if "[Server thread/ERROR]" in text or "An unexpected error" in text:
        raise RuntimeError(f"Server error in {log}")
    lines = text.splitlines()
    screen, = (game / "screenshots").glob("*.png")
    player = game / "saves/world/playerdata/7bbdb0b1-1967-335b-be5d-3c1a10fe3328.dat"
    if not screen.read_bytes().startswith(b"\x89PNG\r\n\x1a\n") or player.stat().st_size < 100:
        raise ValueError(game)
    print(label, "console-sha256", digest(log))
    print("player-sha256", digest(player), player.name)
    print("screenshot-sha256", digest(screen), label + ".png")
    print("mods-manifest-sha256", digest_manifest(game))
    for marker in ["Forge mod loading, version 47.4.21", "Starting integrated minecraft server version 1.20.1",
                   "WeftA[local:", "WeftA joined the game", "FTB Quests/]: Read ", "All dimensions are saved"]:
        print(next(line for line in lines if marker in line))
    for line in lines:
        if "WEFT_" in line:
            print(line)
    if label in ("kube", "kiln"):
        if any(marker not in text for marker in ("WEFT_REGISTERED", "WEFT_SCRIPT_PASS", "WEFT_SCRIPT_BOUND")):
            raise RuntimeError("Missing script check")
        team = game / "saves/world/ftbquests/7bbdb0b1-1967-335b-be5d-3c1a10fe3328.snbt"
        progress = re.search(r"task_progress:\s*\{([^}]*)\}", team.read_text())
        expected = [("0000000000201502", "3"), ("0000000000201504", "250")]
        if label == "kiln":
            if "WEFT_KILN" not in text:
                raise RuntimeError("Missing smelting result")
            expected.append(("0000000000201512", "1"))
        if not progress or sorted(re.findall(r"(\w+): (\d+)L", progress[1])) != expected:
            raise RuntimeError("Unexpected saved progress for " + label + " after repeated tokens")
        print("team-sha256", digest(team))
        print("task_progress", " ".join(progress[1].split()))
    shutil.copyfile(screen, destination / (label + ".png"))


def digest_manifest(game):
    from hashlib import sha256
    return sha256("".join(f"{digest(p)}  {p.name}\n" for p in sorted((game / "mods").glob("*.jar"))).encode()).hexdigest()


if __name__ == "__main__":
    for i, arg in enumerate(sys.argv[1:]):
        if i:
            print()
        label, path = arg.split("=", 1)
        report(label, Path(path))
