"""Check the wire, FTB's actual chapter files and the second team's persisted task counters."""
from pathlib import Path
import hashlib
import re
import runpy
import sys

tools = Path(__file__).resolve().parents[1]
read = runpy.run_path(str(tools / "hand-in/audit.py"))["read"]
writer, reader, missing = map(Path, sys.argv[1:])
expected = {
    "questweft:items": ("minecraft:bread", 64),
    "questweft_create:rpm": ("create:millstone", 16),
    "questweft_mekanism:machine_active": ("mekanism:machineblock", 1),
    "questweft_ae2:item_stock": ("minecraft:iron_ingot", 128),
    "questweft_refined_storage:disks": ("refinedstorage:storage_disk@1", 2),
}


def check(condition, detail):
    if not condition:
        raise ValueError(detail)


def files(root):
    folder = root / "config/ftbquests/normal/chapters/00654001"
    return {f.name: f.read_bytes() for f in sorted(folder.glob("*.snbt"))}


def logs(run, mode):
    client = (run / "client.log").read_text()
    server = (run / "server.log").read_text()
    check("BUILD SUCCESSFUL" in client and "AUTHOR_SUCCESS " + mode in client, run)
    check("AssertionError" not in server and "Stopping server" in server, run)
    if mode == "reader":
        check("AUTHOR_PACKET" not in server and "DIAG_IDLE_OK" in server, run)
    else:
        check("AUTHOR_ROLE WeftA edit=true" in server, run)
        for evidence in ("AUTHOR_ONCE MINIMUM 64 items (once)", "AUTHOR_PRESERVED MINIMUM 64 items for 100 ticks",
                         "AUTHOR_HINT threshold", "AUTHOR_HINT duration", "duration=-1", "threshold=7mB"):
            check(evidence in client, evidence)
    for line in (server + client).splitlines():
        if "AUTHOR_" in line and "AUTHOR_POLL" not in line:
            print(mode, line[line.index("AUTHOR_"):])
        elif "FULL_EDITOR_" in line:
            print(mode, line[line.index("FULL_EDITOR_"):])
        elif "DIAG_IDLE_OK" in line or "DIAG_REPAIR " in line:
            print(mode, line[line.index("DIAG_"):])
    for jar in sorted((run / "mods").glob("*.jar")):
        print(mode, hashlib.sha256(jar.read_bytes()).hexdigest(), jar.name)
    return server, client


ws, wc = logs(writer, "writer")
check("AUTHOR_CANCEL packets=0 quests=0" in ws and "AUTHOR_EXIT packets=5 quests=5" in ws, ws[-250:])
check(re.findall(r"AUTHOR_PACKET MessageCreateTaskAt (\d+)", ws) == list("12345"), writer)
for goal in ("questweft_create:rpm", "questweft_mekanism:machine_active"):
    for rejected in ("minecraft:stone", "minecraft:chest"):
        check(wc.count(f"AUTHOR_INCOMPATIBLE {goal} {rejected} ") == 1, (goal, rejected))
for field, duration in (("duration-time", "5 seconds"), ("interval", "0.2 seconds")):
    check(re.search(rf"AUTHOR_HINT {field} (?:§b)?{re.escape(duration)} at 20 TPS", wc), field)
search = {
    "questweft:fluid": "water",
    "questweft_mekanism:chemical_consumption": "oxygen",
    "questweft_ae2:assembly": "minecraft:stick",
    "questweft_ae2:fluid_stock": "water",
    "questweft_refined_storage:fluid_stock": "water",
    "questweft_mekanism:chemical_stock": "oxygen",
}
for key, selected in search.items():
    check(wc.count(f"AUTHOR_SELECTED {key} {selected} ") == 1, key)
chapter = files(writer)
check(len(chapter) == 6 and "chapter.snbt" in chapter, list(chapter))
ids = {}
for name, raw in chapter.items():
    print(hashlib.sha256(raw).hexdigest(), name)
    if name == "chapter.snbt":
        continue
    text = raw.decode()
    key = re.search(r'type: "([^"]+)"', text).group(1)
    resource, threshold = expected[key]
    uid = re.search(r'uid: "([a-fA-F0-9]+)"', text).group(1)
    check(any(f"FULL_EDITOR_PICK {key} " in row and row.endswith("selected=" + resource)
              for row in wc.splitlines()), key)
    check(key not in ids and uid not in ids.values(), key)
    ids[key] = uid
    for field in [f'filter: "{resource}"', f'threshold: {threshold}L', 'duration: 100', 'comparison: "MINIMUM"']:
        check(field in text, text)
    check(f"AUTHOR_ECHO {uid} {key}" in wc and f"AUTHOR_STORED {uid} {key}" in ws, key)

check(f"AUTHOR_SELECTED questweft:compound {ids['questweft:items']} " in wc, ids)
rs, rc = logs(reader, "reader")
check("AUTHOR_ROLE WeftB edit=false" in rs and "DIAG_IDLE_OK" in rs, reader)
check(chapter == files(reader), "Reader rewrote the definition")
teams = reader / "world/data/ftb_lib/teams/ftbquests"
totals = read(teams / "rival.dat").get("Tasks", {})
alpha = read(teams / "alpha.dat").get("Tasks", {}) if (teams / "alpha.dat").exists() else {}
for key, uid in ids.items():
    rows = re.findall(rf"AUTHOR_PROGRESS {uid} {re.escape(key)} phase=(\d+) progress=(\d+)", rc)
    check(len(rows) == 2 and rows[0] == ("0", "0") and rows[1][0] == "1" and 0 < int(rows[1][1]) < 100, rows)
    check(f"AUTHOR_HELD {uid} {key} progress=100" in rc, key)
    check(totals.get(uid) == 100 and not alpha.get(uid), (totals, alpha))
    print("FTB_DISK", uid, key, "rival=100 alpha=0")

ms, mc = logs(missing, "missing")
check("AUTHOR_MISSING unknown=1" in ms and "AUTHOR_EXIT packets=0 quests=5" in ms, missing)
check("AUTHOR_HINT filter" in mc and "AUTHOR_REJECT" in mc and "AUTHOR_CANCEL packets=0 quests=5" in ms, missing)
check(not any((missing / "mods").glob("*KDvYkUg3*")), missing)
check(chapter == files(missing), "Missing provider changed the chapter on disk")
print("MISSING_COPY byte-identical after shutdown")
print("AUTHOR_AUDIT_OK")
