"""Check client observations, server throughput, heap samples and retirement after the two-player trial."""
import hashlib
import json
from pathlib import Path
import re
import statistics
import sys

root = Path(sys.argv[1])
server = (root / "server.log").read_text()
for jar in sorted((root / "mods").glob("*.jar")):
    print(hashlib.sha256(jar.read_bytes()).hexdigest(), jar.name)
for name in ("WeftA", "WeftB"):
    reports = re.findall(r"SOAK_CLIENT (Weft[AB]) ticks=(\d+) progress=(\d+)", (root / (name + ".log")).read_text())
    assert reports and all(r[0] == name for r in reports)
    values = [int(r[2]) for r in reports]
    assert values == sorted(values) and values[-1] > 0
    print(name, "client progress", values)
samples = json.loads(re.search(r"tickNs=(\[.*?\])", server).group(1))
ticks = sorted(n / 1e6 for n in samples)
assert len(ticks) >= 1200 and len(ticks) % 600 == 0 and min(ticks) > 0
print("ticks",len(ticks),"median_ms", statistics.median(ticks),"p95_ms", ticks[len(ticks)*95//100],
      "p99_ms", ticks[len(ticks)*99//100], "max_ms", max(ticks), "over50", sum(x > 50 for x in ticks))
print("slowest samples (index from one, ms)", sorted(enumerate((v/1e6 for v in samples),1),key=lambda p:-p[1])[:10])
for line in server.splitlines():
    if ("SOAK " in line or "PACKBENCH " in line) and "tickNs=" not in line:
        print(line.rstrip())
heaps = [int(h) for h in re.findall(r"SOAK tick=\d+ heap=(\d+) subs=16", server)]
assert len(heaps) == len(ticks) // 600
print("post-GC bytes, last minus first", heaps[-1] - heaps[0], "range", max(heaps) - min(heaps))
assert f"SOAK transported={len(ticks) // 50} " in server
assert "connections=2" in server and "PACKBENCH PASS teams=2 idle=0 forced=0 loaded=false" in server
