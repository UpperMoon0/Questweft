"""Compare saved FTB task IDs, returned titles, server probes and observer tooltip text."""
import hashlib
from pathlib import Path
import re
import sys

base = Path(sys.argv[1])
chapter = (base / "factory_goals.snbt").read_bytes()
author = (base / "author.txt").read_text().splitlines()
observer = (base / "observer.txt").read_text().splitlines()
titles = (base / "titles.txt").read_text().splitlines()
if "AUTHOR_PASS seven native submissions" not in author or "OBSERVER_PASS 7 titles and 14 readings" not in observer:
    raise ValueError("missing GameTest pass")
if len(set(titles)) != 7 or chapter.count(b"duration: 1200") != 7:
    raise ValueError("invalid sustained task count")
for entry in titles:
    task, title = entry.split(" ", 1)
    if chapter.count(f'id: "{task}"'.encode()) != 1 or author.count("AUTHOR_SEND " + title) != 1:
        raise ValueError(f"missing unique author record {entry}")
    if observer.count("OBSERVER_TITLE " + entry) != 1:
        raise ValueError(f"missing synchronized title {entry}")
expected = [
    ("Current 5 items · Target 33 items", "Current 48 items · Target 33 items"),
    ("Missing target.", "Current 1 · Target 1"),
    ("Network unavailable.", "Current 1 network · Target 1 network"),
    ("Network unavailable.", "Current 1 network · Target 1 network"),
    ("Current 0% · Target 33%", "Current 50% · Target 33%"),
    ("Current 16 RPM · Target 33 RPM", "Current 64 RPM · Target 33 RPM"),
    ("Current 0 · Target 1", "Current 1 · Target 1")
]
for i in range(14):
    view, = [line for line in observer if line.startswith(f"OBSERVER_VIEW {i} ")]
    server, = [line for line in observer if line.startswith(f"OBSERVER_SERVER {i} ")]
    if expected[i // 2][i % 2] not in view:
        raise ValueError(view)
    left = int(re.search(r"([0-9]+) of 1200 ticks left", view)[1])
    progress = int(server.rsplit("=", 1)[1])
    if (i % 2 == 0 and (left != 1200 or progress != 0)) or (i % 2 and not (0 < left < 1200 and 0 < progress < 1200)):
        raise ValueError(f"unexpected progress {view} {server}")
    if not (base / f"observer-{i}.png").read_bytes().startswith(b"\x89PNG\r\n\x1a\n"):
        raise ValueError(f"missing capture {i}")
print("7 native submissions and saved titles, 14 progress and tooltip pairs, 14 captures")
print("Chapter SHA-256", hashlib.sha256(chapter).hexdigest())
