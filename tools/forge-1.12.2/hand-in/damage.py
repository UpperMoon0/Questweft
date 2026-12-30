"""Keep the original in the disposable copy. Never touch another receipt or world."""
import hashlib
from pathlib import Path
import sys
import uuid

step, = sys.argv[1:]
if step not in {"damaged", "orphan"} or not Path("disposable-hand-in-world").is_file():
    raise ValueError("requires the dedicated fixture")
operation = uuid.UUID(bytes=hashlib.md5(("receipt-" + step).encode()).digest(), version=3)
file = Path("world/questweft/hand-ins") / f"{operation}.receipt"
backup = file.with_suffix(".original")
if backup.exists() or not file.with_suffix(".guard").is_file() or file.is_symlink():
    raise ValueError("expected one fresh protected receipt")
file.rename(backup)
if step == "damaged":
    data = backup.read_bytes()
    file.write_bytes(data[:-1] + bytes([data[-1] ^ 1]))
print(f"HAND_IN_FAULT {step} operation={operation}")
