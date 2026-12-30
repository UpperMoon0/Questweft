"""Clean Forge production server runs. Requires Java 17 and locally built JARs."""

import hashlib
import os
from pathlib import Path
import shutil
import subprocess
import tempfile
import time
from zipfile import ZipFile

root = Path(__file__).resolve().parents[3]
base = root / "forge-1.20.1/build/installed"
chapter = root / "docs/evidence/1.20.1/submission/factory_goals.snbt"
args = "@libraries/net/minecraftforge/forge/1.20.1-47.4.21/unix_args.txt"
groups = {"core": ("architectury-", "ftb-library-", "ftb-quests-", "ftb-teams-", "mixinextras-"),
          "AE2": ("ae2-", "guideme-"), "Create": ("create-", "Ponder-", "Registrate-", "flywheel-"),
          "Mekanism": ("Mekanism-",), "Refined-Storage": ("refined-storage-",)}


def digest(p):
    return hashlib.sha256(p.read_bytes()).hexdigest()


def install(path, mode, old):
    mods = path / "mods"
    mods.mkdir()
    for group, prefixes in groups.items():
        if group not in ("core", mode) and mode != "all":
            continue
        for prefix in prefixes:
            dep, = (base / "mods").glob(prefix + "*.jar")
            shutil.copyfile(dep, mods / dep.name)
        repo = root if group == "core" else root.parent / ("Questweft-" + group)
        artifact, = (repo / "forge-1.20.1/build/libs").glob("*-0.0.1.jar")
        if os.environ.get("CANDIDATES"):
            artifact = Path(os.environ["CANDIDATES"]) / artifact.name
        if old:
            artifact = base / "mods" / artifact.name
        with ZipFile(artifact) as jar:
            if any("GameTest" in name or "EditorFixture" in name for name in jar.namelist()):
                raise RuntimeError(artifact)
        shutil.copyfile(artifact, mods / artifact.name)


def save_hashes(path):
    mods = path / "mods"
    (path / "mods.sha256").write_text("".join(f"{digest(p)}  {p.name}\n" for p in sorted(mods.iterdir())))


def run(out, name, mode, old=False, previous=None, bridge=False, live=False):
    if os.environ.get("QUESTWEFT_EULA") != "true":
        raise SystemExit("Accept the EULA before launching")
    print("Launching", name, flush=True)
    path = out / name
    path.mkdir()
    (path / "libraries").symlink_to(base / "libraries", target_is_directory=True)
    install(path, mode, old)
    if bridge:
        for jar in ("kubejs-forge-2001.6.5-build.26.jar", "rhino-forge-2001.2.2-build.17.jar"):
            shutil.copyfile(Path("runs-kube") / jar, path / "mods" / jar)
        for kind in ("startup", "server"):
            script = path / "kubejs" / (kind + "_scripts") / (kind + ".js")
            script.parent.mkdir(parents=True)
            shutil.copyfile(kind + ".js", script)
    save_hashes(path)
    if previous:
        for directory in ("world", "config"):
            shutil.copytree(out / previous / directory, path / directory)
    file = path / "config/ftbquests/quests/chapters" / chapter.name
    if bridge:
        file.parent.mkdir(parents=True)
        shutil.copyfile("bridge.snbt", file.parent / "bridge.snbt")
        if name == "kiln":
            shutil.copyfile("kiln.snbt", file.parent / "kiln.snbt")
            shutil.copyfile("kiln.js", path / "kubejs/server_scripts/kiln.js")
    if name == "previous":
        file.parent.mkdir(parents=True)
        shutil.copyfile(chapter, file)
    (path / "eula.txt").write_text("eula=true\n")
    (path / "server.properties").write_text(f"server-ip=127.0.0.1\nserver-port={25787 if bridge else 25786}\nonline-mode=false\n"
        "enforce-secure-profile=false\nview-distance=2\nsimulation-distance=3\nlevel-name=world\n"
        "level-type=minecraft:flat\ngenerate-structures=false\nlevel-seed=891014\n")
    commands = ["questweft receipts", "list"]
    if not previous:
        commands.extend(["scoreboard objectives add weft dummy", "scoreboard players set WeftA weft 33"])
    commands.extend(["scoreboard players get WeftA weft", "save-all flush", "stop"])
    log = path / "console.log"
    with log.open("w") as stream:
        cmd = ["java", "-Xmx2400m", "-XX:TieredStopAtLevel=1", "-XX:ActiveProcessorCount=1", args, "nogui"]
        with subprocess.Popen(cmd, cwd=path, stdout=stream, stderr=subprocess.STDOUT, text=True,
                              stdin=subprocess.PIPE) as server:
            try:
                if live:
                    for _ in range(400):
                        if server.poll() is not None:
                            raise RuntimeError("Early exit")
                        if "Done (" in log.read_text(errors="replace"):
                            time.sleep(8)
                            break
                        time.sleep(1)
                    else:
                        raise RuntimeError("Boot timeout")
                server.communicate("\n".join(commands) + "\n", timeout=540)
                if server.returncode != 0:
                    raise RuntimeError("Abnormal shutdown")
            finally:
                if server.poll() is None:
                    server.kill()
    text = log.read_text()
    for marker in ("0 open hand-in receipts", "WeftA has 33", "Saved the game", "All dimensions are saved"):
        if marker not in text:
            raise RuntimeError(f"{name} missing {marker}")
    if bridge and ("WEFT_REGISTERED" not in text or "WEFT_SCRIPT_PASS" not in text):
        raise RuntimeError("Missing KubeJS checks")
    if name in ("previous", "upgrade", "rollback") and file.read_bytes() != chapter.read_bytes():
        raise RuntimeError("Chapter changed")
    print(name, "PASS", digest(log), flush=True)


if __name__ == "__main__":
    if os.environ.get("QUESTWEFT_EULA") != "true":
        raise SystemExit("Accept the EULA before launching")
    out = Path(tempfile.mkdtemp(dir=Path(__file__).parent, prefix="runs-"))
    print(out, flush=True)
    for mode in (*groups, "all", "previous", "upgrade", "rollback"):
        run(out, mode, "all" if mode in ("previous","upgrade","rollback") else mode,
                mode in ("previous", "rollback"), {"upgrade":"previous", "rollback":"upgrade"}.get(mode))
