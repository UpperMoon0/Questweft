"""Check every top-level Questweft task setting written to tag against the migration table."""
from pathlib import Path
import re

from catalog import TARGETS

root = Path(__file__).resolve().parents[1]
guide = (root / "docs/migration.md").read_text().split("## Field checklist")[1].split("\n## ")[0]
documented = {key for row in guide.splitlines() if row.startswith("| `")
              for key in re.findall(r"`([a-z_]+)`", row.split("|")[1])}
all_fields = set()
for target in TARGETS:
    package = root / target / "src/main/java/dev/nstut/questweft"
    fields = set()
    for owner in ("Selection", "MeasurementTask", "ProcessingTask", "CompoundTask"):
        source = (package / (owner + ".java")).read_text()
        keys = re.findall(r'\btag\.(?:put|set|add)[a-zA-Z]*\("([a-z_]+)"', source)
        if not keys:
            raise ValueError(f"{target} {owner} has no recognized task fields")
        fields.update(keys)
    expected = documented - {"type", "id", "uid"}
    if target != "forge-1.12.2":
        expected.discard("interval")
    if target != "forge-1.16.5":
        expected.discard("renew")
    if fields != expected:
        raise ValueError(f"{target} check documented fields {sorted(fields ^ expected)}")
    all_fields.update(fields)
    print(target, len(fields), "task settings")
if all_fields != documented - {"type", "id", "uid"}:
    raise ValueError("Check the port-specific settings in the migration table")
