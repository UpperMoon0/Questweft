from pathlib import Path
import json
import shutil
import sys
import uuid
import zlib

seed = Path(sys.argv[1])
target = Path(sys.argv[2])
assert "REPEAT_PASS phase=1" in (seed / "seed.log").read_text()
for folder in ["world", "config"]:
    shutil.copytree(seed / folder, target / folder)
(target / "ops.json").write_text(json.dumps([dict(uuid="7bbdb0b1-1967-335b-be5d-3c1a10fe3328", name="WeftA", level=2, bypassesPlayerLimit=False)]))
folder = target / "world/questweft/hand-ins"
template, = folder.glob("*.receipt")
records = {ext: template.with_suffix(ext).read_bytes() for ext in [".receipt", ".guard"]}
for i in range(1, 100000):
    token = str(uuid.UUID(int=(0x7112 << 112) + i, version=4))
    for ext, raw in records.items():
        body = raw[:-8].replace(template.stem.encode(), token.encode())
        if i <= 45:
            body = body.replace(b"SETTLED", b"PENDING").replace((0x751003).to_bytes(8, "big"), (0x760000 + i).to_bytes(8, "big"))
        with (folder / (token + ext)).open("xb") as f:
            f.write(body + zlib.crc32(body).to_bytes(8, "big"))
print("HISTORY_SEED settled=99955 pending=45")
