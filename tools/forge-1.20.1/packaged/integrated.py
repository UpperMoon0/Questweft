"""Open one dedicated snapshot with a new offline packaged client on a private Xvfb display."""
import ctypes as c
import json
import os
from pathlib import Path
import shutil
import subprocess
import sys
import tempfile
import time

from prepare_client import client


def capture_and_quit():
    display = c.CDLL("libX11.so.6")
    display.XOpenDisplay.restype = c.c_void_p
    handle = c.c_void_p(display.XOpenDisplay(None))
    if not handle:
        raise RuntimeError("Missing test display")
    window = c.c_ulong()
    revert = c.c_int()
    display.XGetInputFocus(handle, c.byref(window), c.byref(revert))
    if window.value <= 1:
        raise RuntimeError("No game window")
    key = display.XKeysymToKeycode(handle, 0xffbf)  # F2
    xt = c.CDLL("libXtst.so.6")
    for state in (1, 0):
        xt.XTestFakeKeyEvent(handle, key, state, 0)
        display.XSync(handle, 0)
        time.sleep(.25)
    time.sleep(4)
    message = (c.c_long * 24)(33, 0, 1, handle.value, window.value,
        display.XInternAtom(handle, b"WM_PROTOCOLS", 0), 32, display.XInternAtom(handle, b"WM_DELETE_WINDOW", 0))
    display.XSendEvent(handle, window, 0, 0, message)
    display.XSync(handle, 0)
    display.XCloseDisplay(handle)


def run(source):
    if os.environ.get("QUESTWEFT_EULA") != "true":
        raise SystemExit("Accept the EULA first")
    out = Path(tempfile.mkdtemp(dir=client, prefix=source.name + "-"))
    print(out, flush=True)
    for d in ("mods", "config"):
        shutil.copytree(source / d, out / d)
    if (source / "kubejs").is_dir():
        shutil.copytree(source / "kubejs", out / "kubejs")
        shutil.copyfile("server.js", out / "kubejs/server_scripts/server.js")
    shutil.copytree(source / "world", out / "saves/world")
    (out / "assets").mkdir()
    (out / "config/fml.toml").write_text("earlyWindowControl = false\n")
    (out / "options.txt").write_text("guiScale:2\ntutorialStep:none\nonboardAccessibility:false\n"
        "soundCategory_master:0.0\nrenderDistance:3\nsimulationDistance:5\nmaxFps:15\n")
    cmd = ["java", "-XX:ActiveProcessorCount=1", "-XX:TieredStopAtLevel=1", "-Xmx2800m",
           *json.loads((client / "launch.json").read_text()), "--gameDir", str(out), "--assetsDir", str(out / "assets"),
           "--assetIndex", "5", "--version", "1.20.1-forge-47.4.21", "--username", "WeftA",
           "--uuid", "7bbdb0b11967335bbe5d3c1a10fe3328", "--accessToken", "0", "--userType", "legacy",
           "--width", "960", "--height", "540", "--quickPlaySingleplayer", "world"]
    env = {**os.environ, "LIBGL_ALWAYS_SOFTWARE": "1", "LP_NUM_THREADS": "1", "ALSOFT_DRIVERS": "null"}
    log = out / "console.log"
    with log.open("w") as stream:
        proc = subprocess.Popen(cmd, cwd=out, env=env, stdout=stream, stderr=subprocess.STDOUT)
        try:
            for _ in range(330):
                if proc.poll() is not None:
                    raise RuntimeError(f"Early exit {proc.returncode}")
                if "WeftA joined the game" in log.read_text(errors="replace"):
                    break
                time.sleep(2)
            else:
                raise RuntimeError("Login timeout")
            time.sleep(75 if source.name == "upgrade" else 40)
            capture_and_quit()
            if proc.wait(timeout=180):
                raise RuntimeError("Abnormal shutdown")
        finally:
            if proc.poll() is None:
                proc.terminate()
                proc.wait(timeout=120)
    text = log.read_text(errors="replace")
    if "All dimensions are saved" not in text or not list((out / "screenshots").glob("*.png")):
        raise RuntimeError("Missing screenshot or save")
    if "[Server thread/ERROR]" in text or "An unexpected error" in text:
        raise RuntimeError(f"Server error in {log}")
    if source.name == "kube" and "WEFT_SCRIPT_BOUND" not in text:
        raise RuntimeError("Missing KubeJS login test")
    print("INTEGRATED_PASS", source.name)


if __name__ == "__main__":
    run(Path(sys.argv[1]))
