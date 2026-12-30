"""Compare both assembled NeoForge chapters with their recorded server imports."""
from pathlib import Path
import re
import runpy

from catalog import ROOT, MODULES, catalog

tools = Path(__file__).resolve().parent
assemble = runpy.run_path(str(tools / "workshop-1.21.1/import_adapters.py"))["generate"]
reader = runpy.run_path(str(tools / "check-chapters.py"))
require = reader["require"]
for version in ("1.21.1", "26.1.2"):
    target = "neoforge-" + version
    chapter, = (tools / ("workshop-" + version) / "adapters").glob("adapter_workshop.*")
    require(chapter.read_text() == assemble(ROOT, version), f"stale adapter chapter {chapter}")
    evidence = tools.parent / "docs/evidence" / version / "review"
    log = (evidence / "import.txt").read_text()
    rows = re.findall(r"^IMPORT ([0-9A-F]{16})\s+(\S+) max=(\d+)$", log, re.M)
    tasks = [t for q in reader["read"](chapter)["quests"] for t in q["tasks"]]
    require(len(rows) == len(tasks) > 0 and f"IMPORT_PASS count={len(tasks)}" in log.splitlines(), version)
    require(len({row[0] for row in rows}) == len(rows), "duplicate task in import record")
    require(sorted((t["id"], t["type"]) for t in tasks) == sorted((i, k) for i, k, _ in rows),
            f"{version} task ID or type differs from server import")
    manifest = (evidence / "import.sha256").read_text()
    names = set()
    for module in MODULES:
        labels = catalog(module, target)
        if labels:
            names.update(labels)
            artifact = module.lower().replace("-", "_") + "-" + target + "-0.0.1.jar"
            require(re.search(r"^[a-f0-9]{64}  mods/" + re.escape(artifact) + "$", manifest, re.M), artifact)
    require(all(t["type"] in names for t in tasks), "unavailable task")
    print(version, len(tasks), "task IDs and types match the recorded import")
