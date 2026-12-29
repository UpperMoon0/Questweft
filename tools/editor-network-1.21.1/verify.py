"""Check both runs' EDIT_ lines, including exact observed values in the pinned pack."""
from pathlib import Path
import sys

lines = Path(sys.argv[1]).read_text(encoding="utf-8").splitlines()


def select(prefix):
    return [line.removeprefix(prefix) for line in lines if line.startswith(prefix)]


if select("EDIT_READY ") != ["restart=false quests=0", "restart=true quests=7"]:
    raise SystemExit("Expected blank and reopened chapters")
if select("EDIT_PASS ") != ["saved=7", "all thresholds"]:
    raise SystemExit("Missing completion markers")
sent = sorted(select("EDIT_SEND "))
if len(sent) != 7 or len(set(sent)) != 7 or not all(t.endswith("for 1200 ticks") for t in sent):
    raise SystemExit("Expected seven different previews")
for player in ("WeftAuthor", "WeftReader"):
    if sorted(select("EDIT_RECEIVED " + player + " ")) != sent:
        raise SystemExit("Preview mismatch for " + player)
expected = {
    "questweft:items": ("Current 32 items", "Current 34 items"),
    "questweft:infrastructure": ("No reading.", "Current 1 "),
    "questweft_ae2:online": ("Network unavailable.", "Current 1 network"),
    "questweft_refined_storage:online": ("Network unavailable.", "Current 1 network"),
    "questweft_create:rpm": ("Current 16 RPM", "Current 64 RPM"),
    "questweft_mekanism:machine_active": ("Current 0 ", "Current 1 "),
    "questweft_refined_storage:disk_percent": ("Current 0%", "Current 50%"),
}
if {t.split()[0] for t in sent} != set(expected):
    raise SystemExit("Missing preview")
readings = select("EDIT_READING ")
if len(readings) != 2 * len(expected):
    raise SystemExit("Expected two readings per objective")
for i, line in enumerate(readings):
    metric, phase, progress, text = line.split(" ", 3)
    if metric != list(expected)[i // 2] or phase != f"phase={i}":
        raise SystemExit("Unexpected objective or phase " + line)
    value = int(progress.removeprefix("progress="))
    if not (value == 0 if i % 2 == 0 else 0 < value < 1200):
        raise SystemExit("Unexpected progress " + line)
    if expected[metric][i % 2] not in text:
        raise SystemExit("Unexpected reading " + line)
print("Seven matching previews and fourteen live readings passed.")
