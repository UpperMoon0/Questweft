"""Verify the runtime jars in a set of Questweft preview zip files against sibling checkouts."""
import hashlib
import io
import json
from pathlib import Path
import sys
from zipfile import ZipFile

from catalog import MODULES, ROOT, TARGETS, catalog


def require(condition, location):
    if not condition:
        raise ValueError(location)


def check(bundle, target):
    expected = {repo for repo in MODULES if catalog(repo, target) is not None}
    with ZipFile(bundle) as archive:
        names = archive.namelist()
        require(len(names) == len(set(names)), f'{bundle} has duplicate entries')
        rows = json.loads(archive.read('manifest.json'))
        require(len(rows) == len(expected) and {r['project'] for r in rows} == expected, bundle)
        jars = {name for name in names if name.startswith('mods/')}
        require(jars == {'mods/' + row['jar'] for row in rows} and len(jars) == len(rows), bundle)
        for row in rows:
            repo, name = row['project'], row['jar']
            target_dir = ROOT / repo / target
            require(Path(name).name == name and name.endswith('.jar'), name)
            raw = archive.read('mods/' + name)
            require(hashlib.sha256(raw).hexdigest() == row['sha256'], name)
            require((target_dir / 'build/libs' / name).read_bytes() == raw, name)
            maven, = [path for path in names if path.startswith('maven/') and path.endswith('/' + name)]
            require(archive.read(maven) == raw, maven)
            with ZipFile(io.BytesIO(raw)) as jar:
                require(jar.testzip() is None, name)
                if repo == "Questweft":
                    for bridge in ("KubePlugin", "KubeEvents", "Picker"):
                        require(f"dev/nstut/questweft/{bridge}.class" in jar.namelist(), (name, bridge))
                    if target == "forge-1.12.2":
                        require(b"before:kubejs" in jar.read("dev/nstut/questweft/Questweft.class"), name)
                    else:
                        require(jar.read("kubejs.plugins.txt").strip() == b"dev.nstut.questweft.KubePlugin", name)
                for entry in jar.namelist():
                    require(not entry.startswith(("dev/latvian/kubejs/", "dev/latvian/mods/")), entry)
                    require(not any(token in entry.lower() for token in
                                    ('loopback', 'gametest', 'editorfixture', '/fixture/', 'test.class')), entry)
                metadata = {'forge-1.12.2': 'mcmod.info'}.get(target,
                           'META-INF/neoforge.mods.toml' if target.startswith('neo') else 'META-INF/mods.toml')
                require(b'loopback' not in jar.read(metadata), name)
                resources = target_dir / 'src/main/resources'
                language, = resources.glob('assets/*/lang/en_us.*')
                require(jar.read(language.relative_to(resources).as_posix()) == language.read_bytes(), language)
    return len(rows)


if __name__ == '__main__':
    folder = Path(sys.argv[1])
    actual = set(folder.glob("questweft-*-preview.zip"))
    expected = set()
    for target in TARGETS:
        archive, = folder.glob(f'questweft-*-{target}-preview.zip')
        expected.add(archive)
        print(target, check(archive, target), 'runtime jars verified')
    require(actual == expected, f"Unexpected preview archives: {actual - expected}")
