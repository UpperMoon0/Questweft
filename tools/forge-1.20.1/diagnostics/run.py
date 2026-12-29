"""Drive a fresh non-op client and the matching diagnostic GameTest on loopback."""
import argparse
import json
import os
from pathlib import Path
import subprocess
import tempfile
import time

parser = argparse.ArgumentParser()
parser.add_argument("--core", action="store_true", help="skip the Refined Storage and Mekanism transitions")
parser.add_argument("--proxy", action="store_true", help="change ownership of a linked proxy's backing only")
args = parser.parse_args()
if os.environ.get("LOOPBACK_EULA") != "true":
    raise SystemExit("Set LOOPBACK_EULA=true only after accepting the Minecraft EULA.")
base = Path(__file__).resolve().parents[3] / "forge-1.20.1/build/loopback"
root = Path(tempfile.mkdtemp(prefix="diagnostics-", dir=base))
print(root, flush=True)
children = {}


def start(name):
    task = "runClient" if name == "client" else "runGameTestServer"
    launch = json.loads((base / (task + ".json")).read_text())
    command = ["java", "-XX:ActiveProcessorCount=2", "-XX:TieredStopAtLevel=1", "-Xmx2800m",
               "-Dquestweft.loopbackDir=" + str(root), "-Dquestweft.diagnosticPack=" + str(not args.core).lower(),
               "-Dquestweft.diagnosticProxy=" + str(args.proxy).lower(), *launch["args"]]
    env = {**os.environ, **launch["env"]}
    if env.get("QUESTWEFT_DRAFT"):
        env["QUESTWEFT_DRAFT"] = str(Path(env["QUESTWEFT_DRAFT"]).resolve(strict=True))
    for key in ("JAVA_TOOL_OPTIONS", "_JAVA_OPTIONS"):
        env.pop(key, None)
    directory = root / name
    directory.mkdir()
    if name == "server":
        (directory / "server.properties").write_text(
            "level-type=minecraft:flat\ngenerate-structures=false\nserver-ip=127.0.0.1\nonline-mode=false\n")
        (directory / "eula.txt").write_text("eula=true\n")
    else:
        assets = directory / "assets"
        assets.mkdir()
        command[command.index("--assetsDir") + 1] = str(assets)
        (directory / "config").mkdir()
        (directory / "config/fml.toml").write_text("earlyWindowControl = false\n")
        for key in ("--username", "--width", "--height", "--uuid"):
            if key in command:
                at = command.index(key)
                del command[at:at + 2]
        command += ["--username", "WeftA", "--width", "960", "--height", "540",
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
    wait_for("DIAG_READY")
    start("client")
    wait_for("DIAG_PASS")
    if children["server"].wait(timeout=300) != 0:
        raise RuntimeError("GameTest failed")
    views = [line for line in (root / "client.log").read_text(errors="replace").splitlines() if "DIAG_VIEW " in line]
    count = 10 if args.core else 14
    if len(views) != count:
        raise RuntimeError(f"Expected {count} views, got {len(views)}")
    for index, line in enumerate(views):
        screenshot = root / "client/screenshots" / f"diagnostic-{index}.png"
        if f"DIAG_VIEW {index} " not in line or not screenshot.read_bytes().startswith(b"\x89PNG\r\n\x1a\n"):
            raise RuntimeError(f"Missing view {index}")
        print(line)
finally:
    for process in children.values():
        if process.poll() is None:
            process.terminate()
            try:
                process.wait(timeout=20)
            except subprocess.TimeoutExpired:
                process.kill()
                process.wait()
