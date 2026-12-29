"""Submit native FTB creation packets or restart a disposable copy as another player."""
import argparse
import json
import os
import shutil
from pathlib import Path
import subprocess
import tempfile
import time

parser = argparse.ArgumentParser()
parser.add_argument("--restart", type=Path, help="completed author run directory")
args = parser.parse_args()
if os.environ.get("LOOPBACK_EULA") != "true":
    raise SystemExit("Set LOOPBACK_EULA=true only after accepting the Minecraft EULA.")
base = Path(__file__).resolve().parents[3] / "forge-1.20.1/build/loopback"
root = Path(tempfile.mkdtemp(prefix="observer-" if args.restart else "author-", dir=base))
print(root, flush=True)
children = {}
if args.restart:
    previous = args.restart.resolve()
    if previous.parent != base or not previous.name.startswith("author-") or not (previous / "passed").exists():
        raise RuntimeError("Expected completed author run")
    shutil.copytree(previous / "server", root / "server")
    shutil.copyfile(previous / "synced", root / "synced")


def start(name):
    task = "runClient" if name == "client" else "runGameTestServer"
    launch = json.loads((base / (task + ".json")).read_text())
    command = ["java", "-XX:ActiveProcessorCount=2", "-XX:TieredStopAtLevel=1", "-Xmx2800m",
               "-Dquestweft.loopbackDir=" + str(root),
               *launch["args"]]
    env = {**os.environ, **launch["env"]}
    env["QUESTWEFT_EDITOR_PACK"] = "1"
    env.pop("QUESTWEFT_DRAFT", None)
    for key in ("JAVA_TOOL_OPTIONS", "_JAVA_OPTIONS"):
        env.pop(key, None)
    directory = root / name
    directory.mkdir(exist_ok=bool(args.restart))
    if name == "server" and not args.restart:
        (directory / "server.properties").write_text(
            "level-type=minecraft:flat\ngenerate-structures=false\nserver-ip=127.0.0.1\nonline-mode=false\n")
        (directory / "eula.txt").write_text("eula=true\n")
    if name == "client":
        assets = directory / "assets"
        assets.mkdir()
        command[command.index("--assetsDir") + 1] = str(assets)
        (directory / "config").mkdir()
        (directory / "config/fml.toml").write_text("earlyWindowControl = false\n")
        for key in ("--username", "--width", "--height", "--uuid"):
            if key in command:
                at = command.index(key)
                del command[at:at + 2]
        command += ["--username", "WeftB" if args.restart else "WeftA", "--width", "960", "--height", "540",
                    "--quickPlayMultiplayer", "127.0.0.1:25674"]
        (directory / "options.txt").write_text(
            "guiScale:2\ntutorialStep:none\njoinedFirstServer:true\nonboardAccessibility:false\nsoundCategory_master:0.0\nrenderDistance:3\nsimulationDistance:5\nmaxFps:15\n")
    with (root / (name + ".log")).open("w") as stream:
        children[name] = subprocess.Popen(command, cwd=directory, env=env, stdout=stream, stderr=subprocess.STDOUT)


def wait_for(marker):
    deadline = time.monotonic() + 900
    while time.monotonic() < deadline:
        if marker in (root / "server.log").read_text(errors="replace"):
            print(marker, flush=True)
            return
        for name, process in children.items():
            if process.poll() is not None:
                raise RuntimeError(f"{name} exited before {marker}, check {root}")
        time.sleep(2)
    raise TimeoutError(marker)


try:
    start("server")
    prefix = "OBSERVER" if args.restart else "AUTHOR"
    wait_for(prefix + "_READY")
    start("client")
    wait_for(prefix + "_PASS")
    if children["server"].wait(timeout=300) != 0:
        raise RuntimeError("GameTest failed")
    if len((root / "synced").read_text().splitlines()) != 7:
        raise RuntimeError("Expected seven synchronized titles")
    (root / "passed").touch()
finally:
    for process in children.values():
        if process.poll() is None:
            process.terminate()
            try:
                process.wait(timeout=20)
            except subprocess.TimeoutExpired:
                process.kill()
                process.wait()
