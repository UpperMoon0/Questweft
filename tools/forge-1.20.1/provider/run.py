"""Exercise FTB saves across full, missing-RS and restored-RS Forge server launches."""
import hashlib
import json
import os
from pathlib import Path
import shutil
import subprocess
import sys
import tempfile

base = Path(__file__).resolve().parents[3] / "forge-1.20.1/build/loopback"
previous = Path(sys.argv[1]).resolve()
if previous.parent != base or not previous.name.startswith("author-") or not (previous / "passed").is_file():
    raise RuntimeError("Use a successful disposable author run")
root = Path(tempfile.mkdtemp(prefix="provider-", dir=base))
print(root, flush=True)
server = root / "server"
shutil.copytree(previous / "server", server)
chapter = server / "config/ftbquests/quests/chapters/factory_goals.snbt"
ledger = server / "world/ftbquests/825aeb94-1e3d-361c-9365-6e51a5ac3ebb.snbt"
original = chapter.read_bytes()
if original.count(b"questweft_refined_storage:") != 2:
    raise RuntimeError("Expected two RS goals")
launch = json.loads((base / "runGameTestServer.json").read_text())
env = {**os.environ, **launch["env"]}
env.pop("JAVA_TOOL_OPTIONS", None)
env.pop("_JAVA_OPTIONS", None)
for phase in ("seed", "absent", "restore"):
    args = launch["args"].copy()
    pos = args.index("-cp") + 1
    paths = args[pos].split(os.pathsep)
    rs = [p for p in paths if Path(p).name.startswith(("refined-storage-", "questweft-refined-storage-"))]
    if len(rs) != 2:
        raise RuntimeError("Unexpected Refined Storage classpath")
    if phase == "absent":
        args[pos] = os.pathsep.join(p for p in paths if p not in rs)
        print("Excluded", *(Path(p).name for p in rs))
    command = ["java", "-XX:ActiveProcessorCount=2", "-XX:TieredStopAtLevel=1", "-Xmx2800m",
               "-Dquestweft.provider=" + phase, *args]
    log = root / (phase + ".log")
    before = chapter.stat().st_mtime_ns
    with log.open("w") as stream:
        subprocess.run(command, cwd=server, env=env, stdout=stream, stderr=subprocess.STDOUT, timeout=900, check=True)
    lines = log.read_text(errors="replace").splitlines()
    for line in lines:
        if line.startswith("PROVIDER_") or "required tests passed" in line:
            print(line)
    dormant = 2 if phase == "absent" else 0
    if f"PROVIDER_SAVED {phase}" not in lines or f"PROVIDER_UNRELATED 5 dormant={dormant}" not in lines:
        raise RuntimeError("Missing provider assertions for " + phase)
    if chapter.stat().st_mtime_ns <= before:
        raise RuntimeError("Chapter was not rewritten")
    for path in (chapter, ledger):
        copy = root / (phase + "-" + path.name)
        shutil.copyfile(path, copy)
        print(hashlib.sha256(copy.read_bytes()).hexdigest(), copy.name)
    if phase == "seed":
        progress = ledger.read_bytes()
        if progress.count(b": 17L") != 2 or progress.count(b": 23L") != 5:
            raise RuntimeError("Missing seed progress")
    if chapter.read_bytes() != original or progress != ledger.read_bytes():
        raise RuntimeError("Chapter or team ledger changed on " + phase)
print("PROVIDER_PASS seven task definitions and team progress byte-identical after all three rewrites")
