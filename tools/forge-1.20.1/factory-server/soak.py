"""Extended combined factory run on a private stopped seed or audit its stored samples."""
import csv
import gzip
import json
import os
from pathlib import Path
import re
import shutil
import subprocess
import sys


def check(condition, message):
    if not condition:
        raise ValueError(message)


def run(seed, root, core, *adapters):
    from run import copy, JVM, manifest, ARGS
    check(os.environ.get("LOOPBACK_EULA") == "true", "Accept the EULA for a disposable copy first")
    settings = (seed / "server.properties").read_text().splitlines()
    check("server-ip=127.0.0.1" in settings and "online-mode=false" in settings, "Expected loopback seed")
    check(not root.exists() and (seed / "world/level.dat").exists(), "Supply a stopped seed and a new directory")
    root.mkdir()
    server = root / "server"
    copy(seed, server)
    fixture = Path(__file__).resolve().parent / "build/libs/weftfixture-0.0.1.jar"
    shutil.copyfile(fixture, server / "mods/weftfixture.jar")
    shutil.copyfile(core, server / "mods/questweft-forge-1.20.1-0.0.1.jar")
    for adapter in adapters:
        dest = server / "mods" / adapter.name
        check(adapter.name.startswith("questweft-") and dest.is_file(), "Unknown replacement jar")
        shutil.copyfile(adapter, dest)
    (server / "disposable-load").touch()
    out = root / "results"
    out.mkdir()
    (out / "mods.sha256").write_text(manifest(server / "mods"))
    args = [*JVM, "-Dweft.soak=true", "-Dweft.teams=2", "-Dweft.storage=both", "@" + ARGS, "nogui"]
    if os.environ.get("WEFT_TRAFFIC") == "true":
        args.insert(1, "-Dweft.traffic=true")
    with (root / "server.log").open("w") as stream:
        subprocess.run(args, cwd=server, stdout=stream, stderr=subprocess.STDOUT, check=True, timeout=1500)
    log = (root / "server.log").read_text(errors="replace").splitlines()
    traffic = [s for s in log if s.startswith("WEFT_TRAFFIC ")]
    if traffic:
        (out / "traffic.txt.gz").write_bytes(gzip.compress(("\n".join(traffic) + "\n").encode(), mtime=0))
        log = [s for s in log if not s.startswith("WEFT_TRAFFIC ")]
    if os.environ.get("WEFT_TRAFFIC") == "true":
        check(traffic, "No traffic trace")
    (out / "server.txt").write_text("\n".join(s for s in log if s.startswith(("QUESTWEFT_STORAGE", "WEFT_"))) + "\n")
    for name in ("trace", "samples", "packets"):
        (out / (name + ".csv.gz")).write_bytes(gzip.compress((server / (name + ".csv")).read_bytes(), mtime=0))
    return out


def audit_traffic(lines):
    samples = {}
    last, moved = 0, (0, 0)
    for line in lines:
        marker, t, issued, ae, rs, left, right = line.split()
        t, issued, ae, rs, left, right = map(int, (t, issued, ae, rs, left, right))
        check(marker == "WEFT_TRAFFIC" and 0 <= t < 6000 and t not in samples, "Bad traffic row")
        check(issued == last + int(t % 30 == 0 and t < 5820), f"Unexpected injection at {t}")
        check(ae + left == 64 and rs + right == 81 and min(ae, rs, left, right) >= 0, f"Loss at {t}")
        current = (issued - ae, issued - rs)
        check(all(a >= b for a, b in zip(current, moved)), f"Unexpected export reversal at {t}")
        samples[t] = (ae, rs, *current)
        last, moved = issued, current
    check(samples and list(samples) == list(range(min(samples), 6000)), "Missing tick")
    check(last > 150 and moved == (last, last), "Did not drain")
    for t in range(330, 6000, 1200):
        ae, rs, x, y = samples[t]
        check(min(ae, rs) > 0, f"No queued transfers at reload {t}")
        before = samples[max(t - 150, min(samples))][2:]
        after = samples[t + 150][2:]
        check(before[0] < x < after[0] and before[1] < y < after[1], f"Export stalled near {t}")
        print("reload", t, "queued", ae, rs, "delivered before/at/after", before, (x, y), after)
    print("Conserved", len(samples), "traffic samples and", last, "actual exports per grid")


