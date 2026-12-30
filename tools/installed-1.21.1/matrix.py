"""Stage unchanged production jars and boot an isolated loopback world per profile."""
import argparse
import hashlib
from pathlib import Path
import shutil
import subprocess
import time

def digest(file):
    return hashlib.sha256(file.read_bytes()).hexdigest()

def stage(source, dest, profile):
    dependencies = {
        "create": ("create-", "flywheel-", "Registrate-", "ponder-"),
        "ae2": ("ae2-", "guideme-"),
        "mekanism": ("Mekanism-",),
        "refined_storage": ("refined-storage-",)
    }
    dest.mkdir()
    for jar in source.glob("*.jar"):
        name = jar.name
        if name.startswith(("ftb-", "architectury-", "questweft-")):
            shutil.copy2(jar, dest)
        elif any(name.startswith(("questweft_" + adapter + "-", *prefixes))
                 for adapter, prefixes in dependencies.items() if profile in (adapter, "all")):
            shutil.copy2(jar, dest)
    jars = sorted(dest.glob("*.jar"))
    if len(list(dest.glob("questweft-*.jar"))) != 1:
        raise RuntimeError("Missing or duplicate packaged core")
    if profile not in ("core", "all") and len(list(dest.glob("questweft_" + profile + "-*.jar"))) != 1:
        raise RuntimeError(profile)
    return "".join(f"{digest(jar)}  {jar.name}\n" for jar in jars)

def boot(base, pack, root, profile, version, java):
    loader = {"1.21.1":"21.1.240", "26.1.2":"26.1.2.76"}[version]
    work = root/profile
    work.mkdir()
    manifest = stage(pack, work/"mods", profile)
    (work/"mods.sha256").write_text(manifest)
    (work/"libraries").symlink_to((base/"libraries").resolve())
    if "eula=true" not in (base/"eula.txt").read_text().splitlines():
        raise RuntimeError("Requires accepted EULA")
    shutil.copy2(base/"eula.txt", work)
    (work/"server.properties").write_text("""online-mode=false
server-ip=127.0.0.1
server-port=25731
level-seed=20261229
level-type=minecraft:flat
generate-structures=false
spawn-protection=0
view-distance=3
simulation-distance=3
max-tick-time=-1
difficulty=peaceful
""")
    args = [java, "-XX:ActiveProcessorCount=1", "-XX:TieredStopAtLevel=1", "-Xmx2100m",
            f"@libraries/net/neoforged/neoforge/{loader}/unix_args.txt", "nogui"]
    logfile = work/"console.log"
    with logfile.open("w") as out:
        process = subprocess.Popen(args, cwd=work, stdin=subprocess.PIPE, stdout=out,
                                   stderr=subprocess.STDOUT, text=True)
        try:
            deadline = time.monotonic()+360
            while "For help, type" not in logfile.read_text(errors="replace"):
                if time.monotonic()>deadline or process.poll() is not None:
                    raise RuntimeError(f"Startup failed {work}")
                time.sleep(1)
            process.communicate("help questweft\nquestweft receipts\nsave-all flush\nstop\n",timeout=180)
        finally:
            if process.poll() is None:
                process.kill()
                process.wait()
    log = logfile.read_text(errors="replace")
    if process.returncode or not (work/"world/level.dat").is_file():
        raise RuntimeError(work)
    if "0 open hand-in receipts" not in log or "questweft personal" not in log:
        raise ValueError("Command failure " + profile)
    print(profile, "saved", process.returncode, flush=True)

if __name__=="__main__":
    p=argparse.ArgumentParser(description=__doc__)
    p.add_argument("version", choices=["1.21.1", "26.1.2"])
    p.add_argument("base", type=Path)
    p.add_argument("pack", type=Path)
    p.add_argument("output", type=Path)
    p.add_argument("profiles", nargs="*")
    p.add_argument("--java", default="java")
    args=p.parse_args()
    args.output.mkdir()
    profiles=["core","refined_storage"] if args.version=="26.1.2" else ["core","create","ae2","mekanism","refined_storage","all"]
    for profile in args.profiles or profiles:
        if profile not in profiles:
            raise ValueError(profile)
        boot(args.base, args.pack, args.output, profile, args.version, args.java)
