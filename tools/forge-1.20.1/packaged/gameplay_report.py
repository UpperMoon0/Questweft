"""Cross-check installed jar sets, import, completed progress, player save and F2 capture."""
from client_report import report as client, digest_manifest
from dedicated import Path, digest, root
from gameplay import devices
import client_report
import re
import sys
import summarize

def audit(server, game):
    name = server.name
    if name not in devices and name != "all":
        raise ValueError(name)
    summarize.report(server)
    if digest_manifest(game) != digest(server / "mods.sha256"):
        raise ValueError("Server and client jars differ")
    profile = list(devices) if name == "all" else [name]
    text = (game / "console.log").read_text(errors="replace")
    if "WEFT_BOUND" not in text or f"Loaded 1 chapter groups, {len(profile)+1} chapters" not in text:
        raise ValueError("Missing example or setup")
    for path in (server / "config/ftbquests/quests/chapters").glob("*.snbt"):
        target = game / "config/ftbquests/quests/chapters" / path.name
        # FTB normalizes layout and serializes explicit defaults on the first save.
        for key in ("id", "type", "scope", "filter", "input", "output", "recipe"):
            pattern = r'\b' + key + r':\s*"([^"]+)"'
            before = sorted(re.findall(pattern, path.read_text()))
            after = sorted(re.findall(pattern, target.read_text()))
            if before != after:
                raise ValueError((path, key, before, after))
        print("chapter input and saved", path.name, digest(path), digest(target))
    team = game / "saves/world/ftbquests/7bbdb0b1-1967-335b-be5d-3c1a10fe3328.snbt"
    body = team.read_text()
    for i, key in enumerate(profile):
        task = f"5B0000000000002{i}"
        completed = re.search(r"\bcompleted:\s*\{([^}]*)\}", body)
        progress = re.search(r"task_progress:\s*\{([^}]*)\}", body)
        if not completed or not progress or not re.search(task + r": 1L\b", progress[1]) or task not in completed[1]:
            raise RuntimeError("Missing completion for " + key)
        print("completed", task, devices[key][0], 1)
    print("team-sha256", digest(team))
    client_report.destination = root / "docs/evidence/1.20.1/packaged/matrix"
    client_report.destination.mkdir(exist_ok=True)
    client("installed-" + name, game)

if __name__ == "__main__":
    audit(Path(sys.argv[1]), Path(sys.argv[2]))
