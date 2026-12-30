"""Check the stopped connected.py pair and retain aggregate JFR data only."""
from hashlib import sha256
import json
from pathlib import Path
import re
import shutil
import subprocess
import sys

root, destination = map(Path, sys.argv[1:])
server, game = root / "server", root / "game"
log, client = ((folder / "console.log").read_text(errors="replace") for folder in (server, game))
team, = (server / "world/ftbquests").glob("7bbdb0b1*.snbt")
progress = re.search(r"task_progress:\s*\{([^}]*)\}", team.read_text())[1]
values = sorted(re.findall(r"(\w+): (\d+)L", progress))
if values != [(f"5C000000000000{i:02X}", "2") for i in range(32)]:
    raise RuntimeError(values)
manifest = (server / "mods.sha256").read_text()
for folder in (server, game):
    if manifest != (folder / "mods.sha256").read_text() or any(
        sha256((folder / "mods" / name).read_bytes()).hexdigest() != digest
        for digest, name in (row.split(maxsplit=1) for row in manifest.splitlines())
    ):
        raise RuntimeError("Mismatched binaries")
print(manifest)
for source, checks in (
    (log, ["WEFT_CONNECTED", *[f"WEFT_TICK_{i}" for i in range(400, 6001, 400)],
           "There are 1 of a max", "No force loaded chunks", "All dimensions are saved"]),
    (client, ["1. minecraft:barrel", "2. minecraft:barrel", "Marked 1, -59, 0 with particles."])
):
    if not all(check in source for check in checks):
        raise RuntimeError("Incomplete session")
    for line in source.splitlines():
        if any(check in line for check in checks + ["Reloading!", "Saved the game"]):
            print(line)
if log.count("Reloading!") != 3 or log.count("Saved the game") < 4:
    raise RuntimeError("Missing save or reload")
print("team", sha256(team.read_bytes()).hexdigest(), "32 linked tasks at 2/8")
recording, = (server / "debug").glob("*.jfr")
report, = (server / "debug").glob("jfr-report-*.json")
data = json.loads(report.read_text())
stats = {key: data[key] for key in ("durationMs", "serverTick", "heap")}
for side in ("sent", "received"):
    stats[side] = {key: data["network"][side][key] for key in ("count", "totalBytes")}
events = json.loads(subprocess.check_output(["jfr", "print", "--json", "--events", "jdk.GCHeapSummary", recording]))
stats["postGCBytes"] = [e["values"]["heapUsed"] for e in events["recording"]["events"]
                        if e["values"]["when"] == "After GC"]
print("JFR", sha256(recording.read_bytes()).hexdigest())
print(json.dumps(stats, indent=2))
screen, = (game / "screenshots").glob("*.png")
shutil.copyfile(screen, destination / "connected.png")
