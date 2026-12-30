"""Run the Forge pointer menu test on a new local server and client."""
import argparse
import json
import os
from pathlib import Path
import subprocess
import tempfile
import time

parser = argparse.ArgumentParser()
parser.add_argument("--width", type=int, choices=(960, 1280), default=960)
width = parser.parse_args().width
height = 540 if width == 960 else 800
if os.environ.get("LOOPBACK_EULA") != "true":
    raise SystemExit("Accept the Minecraft EULA before setting LOOPBACK_EULA=true.")
base = Path(__file__).resolve().parents[3] / "forge-1.20.1/build/loopback"
root = Path(tempfile.mkdtemp(prefix="menu-", dir=base))
print(root, flush=True)
children = []


def start(profile, task):
    folder = root / profile
    folder.mkdir()
    launch = json.loads((base / (task + ".json")).read_text())
    command = ["java", "-XX:ActiveProcessorCount=2", "-XX:TieredStopAtLevel=1", "-Xmx2400m",
               "-Dquestweft.loopbackDir=" + str(root), *launch["args"]]
    env = {**os.environ, **launch["env"]}
    for key in ("JAVA_TOOL_OPTIONS", "_JAVA_OPTIONS"):
        env.pop(key, None)
    if profile == "server":
        (folder / "server.properties").write_text(
            "level-type=minecraft:flat\ngenerate-structures=false\nserver-ip=127.0.0.1\nonline-mode=false\n")
        (folder / "eula.txt").write_text("eula=true\n")
    else:
        (folder / "assets").mkdir()
        command[command.index("--assetsDir") + 1] = str(folder / "assets")
        (folder / "config").mkdir()
        (folder / "config/fml.toml").write_text("earlyWindowControl = false\n")
        for key in ("--username", "--width", "--height", "--uuid"):
            if key in command:
                i = command.index(key)
                del command[i:i + 2]
        command += ["--username", "WeftMenu", "--width", str(width), "--height", str(height),
                    "--quickPlayMultiplayer", "127.0.0.1:25678"]
        (folder / "options.txt").write_text(
            "guiScale:2\ntutorialStep:none\njoinedFirstServer:true\nonboardAccessibility:false\n"
            "soundCategory_master:0.0\nrenderDistance:3\nsimulationDistance:5\nmaxFps:15\n")
    with (root / (profile + ".log")).open("w") as log:
        children.append(subprocess.Popen(command, cwd=folder, env=env, stdout=log, stderr=subprocess.STDOUT))


def wait_for(marker):
    until = time.monotonic() + 360
    while time.monotonic() < until:
        if marker in (root / "server.log").read_text(errors="replace"):
            return
        if any(p.poll() is not None for p in children):
            raise RuntimeError("Process exited before " + marker)
        time.sleep(1)
    raise TimeoutError(marker)


try:
    start("server", "runGameTestServer")
    wait_for("MENU_READY")
    start("client", "runClient")
    wait_for("MENU_PASS")
    if children[0].wait(timeout=180):
        raise RuntimeError("GameTest failed")
    for profile in ("server", "client"):
        for line in (root / (profile + ".log")).read_text(errors="replace").splitlines():
            if "MENU_" in line:
                print(line)
finally:
    for child in children:
        if child.poll() is None:
            child.terminate()
            try:
                child.wait(timeout=20)
            except subprocess.TimeoutExpired:
                child.kill()
                child.wait()
