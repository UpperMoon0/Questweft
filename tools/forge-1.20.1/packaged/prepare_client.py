"""Run the client processors of an installed Forge 47.4.21 profile using its cached dependencies."""
import hashlib
import json
import os
from pathlib import Path
import shutil
import subprocess
from zipfile import ZipFile

from dedicated import base

cache = Path.home() / ".gradle/caches"
mc = cache / "forge_gradle/minecraft_repo/versions/1.20.1"
client = Path(__file__).resolve().parent / "runs-client"
lib = client / "libraries"


def artifact(key):
    coords, _, ext = key.partition("@")
    group, name, version, *classifier = coords.split(":")
    return lib / group.replace(".", "/") / name / version / ("-".join([name,version,*classifier]) + "." + (ext or "jar"))


def launch_files():
    with ZipFile(base / "installer.jar") as installer:
        vanilla = json.loads((mc / "version.json").read_bytes())
        forge = json.loads(installer.read("version.json"))
    entries = {}
    for spec in (forge, vanilla):
        for entry in spec["libraries"]:
            key = entry["name"].split(":")
            if len(key) > 3 and key[3] not in ("api", "natives-linux"):
                continue
            info = entry["downloads"]["artifact"]
            if not info.get("path"):
                continue
            path = lib / info["path"]
            if not path.exists():
                cached = list((cache / "modules-2/files-2.1" / key[0] / key[1] / key[2]).glob("*/" + path.name))
                if not cached:
                    raise FileNotFoundError(path)
                path = cached[0]
            if hashlib.sha1(path.read_bytes()).hexdigest() != info["sha1"]:
                raise ValueError(path)
            entries.setdefault(tuple(key[:2] + key[3:]),str(path))
    jvm = [v.replace("${library_directory}",str(lib)).replace("${classpath_separator}",":")
           .replace("${version_name}",forge["id"]) for v in forge["arguments"]["jvm"]]
    return [*jvm, "-cp", ":".join(entries.values()), forge["mainClass"], *forge["arguments"]["game"]]


def prepare():
    client.mkdir(exist_ok=True)
    if not lib.exists():
        shutil.copytree(base / "libraries", lib)
    with ZipFile(base / "installer.jar") as installer:
        spec = json.loads(installer.read("install_profile.json"))
        (client / "client.lzma").write_bytes(installer.read("data/client.lzma"))
    v = {k: artifact(a["client"][1:-1]) for k,a in spec["data"].items() if a["client"].startswith("[")}
    v.update(MINECRAFT_JAR=mc / "client.jar", MOJMAPS=mc / "client_mappings.txt", BINPATCH=client / "client.lzma")
    for key in ("MERGED_MAPPINGS","MC_SLIM","MC_SRG","PATCHED"):
        v[key].parent.mkdir(exist_ok=True,parents=True)
    for tool in spec["processors"]:
        if "client" not in tool.get("sides",["client"]) or any(s in tool["args"] for s in ["MCP_DATA","DOWNLOAD_MOJMAPS"]):
            continue
        jar = artifact(tool["jar"])
        with ZipFile(jar) as z:
            cls = z.read("META-INF/MANIFEST.MF").decode().split("Main-Class: ")[1].splitlines()[0]
        cp = os.pathsep.join(str(artifact(s)) for s in [tool["jar"],*tool["classpath"]])
        print(cls,flush=True)
        subprocess.run(["java","-Xmx900m","-XX:ActiveProcessorCount=1","-XX:TieredStopAtLevel=1","-cp",cp,cls,
                        *(s.format(**v) for s in tool["args"])],check=True)
    for key in ("MC_SLIM","MC_EXTRA","PATCHED"):
        actual = hashlib.sha1(v[key].read_bytes()).hexdigest()
        if actual != spec["data"][key+"_SHA"]["client"].strip("'"):
            raise ValueError(key,actual)
        print(key,actual)
    (client / "launch.json").write_text(json.dumps(launch_files()))


if __name__ == "__main__":
    prepare()
