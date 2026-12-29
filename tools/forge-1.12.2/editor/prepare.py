"""Stage mapped dependencies from completed sibling Forge 1.12.2 builds for the disposable client."""
import os
from pathlib import Path
import shutil
import zipfile


root = Path(__file__).resolve().parents[1]
mods = root / "editor-run/mods"
mods.mkdir(parents=True, exist_ok=True)
cache = Path(os.getenv("GRADLE_USER_HOME", Path.home() / ".gradle")) / "caches/forge_gradle/deobf_dependencies"
pins = {
    "curse/maven": {"applied-energistics-2-223794": "2747063", "mysticallib-277064": "3483816",
                    "melonlib-1027035": "6110523", "ctm-267602": "2915363"},
    "maven/modrinth": {"KPid9MeX": "FLd6AfVl", "Ce6I4WUE": "KIzASRO5", "OFVYKsAk": "b84Y8s7p",
                       "KDvYkUg3": "wEzhu0F6"},
}
for group, modules in pins.items():
    for name, version in modules.items():
        mapped = version + "_mapped_stable_39-1.12"
        source = cache / group / name / mapped / f"{name}-{mapped}.jar"
        shutil.copyfile(source, mods / source.name)

for adapter in ("Create", "Mekanism", "AE2", "Refined-Storage"):
    build = root.parents[2] / ("Questweft-" + adapter) / "forge-1.12.2/build"
    with zipfile.ZipFile(mods / f"editor-{adapter}.jar", "w", zipfile.ZIP_DEFLATED) as out:
        out.write(build / "tmp/jar/MANIFEST.MF", "META-INF/MANIFEST.MF")
        for directory in (build / "classes/java/main", build / "resources/main"):
            for path in sorted(directory.rglob("*")):
                if path.is_file():
                    out.write(path, path.relative_to(directory))
        if not any(name.endswith("/LegacyMetrics.class") for name in out.namelist()):
            raise RuntimeError(f"Missing compiled classes for {adapter}")
