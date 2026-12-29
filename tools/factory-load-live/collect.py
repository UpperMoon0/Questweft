"""Export measured data and check live factory runs with the shared comparator."""
from collections import Counter
import csv
import hashlib
import json
import re
import shutil
import subprocess
import sys
import uuid
from pathlib import Path

here = Path(__file__).resolve().parent
sys.path.insert(0, str(here.parent))
sys.dont_write_bytecode = True
from factory_compare import require
from audit import audit

def manifest(path):
    return "".join(f"{hashlib.sha256(p.read_bytes()).hexdigest()}  {p.relative_to(path)}\n"
                   for p in sorted(path.rglob("*")) if p.is_file())

def digest(text):
    return hashlib.sha256(text.encode()).hexdigest()

def profile(run, out, name):
    samples = list(csv.DictReader((run / "samples.csv").open()))
    trace = list(csv.DictReader((run / "trace.csv").open()))
    require(len(samples) == len(trace) == 500, f"{name}: unexpected sample count")
    jvm = ["java", "-Xmx256m", "-XX:ActiveProcessorCount=1", "-cp", str(out.parent / "analysis"), "Samples"]
    events = subprocess.check_output([*jvm, str(run / "profile.jfr")], text=True)
    events = [line.split("\t", 2) for line in events.splitlines()]
    annotations = []
    for phase in ("steady", "save", "reload"):
        worst = max((s for s in samples if s["phase"] == phase), key=lambda s: int(s["elapsed_ns"]))
        for s, row in zip(samples, trace):
            require(s["tick"] == row["sample"], f"{name}: trace row mismatch")
            elapsed = int(s["elapsed_ns"])
            if s["phase"] != phase or (s != worst and elapsed <= 50000000):
                continue
            start = int(row["epoch_ms"])
            matches = [(int(stamp) - start, int(ns), frame) for stamp, ns, frame in events
                       if int(stamp) < start + elapsed / 1e6 + 1 and int(stamp) + int(ns) / 1e6 >= start]
            # Omit runtime-specific synthetic class addresses, rank event samples by top frame.
            frames = Counter(re.sub(r"0x[0-9a-fA-F]+", "<class>", frame.split(" > ")[0])
                             for _, _, frame in matches if frame != "GC")
            pauses = [ns for _, ns, frame in matches if frame == "GC"]
            annotations.append(dict(phase=phase, sample=int(s["tick"]), elapsed_ns=elapsed,
                                    io_ns=int(row["io_ns"]), gc_overlap_ns=pauses,
                                    server_samples=sum(frames.values()), top_frames=frames.most_common(5)))
    (out / "traces" / (name + ".json")).write_text(json.dumps(annotations, indent=2) + "\n")

def main(root, out, revisions):
    controls = json.loads(revisions.read_text())
    deps = manifest(root / "seed/mods")
    controls["script_sha256"] = hashlib.sha256((here / "FactoryLoad.java").read_bytes()).hexdigest()
    controls["offline_players"] = {
        name: str(uuid.UUID(bytes=hashlib.md5(("OfflinePlayer:" + name).encode(), usedforsecurity=False).digest(), version=3))
        for name in ("WeftA", "WeftB")
    }
    controls["dependencies"] = digest(deps)
    controls["world_sha256"] = digest(manifest(root / "seed/world"))
    out.mkdir()
    (out / "traces").mkdir()
    (out / "mods.sha256").write_text(deps)
    analysis = out.parent / "analysis"
    analysis.mkdir(exist_ok=True)
    subprocess.run(["javac", "-proc:none", "-d", str(analysis), str(here / "Samples.java")], check=True)
    for repeat in (1, 2):
        for mode in ("off", "one", "overlap"):
            name = f"{mode}-{repeat}"
            run = root / name
            text = (run / "console.log").read_text()
            teams = ["off", "one", "overlap"].index(mode)
            require(f"WEFT_LOAD_COMPLETE {teams}" in text and manifest(run / "mods") == deps,
                    f"{name}: incomplete run or changed dependencies")
            gravel, iron, x, y, rival = map(int, re.search(r"WEFT_TOTAL (\d+) (\d+) (\d+) (\d+) (\d+)", text).groups())
            expected = {"WeftA": gravel + iron} if teams else {}
            credited = {"WeftA": x + y} if teams else {}
            if teams == 2:
                expected["WeftB"] = 0
                credited["WeftB"] = rival
            require(not rival and (teams or not x + y), f"{name}: unexpected credit")
            require((gravel, iron) == (1, 4), f"{name}: output changed")
            require(not teams or (x, y) == (gravel, iron), f"{name}: wrong machine credit")
            rows = list(csv.DictReader((run / "samples.csv").open()))
            trace = list(csv.DictReader((run / "trace.csv").open()))
            require(all(int(s["elapsed_ns"]) > 0 and int(t["vanilla_ns"]) > 0 for s, t in zip(rows, trace)),
                    f"{name}: missing elapsed time")
            require(all(int(row["polls"]) == (0, 4, 6)[teams] for row in rows
                        if row["phase"] not in ("baseline", "cooldown")), f"{name}: incorrect probe count")
            meta = dict(mode=mode, repeat=repeat, overlapping_targets=2 if teams == 2 else 0,
                        expected=expected, credited=credited, controls=controls,
                        loading_ticks=int(re.search(r"WEFT_CHUNK_READY (\d+)", text).group(1)),
                        jfr_sha256=hashlib.sha256((run / "profile.jfr").read_bytes()).hexdigest())
            (out / (name + ".json")).write_text(json.dumps(meta, indent=2) + "\n")
            shutil.copyfile(run / "samples.csv", out / (name + ".csv"))
            shutil.copyfile(run / "trace.csv", out / "traces" / (name + ".csv"))
            profile(run, out, name)
    report = audit(out)
    for run in report["runs"]:
        run["file"] = Path(run["file"]).name
    (out / "summary.json").write_text(json.dumps(report, indent=2) + "\n")

if __name__ == "__main__":
    main(*map(Path, sys.argv[1:]))
