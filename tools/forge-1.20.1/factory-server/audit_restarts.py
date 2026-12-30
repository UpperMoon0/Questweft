"""Re-read stopped copies and compare Forge server logs, packaged JARs and the persisted FTB ledger."""
import hashlib
import json
import re
import sys
from pathlib import Path

sys.dont_write_bytecode = True
sys.path.insert(0, str(Path(__file__).resolve().parents[2]))
from factory_restart import MODES, check, verify


def read_team(path):
    text = path.read_text()
    section = re.search(r"task_progress:\s*\{([^}]*)\}", text)
    check(section is not None, f"{path}: missing FTB progress")
    return dict(re.findall(r'([0-9A-Fa-f]{16}):\s*(\d+)L', section.group(1)))


def audit(root):
    report = json.loads((root / "results.json").read_text())
    records, ledgers = {}, {}
    for mode in MODES:
        work = root / mode
        segments = report["runs"][mode]
        expected = {"control": [0], "clean": [0, 0], "forced": [-9, 0]}
        check([s["exit"] for s in segments] == expected[mode], f"{mode}: unexpected exits")
        for jar in (work / "mods").glob("*.jar"):
            with jar.open("rb") as file:
                check(hashlib.file_digest(file, "sha256").hexdigest() == report["sha256"][str(jar.relative_to(work))],
                      f"{mode}: unexpected binary {jar.name}")
        check(len(list((work / "mods").glob("*.jar"))) == len(report["sha256"]) - 1, "missing binary")
        rows = records[mode] = {}
        for segment in segments:
            log = work / segment["log"]
            for phase, snapshot in segment["snapshots"].items():
                rows[phase] = snapshot
                check(phase in ("before", "resume", "finish"), f"{mode}: bad phase")
                for marker in ("QUESTWEFT_RESTART", "QUESTWEFT_STORAGE"):
                    if marker.endswith("STORAGE") and report["mode"] == "off":
                        continue
                    prefix = f"{marker} {phase} "
                    seen = [json.loads(line.split(prefix, 1)[1]) for line in log.read_text().splitlines() if prefix in line]
                    actual = snapshot["storage"] if marker.endswith("STORAGE") else {k:v for k,v in snapshot.items() if k != "storage"}
                    check(seen == [actual], f"{mode}: inconsistent {prefix}")
        directory = work / "world/ftbquests"
        owner = directory / "00000000-0000-02ef-0000-000000000001.snbt"
        rival = directory / "00000000-0000-02ef-0000-000000000002.snbt"
        expected = {"0000000000752003": "4", "0000000000752004": "4"}
        if report["mode"] in ("both", "ae2"):
            expected["0000000000752005"] = "1"
        if report["mode"] in ("both", "rs"):
            expected["0000000000752006"] = "1"
            before = rows["before"]["storage"]["rsOrder"]
            check(before and before == rows["resume"]["storage"]["rsOrder"], f"{mode}: lost RS task")
        if report["mode"] == "both":
            for phase, snapshot in rows.items():
                storage = snapshot["storage"]
                check((storage["aeDelivered"], storage["rsDelivered"]) == ((64, 81) if phase == "finish" else (0, 0)),
                      f"{mode}: incorrect barrel totals")
        progress = read_team(owner)
        check(progress == expected and (not rival.exists() or not read_team(rival)), f"{mode}: persisted credit mismatch")
        ledgers[mode] = {"progress": progress, "rivalFile": rival.exists(),
                         "ownerSha256": hashlib.sha256(owner.read_bytes()).hexdigest()}
        before = work / "before-owner.snbt"
        if before.exists():
            ledger = read_team(before)
            check(ledger == {"0000000000752003": "1", "0000000000752004": "2"}, f"{mode}: wrong initial credit")
            ledgers[mode].update(before=ledger, beforeSha256=hashlib.sha256(before.read_bytes()).hexdigest())
    verify(records)
    (root / "ledgers.json").write_text(json.dumps(ledgers, indent=2) + "\n")
    print("Verified exit paths, hashes, logs and FTB ledgers", root)


if __name__ == "__main__":
    audit(Path(sys.argv[1]))
