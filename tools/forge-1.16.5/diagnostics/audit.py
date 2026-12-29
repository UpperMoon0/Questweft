"""Check the integrated diagnostics run, including the native tooltip strings and GUI captures."""
import hashlib
import re
import struct
import sys
import uuid
from pathlib import Path

profile = Path(sys.argv[1])
game = profile / "build" / "run-client"
log = (game / "logs" / "latest.log").read_text()
expected = ["Complete the earlier", "Missing target", "Current 0 items", "Current 5 items",
            "Access blocked", "Current 5 items", "Target unloaded", "Current 12 items",
            "Current 2 items", "Current 12 items", "Network unavailable", "Current 1",
            "Structure unavailable", "Current 1"]
identity = uuid.UUID(bytes=hashlib.md5(b"OfflinePlayer:Dev").digest(), version=3)
assert f"DIAG_LOGIN uuid={identity}" in log
assert "DIAG_PASS" in log
assert len(re.findall("DIAG_CAPTURE ", log)) == len(expected)
for i, snippet in enumerate(expected):
    text = re.search(fr"DIAG_VIEW {i} (.*)", log).group(1)
    assert snippet in text, text
    if i in (1, 4, 6, 10, 12):
        assert "Current " not in text, text
    if i in (2, 3, 5, 7, 8, 9):
        assert "Target 10 items" in text, text
    if i == 8:
        assert 0 < int(re.search("Grace remaining (\\d+)", text).group(1)) < 100, text
    image = (game / "screenshots" / f"diagnostic-{i}.png").read_bytes()
    assert image.startswith(b"\x89PNG\r\n\x1a\n")
    width, height = struct.unpack(">II", image[16:24])
    checksum = hashlib.sha256(image).hexdigest()
    print(f"{i} {width}x{height} {checksum} {text}")
print(f"Verified {len(expected)} native tooltip snapshots for {identity}")
