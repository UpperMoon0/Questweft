"""Read complete original, divergent and restored world trees without Minecraft."""
import hashlib
from pathlib import Path
from runpy import run_path
import sys

shared = run_path(str(Path(__file__).with_name("audit.py")))
root = Path(sys.argv[1])
extra = shared["uid"]("after-backup")
expected = {shared["lost"]: "VOID", shared["paid"]: "SETTLED"}
ledger = shared["history"]
manifest = (root / "backup.sha256").read_text().splitlines()
for entry in manifest:
    digest, filename = entry.split("  ", 1)
    assert hashlib.sha256((root / "backup" / filename).read_bytes()).hexdigest() == digest
for action in ["backup", "diverge", "restore"]:
    path = root / action
    world = path / "world"
    region = world / "region"
    if not region.is_dir():
        region = world / "dimensions/minecraft/overworld/region"
    different = action == "diverge"
    count = shared["stock"](region)
    assert count == (6 if different else 7)
    shared["progress"](world, 8-count)
    rows = (path / "provider.log").read_text().splitlines()
    assert rows == (ledger + [extra+" removed 6"] if different else ledger)
    directory = world / "questweft/hand-ins"
    receipts = dict(expected)
    if different:
        receipts[extra] = "CREDITED"
    for suffix in ["receipt", "guard"]:
        files = list(directory.glob("*." + suffix))
        current = {p.stem: shared["provider"](p, int(p.stem == extra)) for p in files}
        assert current == (receipts if suffix == "receipt" else dict.fromkeys(receipts, "PENDING"))
        for p in files:
            if p.stem in expected:
                assert p.read_bytes() == (root / "backup/world/questweft/hand-ins" / p.name).read_bytes()
    print(f"DISK {action} bread={count} progress={8-count} ledger={len(rows)} receipts={receipts}")
