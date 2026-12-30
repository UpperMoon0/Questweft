"""Check English measurement editor fallback resources in source and optional Core JARs."""
import hashlib
import json
from pathlib import Path
import sys
import zipfile

HERE = Path(__file__).resolve().parent
ROOT = HERE.parents[2]
LANG = 'assets/questweft/lang/en_us.json'
EXPECTED = {
    'block_filter': 'Block ID (optional)',
    'resource_filter': 'Resource filter',
    'target': 'Target',
    'comparison': 'Comparison',
}


def check(data, source):
    labels = json.loads(data)
    for suffix, text in EXPECTED.items():
        key = 'questweft.editor.' + suffix
        if labels.get(key) != text:
            raise ValueError(f'{source}: {key} should be {text!r}')


for target in ('forge-1.16.5', 'forge-1.20.1', 'neoforge-1.21.1'):
    src = ROOT / target / 'src/main'
    language = src / 'resources' / LANG
    check(language.read_bytes(), language)
    editor = 'EditorDraft' if target == 'forge-1.16.5' else 'MeasurementTask'
    path = 'dev/nstut/questweft/' + editor
    java = (src / 'java' / (path + '.java')).read_text()
    for field in ('filter', 'threshold', 'comparison'):
        if f'!language.has(prefix + "{field}")' not in java:
            raise ValueError(f'{target}: missing task-specific translation guard for {field}')
    if len(sys.argv) > 1:
        jar = Path(sys.argv[1]) / f'questweft-{target}-0.0.1.jar'
        with zipfile.ZipFile(jar) as archive:
            check(archive.read(LANG), jar)
            bytecode = archive.read(path + '.class')
            for suffix in EXPECTED:
                if ('questweft.editor.' + suffix).encode() not in bytecode:
                    raise ValueError(f'{jar}: no reference to {suffix} in {editor}')
        print(hashlib.sha256(jar.read_bytes()).hexdigest(), jar.name)
    else:
        print(target, 'measurement labels checked')
