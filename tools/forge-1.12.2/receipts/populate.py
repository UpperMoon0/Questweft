"""Copy a stopped quest world and expand its one settled operation to N valid receipt pairs."""
from pathlib import Path
import os
import shutil
import sys
import uuid
import zlib

base = Path(sys.argv[1]).resolve()
seed = base / "seed"
if "REPEAT_PASS phase=1" not in (seed / "seed.log").read_text():
    raise ValueError("Seed incomplete")
if os.statvfs(base).f_favail < 250000 or shutil.disk_usage(base).free < 2 * 1024**3:
    raise OSError("Insufficient free space for 220,000 records")
for n in [10000, 100000]:
    trial = base / str(n)
    trial.mkdir()
    for folder in ["world", "config", "mods"]:
        shutil.copytree(seed / folder, trial / folder)
    for name in ["server.properties", "eula.txt", "repairs", "disposable-diagnostics"]:
        shutil.copyfile(seed / name, trial / name)
    (trial / "benchmark").touch()
    for path in [*seed.glob("*.jar"), seed / "libraries"]:
        (trial / path.name).symlink_to(path)
    folder = trial / "world/questweft/hand-ins"
    template, = folder.glob("*.receipt")
    key = template.stem.encode()
    records = {ext: template.with_suffix(ext).read_bytes() for ext in [".receipt", ".guard"]}
    for raw in records.values():
        assert raw.count(key) == 1 and zlib.crc32(raw[:-8]) == int.from_bytes(raw[-8:], "big")
    for i in range(1, n):
        token = str(uuid.UUID(int=(0x7112 << 112) + i, version=4))
        for ext, raw in records.items():
            body = raw[:-8].replace(key, token.encode())
            with (folder / (token + ext)).open("xb") as f:
                f.write(body + zlib.crc32(body).to_bytes(8, "big"))
    assert len(os.listdir(folder)) == 2 * n
    print(n, "receipt and guard pairs", flush=True)
