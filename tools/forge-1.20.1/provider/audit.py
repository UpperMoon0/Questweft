"""Audit the archived provider-removal sequence against the actual author and team files."""
from hashlib import sha256
from pathlib import Path
import re
import sys

root = Path(sys.argv[1])
chapter = root.parent / "submission/factory_goals.snbt"
ledger = root / "team.snbt"
records = (root / "run.txt").read_text().splitlines()
tasks = re.findall(r'id: "([0-9A-F]+)"[^{}]*?type: "(questweft[^"]+)"', chapter.read_text())
if len(set(tasks)) != 7 or sum(key.startswith("questweft_refined_storage:") for _, key in tasks) != 2:
    raise ValueError("Unexpected author fixture")
for phase in ("seed", "absent", "restore"):
    absent = phase == "absent"
    for mod in ("refinedstorage", "questweft_refined_storage"):
        if f"PROVIDER_MOD {phase} {mod} loaded={str(not absent).lower()}" not in records:
            raise ValueError(f"Incorrect mod state for {phase} {mod}")
    for task, key in tasks:
        rs = key.startswith("questweft_refined_storage:")
        progress = 17 if rs else 23
        kind = "ftbquests:custom MissingProviderTask" if rs and absent else key + " MeasurementTask"
        if (f"PROVIDER_TASK {phase} {task} {kind} progress={progress}" not in records
                or f"{task}: {progress}L" not in ledger.read_text()):
            raise ValueError(f"Task mismatch for {phase} {task}")
    if f"PROVIDER_SAVED {phase}" not in records:
        raise ValueError(f"No save for {phase}")
    for path, name in ((chapter, chapter.name), (ledger, "825aeb94-1e3d-361c-9365-6e51a5ac3ebb.snbt")):
        if f"{sha256(path.read_bytes()).hexdigest()} {phase}-{name}" not in records:
            raise ValueError(f"Changed {name} on {phase}")
if not records[-1].startswith("PROVIDER_PASS "):
    raise ValueError("Incomplete run")
print("Verified 21 task readings, six mod states and six matching file hashes")
