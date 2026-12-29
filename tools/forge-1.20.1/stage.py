"""Copy built gameplay jars into a disposable local Maven layout for ForgeGradle."""
import argparse
from pathlib import Path
import shutil
import tempfile
import zipfile

root = Path(__file__).resolve().parents[2]
parser = argparse.ArgumentParser()
parser.add_argument("--core-only", action="store_true", help="stage the core to build the adapters first")
args = parser.parse_args()
build = root / "forge-1.20.1/build"
build.mkdir(exist_ok=True)
repo = Path(tempfile.mkdtemp(prefix="staged-", dir=build))
projects = ["Questweft"]
if not args.core_only:
    projects.extend("Questweft-" + name for name in ("Create", "AE2", "Mekanism", "Refined-Storage"))
for project in projects:
    artifact = project.lower() + "-forge-1.20.1"
    jar = root.parent / project / "forge-1.20.1/build/libs" / (artifact + "-0.0.1.jar")
    with zipfile.ZipFile(jar) as contents:
        if "META-INF/mods.toml" not in contents.namelist():
            raise ValueError(f"Missing Forge metadata in {jar}")
    dest = repo / "dev/nstut/questweft" / artifact / "0.0.1"
    dest.mkdir(parents=True)
    shutil.copyfile(jar, dest / jar.name)
    (dest / (jar.stem + ".pom")).write_text(
        "<project><modelVersion>4.0.0</modelVersion><groupId>dev.nstut.questweft</groupId>"
        f"<artifactId>{artifact}</artifactId><version>0.0.1</version></project>\n")
print(repo.as_uri())
