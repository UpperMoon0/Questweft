"""Time an offline loopback production pair on a disposable copy of the installed core fixture."""
import json
import os
from pathlib import Path
import shutil
import subprocess
import sys
import time

from dedicated import args, base, install, save_hashes
from integrated import capture_and_quit
from prepare_client import client


def prepare(seed, out):
    props = (seed / "server.properties").read_text().splitlines()
    if "server-ip=127.0.0.1" not in props or "online-mode=false" not in props:
        raise RuntimeError("Expected loopback seed")
    out.mkdir()
    server = out / "server"
    game = out / "game"
    for folder in (server, game):
        folder.mkdir()
        install(folder, "core", False)
        save_hashes(folder)
    (server / "libraries").symlink_to(base / "libraries", target_is_directory=True)
    (server / "eula.txt").write_text("eula=true\n")
    (server / "server.properties").write_text("\n".join(p for p in props if not p.startswith("server-port="))
                                            + "\nserver-port=25792\n")
    shutil.copytree(seed / "world", server / "world")
    pack = server / "world/datapacks/installed"
    if not (pack / "data/weft/functions/tick.mcfunction").exists():
        raise ValueError("Use the stopped core server prepared by gameplay.py")
    tick = [
        "execute as @a[tag=!weft_bound] at @s run function weft:setup",
        "execute if entity @a[tag=weft_bound] run scoreboard players add #elapsed weft 1",
    ]
    lines = ["tp @s 5 -59 0 90 0", "setblock 0 -59 0 barrel", "setblock 1 -59 0 barrel",
             "questweft bind @s 0 -59 0", "questweft add @s 1 -59 0",
             "questweft links barrel", "questweft highlight 2", "tag @s add weft_bound", "say WEFT_CONNECTED"]
    for t in range(40, 6010, 40):
        count = 2 if t % 80 == 0 else 5
        tick.append(f"execute if score #elapsed weft matches {t} run item replace block 0 -59 0 container.0 with minecraft:bread {count}")
        if t % 400 == 0:
            tick.append(f"execute if score #elapsed weft matches {t} run say WEFT_TICK_{t}")
    for name, content in (("tick", tick), ("setup", lines)):
        (pack / f"data/weft/functions/{name}.mcfunction").write_text("\n".join(content) + "\n")
    chapter = server / "config/ftbquests/quests/chapters/connected.snbt"
    chapter.parent.mkdir(parents=True)
    tasks = [f'{{id:"5C000000000000{i:02X}",type:"questweft:items",scope:"LINKED",filter:"minecraft:bread",threshold:8L}}'
             for i in range(32)]
    chapter.write_text('{filename:"connected",group:"",id:"5C00000000000100",title:"Connected",quests:['
                       + '{id:"5C00000000000200",tasks:[' + ",".join(tasks) + "]}]}\n")
    (game / "assets").mkdir()
    (game / "config").mkdir()
    (game / "config/fml.toml").write_text("earlyWindowControl = false\n")
    (game / "options.txt").write_text("guiScale:2\ntutorialStep:none\nonboardAccessibility:false\nsoundCategory_master:0.0\n"
                                     "renderDistance:3\nsimulationDistance:5\nmaxFps:10\n")
    return server, game

def chat(command):
    import ctypes as c
    display = c.CDLL("libX11.so.6")
    display.XOpenDisplay.restype = c.c_void_p
    handle = c.c_void_p(display.XOpenDisplay(None))
    if not handle:
        raise RuntimeError("Missing private display")
    xt = c.CDLL("libXtst.so.6")
    for key in [47] + list(map(ord, command)) + [0xff0d]:
        code = display.XKeysymToKeycode(handle, key)
        if not code:
            raise ValueError(key)
        for state in (1, 0):
            xt.XTestFakeKeyEvent(handle, code, state, 0)
            display.XSync(handle, 0)
            time.sleep(.08)
        if key == 47:
            time.sleep(2)
    display.XCloseDisplay(handle)


def wait(proc, logfile, text, timeout, start=0):
    deadline = time.monotonic() + timeout
    while time.monotonic() < deadline and proc.poll() is None:
        body = logfile.read_text(errors="replace")[start:]
        if text in body:
            print(text, flush=True)
            return
        time.sleep(1)
    raise RuntimeError((logfile.name, text, proc.poll()))


def run(seed, out):
    if os.environ.get("QUESTWEFT_EULA") != "true":
        raise RuntimeError("Accept Minecraft EULA first")
    server, game = prepare(seed, out)
    host = ["java", "-Xmx2100m", "-XX:TieredStopAtLevel=1", "-XX:ActiveProcessorCount=2", args, "nogui"]
    join = ["java", "-XX:ActiveProcessorCount=1", "-XX:TieredStopAtLevel=1", "-Xmx2400m",
            *json.loads((client / "launch.json").read_text()), "--gameDir", str(game), "--assetsDir", str(game / "assets"),
            "--assetIndex", "5", "--version", "1.20.1-forge-47.4.21", "--username", "WeftA",
            "--uuid", "7bbdb0b11967335bbe5d3c1a10fe3328", "--accessToken", "0", "--userType", "legacy",
            "--width", "960", "--height", "540", "--quickPlayMultiplayer", "127.0.0.1:25792"]
    env = {**os.environ, "LIBGL_ALWAYS_SOFTWARE": "1", "LP_NUM_THREADS": "1", "ALSOFT_DRIVERS": "null"}
    log = server / "console.log"
    cl = game / "console.log"
    with log.open("w") as s, cl.open("w") as c:
        proc = subprocess.Popen(host, cwd=server, stdin=subprocess.PIPE, stdout=s, stderr=subprocess.STDOUT, text=True)
        player = None

        def send(command):
            proc.stdin.write(command + "\n")
            proc.stdin.flush()

        try:
            wait(proc, log, "Done (", 420)
            send("gamerule doMobSpawning false")
            send("gamerule doDaylightCycle false")
            send("jfr start")
            player = subprocess.Popen(join, cwd=game, env=env, stdout=c, stderr=subprocess.STDOUT)
            wait(proc, log, "WEFT_CONNECTED", 600)
            wait(proc, log, "WEFT_TICK_400", 240)
            chat("questweft links barrel")
            time.sleep(3)
            chat("questweft highlight 2")
            for mark in range(800, 6001, 400):
                wait(proc, log, "WEFT_TICK_" + str(mark), 240)
                if player.poll() is not None:
                    raise RuntimeError("Early disconnect")
                if mark in (1200, 2800, 4400):
                    pos = len(log.read_text(errors="replace"))
                    send("save-all flush")
                    wait(proc, log, "Saved the game", 120, pos)
                    send("reload")
            send("list")
            send("forceload query")
            send("jfr stop")
            time.sleep(8)
            capture_and_quit()
            if player.wait(timeout=180):
                raise RuntimeError("Client failure")
            send("save-all flush")
            send("stop")
            if proc.wait(timeout=240):
                raise RuntimeError("Server failure")
        finally:
            for child in (player, proc):
                if child and child.poll() is None:
                    child.terminate()
                    child.wait(timeout=90)


if __name__ == "__main__":
    run(Path(sys.argv[1]).resolve(), Path(sys.argv[2]).resolve())
