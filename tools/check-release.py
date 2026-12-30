#!/usr/bin/env python3
"""Audit 22 built JARs and POMs using Python 3.11+ and javap 17+ on PATH.

Build each target and run generatePomFileForModPublication first. From the
directory of sibling checkouts, run python3 Questweft/tools/check-release.py
--maven /path/to/stage to compare all five Core publications with staging.
This reads local files only and does not execute any code from the JARs.
"""
import argparse
from email.parser import BytesParser
from hashlib import sha256
import json
from pathlib import Path
import re
import subprocess
import tomllib
from xml.etree import ElementTree as ET
from zipfile import ZipFile

VERSION = "0.0.1"
GROUP = "dev.nstut.questweft"
CORE = "Questweft"
# Maintainer-supplied IDs for checking local CurseForge copy.
PROJECTS = {
    CORE: ("1915813", "FTB Quests", "ftbquests"),
    "Questweft-Create": ("1915818", "Create", "create"),
    "Questweft-Mekanism": ("1915821", "Mekanism", "mekanism"),
    "Questweft-AE2": ("1915819", "Applied Energistics 2", "ae2"),
    "Questweft-Refined-Storage": ("1915817", "Refined Storage", "refinedstorage"),
}
# Class major version, loader minimum, JavaFML range.
TARGETS = {
    "forge-1.12.2": (52, None, None),
    "forge-1.16.5": (52, "36.2.42", "[36,)"),
    "forge-1.20.1": (61, "47.4.21", "[47,)"),
    "neoforge-1.21.1": (65, "21.1.240", "[4,)"),
    "neoforge-26.1.2": (69, "26.1.2.76", "[4,)"),
}


def require(ok, message):
    if not ok:
        raise ValueError(message)


def artifact_id(repo, target):
    # Preserve the underscore variants admitted by the Maven origin.
    name = repo.lower()
    if target.startswith("neo") or (target == "forge-1.12.2" and repo in
                                    ("Questweft-AE2", "Questweft-Refined-Storage")):
        name = name.replace("-", "_")
    return f"{name}-{target}"


def check_pom(path, artifact, target, core, core_version=VERSION):
    data = path.read_bytes()
    require(b"_mapped_" not in data, "development mappings in POM")
    pom = ET.fromstring(data)

    def gav(node):
        return tuple(node.findtext("{*}" + k) for k in ("groupId", "artifactId", "version"))

    require(gav(pom) == (GROUP, artifact, VERSION), f"wrong POM coordinates {gav(pom)}")
    require(pom.findtext("{*}packaging", "jar") == "jar", "POM packaging")
    require(pom.findtext("{*}licenses/{*}license/{*}name") == "MIT", "POM license")
    deps = [gav(d) for d in pom.findall("{*}dependencies/{*}dependency")]
    expected = [] if core else [(GROUP, f"questweft-{target}", core_version)]
    require([d for d in deps if d[0] == GROUP] == expected, f"Core dependency {deps}")


def javap(path, flags, classes):
    names = [name[:-6].replace("/", ".") for name in classes]
    return subprocess.check_output(["javap", "-classpath", str(path), *flags, *names], encoding="utf8")


def legacy(jar, manifest, mod, partner, package):
    info, = json.loads(jar.read("mcmod.info"))
    require(info["modid"] == mod and info["mcversion"] == "1.12.2" and info["version"] == VERSION,
            "wrong mcmod.info identity")
    require(jar.read("version.properties").strip() == f"{mod}.version={VERSION}".encode(), "version.properties")
    plugin = manifest["FMLCorePlugin"].replace(".", "/") + ".class"
    require(plugin in jar.namelist() and manifest["FMLCorePluginContainsFMLMod"] == "true", "core plugin")
    # Forge 1.12.2 reads required-after dependencies from the compiled @Mod annotation.
    entry = "Questweft" if mod == "questweft" else "LegacyMetrics"
    bytecode = javap(jar.filename, ["-v"], [package + entry + ".class"])
    annotation = re.search(r"net\.minecraftforge\.fml\.common\.Mod\(\s*(.*?)\n\s*\)", bytecode, re.S)
    require(annotation, "missing Forge @Mod")
    fields = dict(re.findall(r'(\w+)="([^"]*)"', annotation[1]))
    require(fields["modid"] == mod and fields["acceptedMinecraftVersions"] == "[1.12.2]", "@Mod identity")
    required = {d.partition("@")[0]: d.partition("@")[2] for d in fields["dependencies"].split(";")}
    require("required-after:" + partner in required, f"missing required-after:{partner}")
    if mod != "questweft":
        require(required["required-after:questweft"] in ("[0.0.1,)", "[0.0.1]"), "legacy Core range")
    return info["logoFile"]