def audit(out):
    def rows(name):
        with gzip.open(out / (name + ".csv.gz"), "rt") as f:
            return list(csv.DictReader(f))
    ticks, trace, packets = map(rows, ("samples", "trace", "packets"))
    if (out / "traffic.txt.gz").exists():
        with gzip.open(out / "traffic.txt.gz", "rt") as stream:
            audit_traffic(stream)
        check([int(r["tick"]) - 51 for r in ticks if r["phase"] == "reload"]
              == list(range(330, 6000, 1200)), "Traffic and reload ticks diverged")
    check(len(ticks) == len(trace) == 6060, "Incomplete sample")
    check(sum(int(r["packets"]) for r in ticks) == len(packets), "Packet count")
    for i, (r, t) in enumerate(zip(ticks, trace), 1):
        check(int(r["tick"]) == i == int(t["sample"]), "Sample mismatch")
        check(t["gravel"] == t["owner_mill"] and t["iron"] == t["owner_factory"] and int(t["rival"]) == 0,
              f"Attribution {i}")
        if r["phase"] == "cooldown":
            check(all(int(r[k]) == 0 for k in ("loaded_chunks", "forced_chunks", "subscriptions", "retained", "polls")),
                  "Retained after unload")
        if r["phase"] == "steady":
            check(int(r["subscriptions"]) == 32, "Inactive subscription")
            check(int(r["polls"]) == 6 and int(r["forced_chunks"]) == int(r["loaded_chunks"]) == 1,
                  "Unexpected sample or ticket count")
    expected = []
    for task, key in (("752003", "gravel"), ("752004", "iron")):
        previous = 0
        for t in trace:
            current = int(t[key])
            expected.extend((int(t["sample"]), task, i) for i in range(previous + 1, current + 1))
            previous = current
    actual = []
    for r in packets:
        if r["packet"] == "ftbquests:update_task_progress":
            check(r["player"] == "WeftA", "Progress leaked")
            actual.append((int(r["tick"]), r["task"], int(r["progress"])))
    check(sorted(actual) == sorted(expected) and len(actual) > 0, "Missing or duplicate progress")
    print("Progress packets", len(actual))
    log = (out / "server.txt").read_text()
    check("WEFT_LOAD_COMPLETE 2" in log and "QUESTWEFT_STORAGE before " in log, "Incomplete server run")
    final = json.loads(re.findall(r"QUESTWEFT_STORAGE finish (.*)", log)[-1])
    check([final[k] for k in ("aeDelivered", "rsDelivered", "aeCredit", "rsCredit", "rival")] == [64, 81, 1, 1, 0],
          "Storage conservation")
    print("Final storage", final)
    print("Peak gravel and iron", *(max(int(r[key]) for r in trace) for key in ("gravel", "iron")))
    print("Packets", len(packets), "bytes", sum(int(r["bytes"]) for r in packets))
    print("Heap after GC", [r["heap_after_gc_bytes"] for r in ticks if r["heap_after_gc_bytes"]])
    for phase in ("steady", "save", "reload", "cooldown"):
        times = sorted(int(r["elapsed_ns"]) for r in ticks if r["phase"] == phase)
        n = len(times)
        check(n == {"steady": 5990, "save": 5, "reload": 5, "cooldown": 10}[phase], phase)
        print(phase, n, "p50 p95 p99 max ms", *(round(times[n*p//100] / 1e6, 3) for p in (50, 95, 99)),
              round(times[-1] / 1e6, 3), "over50ms", sum(t > 50000000 for t in times))


if __name__ == "__main__":
    paths = [Path(arg).resolve() for arg in sys.argv[1:]]
    audit(paths[0] if len(paths) == 1 else run(*paths))
