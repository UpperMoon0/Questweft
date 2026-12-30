"""Check recorded inputs and captures from the five sibling checkouts. Python 3.9+."""
import csv
import hashlib
from pathlib import Path
import re
import runpy
import sys

from compare import compare

HERE = Path(__file__).resolve().parent
ROOT = HERE.parents[3]


def digest(path):
    return hashlib.sha256(path.read_bytes()).hexdigest()


def check(condition, reason):
    if not condition:
        sys.exit(str(reason))


check(__debug__, 'Run without -O to enable the fixture assertions')
with (HERE.parents[1] / 'packaged-0.0.1.csv').open() as ledger:
    rows = list(csv.DictReader(ledger))
check(len(rows) == len({row['jar_sha256'] for row in rows}) == 22, 'Expected 22 distinct packaged jars')
rerender = {name: sha for sha, name in (line.split() for line in (HERE / 'rerender.sha256').read_text().splitlines())}
original = {row['jar_sha256'] for row in rows}
check(len(rerender) == len(set(rerender.values())) == 22, 'Expected 22 rerender artifacts')
check(len(original.intersection(rerender.values())) == 19, 'Expected three replacement Core JARs')
for target in sorted({row['target'] for row in rows}):
    version = target.split('-')[1]
    folder = HERE / version
    expected = [r for r in rows if r['target'] == target]
    manifest = {'1.16.5': 'mods.sha256', '1.20.1': 'verification.txt'}.get(version, 'runtime.sha256')
    hashes = set(re.findall(r'(?m)^([a-f0-9]{64}) +(?:\S*/)?questweft[^/\s]*\.jar$', (folder / manifest).read_text()))
    check(len(hashes) == len(expected), 'Unexpected deployment count ' + target)
    for row in expected:
        check(row['jar_sha256'] in hashes, 'Unrecorded packaged jar ' + row['gav'])
    if target.startswith('neoforge'):
        record = (folder / 'verification.txt').read_text()
        fmt = 'json5' if version == '26.1.2' else 'snbt'
        for path in (folder / 'saved').glob('*.' + fmt):
            for boot in (1, 2):
                check(f'{digest(path)}  saved{boot}/{path.name}' in record, path)
    if version == '1.12.2':
        legacy = runpy.run_path(str(folder / 'verify.py'))
        first = legacy['session'](folder / 'first.log.txt')
        second = legacy['session'](folder / 'second.log.txt')
        check(first == second, 'Legacy sync changed on restart')
        sources = sorted(ROOT.glob('Questweft*/examples/legacy/61??????/61??????.snbt'))
        legacy['verify_sources'](first, sources)
    else:
        compare(ROOT, folder / 'saved', 'json5' if version == '26.1.2' else 'snbt')
    if version == '1.16.5':
        team = (folder / 'team.snbt').read_text()
        progress = team.split('task_progress: {')[1].split('}')[0]
        completed = team.split('completed: {')[1].split('}')[0]
        for suffix, value in [(11, 100), (12, 4), (13, 2)]:
            task = f'61100000000000{suffix}'
            check(re.search(rf'{task}: {value}\b', progress) and task in completed, task)
    if version in {'1.16.5', '1.20.1', '1.21.1'}:
        updated = rerender['questweft-' + target + '-0.0.1.jar']
        check(updated not in original, 'Expected updated Core ' + target)
        check(any(updated in f.read_text() for f in folder.iterdir()
                  if f.suffix in {'.sha256', '.txt'}), 'Unrecorded Core rerender ' + target)
    images = list(folder.rglob('*.png'))
    count = len(expected) + 2
    check(len({digest(path) for path in images}) >= count, 'Missing captures for ' + target)
    for image in images:
        check(image.read_bytes().startswith(b'\x89PNG\r\n\x1a\n'), image)
    print(target, len(expected), 'packaged jars,', len(images), 'images')

for manifest, base in [('examples.sha256', ROOT), ('captures.sha256', HERE)]:
    files = set()
    for entry in (HERE / manifest).read_text().splitlines():
        sha, name = entry.split('  ', 1)
        path = base / name
        check(path.is_file() and sha == digest(path), 'Changed or missing ' + name)
        files.add(path)
    if manifest == 'captures.sha256':
        check(files == set(HERE.rglob('*.png')), 'Capture list changed')
    else:
        chapters = {path for row in rows for kind in ('legacy', 'snbt', 'json5')
                    for path in (ROOT / row['project'] / 'examples' / kind).rglob('*')
                    if path.is_file() and path.name != 'index.snbt'}
        check(chapters == files, 'Example list changed')
    print(manifest, len(files), 'matched')
