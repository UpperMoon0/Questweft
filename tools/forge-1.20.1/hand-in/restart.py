"""Reuse the ForgeGradle runServer command, changing only the disposable world and phase."""
import json
import os
from pathlib import Path
import sys

directory = Path(sys.argv[1]).resolve()
phase = sys.argv[2]
if not (directory / "disposable-hand-in-world").is_file():
    raise SystemExit("Missing test marker")

launch = json.loads((directory.parent / "launch.json").read_text())
cmd = launch["cmd"]
for key, value in (("step", directory.name), ("phase", phase)):
    prefix = f"-DhandIn.{key}="
    index, = (i for i, arg in enumerate(cmd) if arg.startswith(prefix))
    cmd[index] = prefix + value
cmd[cmd.index("--world") + 1] = f"world-{directory.name}"
os.chdir(directory)
os.execve(cmd[0], cmd, {**os.environ, **launch["env"]})
