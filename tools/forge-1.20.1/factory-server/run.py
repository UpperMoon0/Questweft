"""Run #12 or #15 against fresh copies of a stopped, disposable Forge 47.4.21 seed."""
import argparse
import hashlib
import json
import os
from pathlib import Path
import re
import shutil
import subprocess
import sys
import uuid

HERE = Path(__file__).resolve().parent
TOOLS = HERE.parents[1]
sys.dont_write_bytecode = True
sys.path[:0] = [str(TOOLS), str(TOOLS / "factory-load-live")]
import factory_restart as restart
from factory_compare import require
from collect import digest, manifest, profile
from audit_load import audit

ARGS = "libraries/net/minecraftforge/forge/1.20.1-47.4.21/unix_args.txt"
JVM = ["java", "-XX:ActiveProcessorCount=2", "-XX:TieredStopAtLevel=1", "-Xmx3G"]


def runtime():
    lines = subprocess.check_output(["java", "-version"], stderr=subprocess.STDOUT, text=True).splitlines()
    return next(line for line in lines if 'version "' in line)


def copy(seed, directory):
    directory.mkdir()
    for name in ("world", "config", "defaultconfigs", "mods", "libraries"):
        if (seed / name).exists():
            shutil.copytree(seed / name, directory / name)
    for name in ("server.properties", "eula.txt"):
        shutil.copyfile(seed / name, directory / name)


def restarts(seed, out, mode):
    os.environ["JAVA_TOOL_OPTIONS"] = os.environ.get("JAVA_TOOL_OPTIONS", "") + f" -Dweft.storage={mode}"
    command = [*JVM, "@" + ARGS, "nogui"]
    report = dict(minecraft="1.20.1", loader="Forge 47.4.21", java=runtime(),
                  command=command, mode=mode, runs={}, sha256={})
    for item in [seed / "world/level.dat", *sorted(seed.glob("mods/*.jar"))]:
        with item.open("rb") as file:
            report["sha256"][str(item.relative_to(seed))] = hashlib.file_digest(file, "sha256").hexdigest()
    records = {}
    for path in restart.MODES:
        directory = out / path
        copy(seed, directory)
        (directory / "disposable-restart").touch()
        segments = report["runs"][path] = []
        records[path] = {}
        phases = [["before", "resume", "finish"]] if path == "control" else [["before"], ["resume", "finish"]]
        for group in phases:
            print(path, group, flush=True)
            entry = restart.segment(directory, command, 25675, group, path == "forced" and group == ["before"], False, 600)
            if group == ["before"]:
                owner = directory / "world/ftbquests/00000000-0000-02ef-0000-000000000001.snbt"
                if owner.exists():
                    shutil.copyfile(owner, directory / "before-owner.snbt")
            segments.append(entry)
            records[path].update(entry["snapshots"])
            (out / "results.json").write_text(json.dumps(report, indent=2) + "\n")
    restart.verify(records)
    if mode in ("rs", "both"):
        for path, snapshots in records.items():
            before = snapshots["before"]["storage"]
            resume = snapshots["resume"]["storage"]
            require(before["rsOrder"] and before["rsOrder"] == resume["rsOrder"],
                    f"{path}: active Refined Storage order UUID changed")
    if mode == "both":
        for path, snapshots in records.items():
            for phase, snapshot in snapshots.items():
                row = snapshot["storage"]
                delivered = row["aeDelivered"], row["rsDelivered"]
                require(delivered == ((64, 81) if phase == "finish" else (0, 0)),
                        f"{path}/{phase}: wrong shared barrel delivery")
    print("Snapshot assertions passed")


