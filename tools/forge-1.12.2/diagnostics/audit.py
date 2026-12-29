"""Verify an isolated diagnostics/run.sh directory and its native screenshots."""
from pathlib import Path
import hashlib
import re
import sys

root = Path(sys.argv[1])
screens = Path(__file__).resolve().parents[3] / "forge-1.12.2/run/screenshots"
expected = ["Finish prerequisite", "Use your linker", "Visit the target", "Current: 0 items",
            "Access denied", "Current: 3 items", "Current: 8 items", "Current: 1 item",
            "Current: 8 items", "Last 20 ticks"]

def require(ok, reason):
    if not ok:
        raise ValueError(reason)

for process in ["first", "second"]:
    log = (root / (process + ".log")).read_text()
    require("DIAG_READY" in log and "DIAG_IDLE_OK" in log, process)
    require("AssertionError" not in log, process)
    for line in log.splitlines():
        if "DIAG_" in line:
            print(process, line[line.index("DIAG_"):])

for process, labels, messages in [
        ("owner", ["WeftA-" + str(n) for n in range(10)], expected),
        ("rival", ["WeftB-0"], [expected[1]]),
        ("rejoin", ["WeftA-reconnect"], [expected[6]])]:
    log = (root / (process + ".log")).read_text()
    require("BUILD SUCCESSFUL" in log, process)
    rows = re.findall(r"DIAG_OK (\S+) progress=(\d+) (.*)", log)
    require([label for label, _, _ in rows] == labels, rows)
    for (label, progress, text), wanted in zip(rows, messages):
        require(wanted in text, text)
        if label in ("WeftA-6", "WeftA-8", "WeftA-reconnect"):
            require(int(progress) > 0, label)
        elif label != "WeftA-9":
            require(int(progress) == 0, label)
        if label in ("WeftA-0", "WeftA-1", "WeftA-2", "WeftA-4", "WeftB-0"):
            require("Current:" not in text, text)
        png = screens / (label + ".png")
        require(png.stat().st_mtime >= (root / "disposable-diagnostics").stat().st_mtime, png)
        print(label, progress, text)
        print(hashlib.sha256(png.read_bytes()).hexdigest(), png.name)