def modern(jar, manifest, target, mod, partner):
    loader, minecraft = target.split("-")
    neo = loader == "neoforge"
    _, minimum, fml = TARGETS[target]
    path = "META-INF/neoforge.mods.toml" if neo else "META-INF/mods.toml"
    metadata = tomllib.loads(jar.read(path).decode())
    require(metadata["license"] == "MIT" and metadata["modLoader"] == "javafml" and
            metadata["loaderVersion"] == fml, "FML metadata")
    info, = metadata["mods"]
    require(info["modId"] == mod and info["version"] == VERSION, "mod identity")
    rows = metadata["dependencies"][mod]
    deps = {r["modId"]: r for r in rows}
    require(len(deps) == len(rows), "duplicate dependency")
    for key in ["minecraft", loader, partner] + ([] if mod == "questweft" else ["questweft"]):
        row = deps[key]
        required = row["type"] == "required" if neo else row["mandatory"] is True
        require(required and row.get("side", "BOTH") == "BOTH" and row["versionRange"], f"dependency {key}")
    require(deps["minecraft"]["versionRange"] == f"[{minecraft}]" and
            deps[loader]["versionRange"] == f"[{minimum},)", "Minecraft/loader range")
    if mod != "questweft":
        require(deps["questweft"]["versionRange"] in ("[0.0.1,)", "[0.0.1]"), "Core range")
    if target == "forge-1.20.1" and partner in ("create", "mekanism"):
        require(deps["mixinextras"]["mandatory"] is True and
                deps["mixinextras"]["versionRange"] == "[0.4.1,)", "MixinExtras dependency")
    configs = [m["config"] for m in metadata["mixins"]] if neo else manifest["MixinConfigs"].split(",")
    require(configs == [mod + ".mixins.json"], f"unexpected mixins {configs}")
    config = json.loads(jar.read(configs[0]))
    for side in ("mixins", "client", "server"):
        for cls in config.get(side, []):
            require((config["package"] + "." + cls).replace(".", "/") + ".class" in jar.namelist(), cls)
    return info["logoFile"]


def check_nested(jar, expected):
    nested = [name for name in jar.namelist() if name.endswith(".jar")]
    if not expected:
        require(not nested and "META-INF/jarjar/metadata.json" not in jar.namelist(), nested)
        return
    path = "META-INF/jarjar/mixinextras-forge-0.4.1.jar"
    require(nested == [path], f"expected only {path}, got {nested}")
    require(sha256(jar.read(path)).hexdigest() ==
            "9d48cb0a40299d283248fdad8b02c6d175c45b27f9bec48ef63d7ee8a4ee3066", "MixinExtras SHA-256")
    entry, = json.loads(jar.read("META-INF/jarjar/metadata.json"))["jars"]
    require(entry["path"] == path and entry["isObfuscated"] is False and
            entry["identifier"] == {"group": "io.github.llamalad7", "artifact": "mixinextras-forge"} and
            entry["version"] == {"range": "[0.4.1,)", "artifactVersion": "0.4.1"}, "MixinExtras metadata")