def load(seed, out, controls_path):
    controls = json.loads(controls_path.read_text())
    deps = manifest(seed / "mods")
    command = [*JVM, "-Xms1024m", "-XX:StartFlightRecording=filename=profile.jfr,settings=profile,dumponexit=true",
               "-Dweft.teams={teams}", "@" + ARGS, "nogui"]
    controls["offline_players"] = {
        name: str(uuid.UUID(bytes=hashlib.md5(("OfflinePlayer:" + name).encode(), usedforsecurity=False).digest(), version=3))
        for name in ("WeftA", "WeftB")
    }
    controls.update(minecraft="1.20.1", loader="Forge 47.4.21", java=runtime(),
                    dependencies=digest(deps), world_sha256=digest(manifest(seed / "world")),
                    activity="Two deterministic ServerPlayers alternate held items every 20 ticks. Embedded Netty PLAY channels capture serialized clientbound packets. No external clients.",
                    chunk_plan="Force [100,100], await entity ticking, warm up 40 ticks, produce for 440, release for 160, sample 10 idle ticks.",
                    jvm=" ".join(command))
    results = out / "results"
    (results / "traces").mkdir(parents=True)
    (results / "mods.sha256").write_text(deps)
    scripts = TOOLS / "factory-load-live"
    (out / "analysis").mkdir()
    subprocess.run(["javac", "-proc:none", "-d", str(out / "analysis"), str(scripts / "Samples.java")], check=True)
    for repeat, order in enumerate(((1, 2, 0), (2, 0, 1)), 1):
        for teams in order:
            mode = ("off", "one", "overlap")[teams]
            name = f"{mode}-{repeat}"
            print(name, flush=True)
            run = out / name
            copy(seed, run)
            (run / "disposable-load").touch()
            log = run / "console.log"
            with log.open("x") as console:
                subprocess.run([arg.format(teams=teams) for arg in command], cwd=run, stdout=console,
                               stderr=subprocess.STDOUT, check=True, timeout=720)
            text = log.read_text()
            require(f"WEFT_LOAD_COMPLETE {teams}" in text and manifest(run / "mods") == deps, f"{name}: incomplete run")
            gravel, iron, x, y, rival = map(int, re.search(r"WEFT_TOTAL (\d+) (\d+) (\d+) (\d+) (\d+)", text).groups())
            expected = {"WeftA": gravel + iron} if teams else {}
            credited = {"WeftA": x + y} if teams else {}
            if teams == 2:
                expected["WeftB"] = 0
                credited["WeftB"] = rival
            with (run / "profile.jfr").open("rb") as file:
                jfr = hashlib.file_digest(file, "sha256").hexdigest()
            meta = dict(mode=mode, repeat=repeat, overlapping_targets=2 if teams == 2 else 0, controls=controls,
                        expected=expected, credited=credited, jfr_sha256=jfr,
                        loading_ticks=int(re.search(r"WEFT_CHUNK_READY (\d+)", text).group(1)))
            (results / (name + ".json")).write_text(json.dumps(meta, indent=2) + "\n")
            shutil.copyfile(run / "samples.csv", results / (name + ".csv"))
            shutil.copyfile(run / "trace.csv", results / "traces" / (name + ".csv"))
            shutil.copyfile(run / "packets.csv", results / "traces" / (name + "-packets.csv"))
            profile(run, results, name)
    report = audit(results)
    for run in report["runs"]:
        run["file"] = Path(run["file"]).name
    (results / "summary.json").write_text(json.dumps(report, indent=2) + "\n")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("seed", type=Path)
    parser.add_argument("out", type=Path)
    group = parser.add_mutually_exclusive_group(required=True)
    group.add_argument("--storage", choices=("off", "ae2", "rs", "both"))
    group.add_argument("--load-controls", type=Path)
    args = parser.parse_args()
    seed, out = args.seed.resolve(), args.out.resolve()
    require(seed != out and seed not in out.parents, "output inside seed")
    require((seed / ARGS).is_file() and (seed / "world/level.dat").is_file(), "missing Forge server or level")
    require(not any(p.is_symlink() for p in seed.rglob("*")), "use a self-contained seed")
    require((seed / "eula.txt").read_text().strip() == "eula=true", "missing EULA acceptance")
    settings = (seed / "server.properties").read_text().splitlines()
    for setting in ("server-ip=127.0.0.1", "server-port=25675", "online-mode=false", "enable-query=false",
                    "enable-rcon=false", "level-name=world"):
        require([s for s in settings if s.startswith(setting.split("=")[0] + "=")] == [setting], f"require {setting}")
    out.mkdir(parents=True)
    if args.storage:
        restarts(seed, out, args.storage)
    else:
        load(seed, out, args.load_controls)


if __name__ == "__main__":
    main()