def check_jar(jar, repo, target):
    mod = repo.name.lower().replace("-", "_")
    package = GROUP.replace(".", "/") + "/"
    if repo.name != CORE:
        package += mod.removeprefix("questweft_") + "/"
    names = jar.namelist()
    require(len(set(names)) == len(names) and jar.testzip() is None, "duplicate or corrupt entry")
    require(not any(re.search(r"loopback|gametest|editorfixture|/fixture/|test\.class", n, re.I)
                    for n in names), "test classes packaged")
    require(all(entry.date_time == (1980, 2, 1, 0, 0, 0) for entry in jar.infolist()),
            "non-reproducible archive timestamps")
    check_nested(jar, target == "forge-1.20.1" and repo.name == "Questweft-Mekanism")
    license_text = jar.read("LICENSE")
    require(license_text.startswith(b"MIT License") and license_text == (repo / "LICENSE").read_bytes(), "LICENSE")
    manifest = BytesParser().parsebytes(jar.read("META-INF/MANIFEST.MF").replace(b"\r\n ", b""))
    require(manifest["Implementation-Version"] == VERSION, "Implementation-Version")
    classes = [n for n in names if n.endswith(".class")]
    require(classes, "no classes")
    for name in classes:
        require(name.startswith(package) and int.from_bytes(jar.read(name)[6:8]) == TARGETS[target][0], name)
    if target.startswith("forge"):
        # Check actual method invocations. Mixins can contain SRG literals even before reobfuscation.
        code = javap(jar.filename, ["-p", "-c"], classes)
        method = r"m_\d+_" if target == "forge-1.20.1" else r"func_\d+_\w+"
        require(re.search(r"// (?:Interface)?Method net/minecraft/[\w/$]+\." + method + ":", code),
                "no reobfuscated Minecraft method call")
    partner = PROJECTS[repo.name][2]
    if partner == "ae2" and target in ("forge-1.12.2", "forge-1.16.5"):
        partner = "appliedenergistics2"
    if target == "forge-1.12.2":
        logo = legacy(jar, manifest, mod, partner, package)
    else:
        logo = modern(jar, manifest, target, mod, partner)
    require(logo == mod + ".png", f"logo reference {logo}")
    require(jar.read(logo).startswith(b"\x89PNG\r\n\x1a\n\x00\x00\x00\rIHDR" + b"\x00\x00\x01\x00" * 2),
            "expected a 256x256 PNG")
    resources = repo / target / "src/main/resources"
    require(jar.read(logo) == (resources / logo).read_bytes(), "packaged logo differs from source")
    lang, = resources.glob("assets/*/lang/en_us.*")
    require(jar.read(lang.relative_to(resources).as_posix()) == lang.read_bytes(), "task labels")


def check(repo, target, maven, core_version=VERSION):
    build = repo / target / "build"
    artifact = artifact_id(repo.name, target)
    stem = f"{artifact}-{VERSION}"
    path = build / "libs" / (stem + ".jar")
    jars = [p for p in path.parent.glob("*.jar") if not p.name.endswith(("-sources.jar", "-javadoc.jar"))]
    require(jars == [path], f"expected only {path.name}, found {jars}")
    with ZipFile(path) as jar:
        check_jar(jar, repo, target)
    pom = build / "publications/mod/pom-default.xml"
    check_pom(pom, artifact, target, repo.name == CORE, core_version)
    if maven and repo.name == CORE:
        stage = maven / GROUP.replace(".", "/") / artifact / VERSION
        for source, suffix in ((path, ".jar"), (pom, ".pom")):
            require(source.read_bytes() == (stage / (stem + suffix)).read_bytes(), f"staging mismatch {source}")
    print(sha256(path.read_bytes()).hexdigest(), path.name)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("workspace", type=Path, nargs="?", default=Path(__file__).resolve().parents[2])
    parser.add_argument("--maven", type=Path, help="isolated file repository with the five Core JARs and POMs")
    parser.add_argument("--candidate-commit", help="expect integration POMs to pin 0.0.1-candidate.<Core SHA>")
    args = parser.parse_args()
    core_version = VERSION
    if args.candidate_commit is not None:
        if not re.fullmatch(r"[0-9a-f]{40}", args.candidate_commit):
            parser.error("--candidate-commit requires a full lowercase Git SHA")
        core_version += "-candidate." + args.candidate_commit
    for project, (project_id, upstream, _) in PROJECTS.items():
        root = args.workspace / project
        copy = (root / "CURSEFORGE.md").read_text(encoding="utf8")
        require(f"CurseForge project {project_id}" in copy and upstream in copy and
                (project == CORE or f"Questweft Core {VERSION} ({PROJECTS[CORE][0]})" in copy), root / "CURSEFORGE.md")
        for port in TARGETS:
            if port == "neoforge-26.1.2" and project not in (CORE, "Questweft-Refined-Storage"):
                continue
            try:
                check(root, port, args.maven, core_version)
            except Exception as error:
                raise SystemExit(f"{project} {port}: {error}") from error
