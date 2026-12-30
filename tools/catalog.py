"""Render a pack author's compatibility table from a workspace of independent checkouts."""
import json
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
TARGETS = ['forge-1.12.2', 'forge-1.16.5', 'forge-1.20.1', 'neoforge-1.21.1', 'neoforge-26.1.2']
MODULES = {'Questweft': 'parity', 'Questweft-Create': 'tasks', 'Questweft-Mekanism': 'COMPATIBILITY',
           'Questweft-AE2': 'tasks', 'Questweft-Refined-Storage': 'tasks'}


def catalog(repo, version):
    target = ROOT / repo / version
    if not target.is_dir():
        if version == 'neoforge-26.1.2' and repo in ('Questweft-Create', 'Questweft-AE2', 'Questweft-Mekanism'):
            return None
        raise FileNotFoundError(target)
    source, = target.glob('src/main/resources/assets/*/lang/en_us.*')
    text = source.read_text(encoding='utf8')
    entries = json.loads(text) if source.suffix == '.json' else dict(
        line.split('=', 1) for line in text.splitlines() if '=' in line and not line.startswith('#'))
    tasks = {key[len('ftbquests.task.'):].replace('.', ':', 1): label
             for key, label in entries.items() if key.count('.') == 3 and key.startswith('ftbquests.task.questweft')}
    if not tasks or any(not label.strip() for label in tasks.values()):
        raise ValueError(f'Empty or unlabeled catalog in {source}')
    return tasks


def render():
    print('# Questweft task index\n')
    print('This index lists English task labels from the preview source trees. Optional dependencies can '
          'change registration. A shared ID can have different units or filters across Minecraft versions. '
          'Follow each adapter guide before porting a quest. A dash indicates an absent label. '
          'N/A indicates an unavailable build. For acceptance status see the validation report.\n')
    seen = {version: set() for version in TARGETS}
    for module, guide in MODULES.items():
        versions = {v: catalog(module, v) for v in TARGETS}
        for version, labels in versions.items():
            if not labels:
                continue
            if seen[version].intersection(labels):
                raise ValueError(f'Conflicting task IDs for {module} on {version}')
            seen[version].update(labels)
        page = ROOT / module / 'docs' / (guide + '.md')
        if not page.is_file():
            raise FileNotFoundError(page)
        print(f'## [{module}](https://github.com/UpperMoon0/{module}/blob/feat/initial-implementation/docs/{guide}.md)\n')
        print('| Task ID | Label on latest listed build | 1.12.2 | 1.16.5 | 1.20.1 | 1.21.1 | 26.1.2 |')
        print('|---|---|---|---|---|---|---|')
        for key in sorted(set().union(*(v for v in versions.values() if v))):
            label = next(v[key] for v in reversed(list(versions.values())) if v and key in v)
            flags = ['N/A' if v is None else 'Yes' if key in v else '—' for v in versions.values()]
            print('| `' + key + '` | ' + label.replace('|', '&#124;') + ' | ' + ' | '.join(flags) + ' |')
        print()
    print('## Catalog totals\n')
    for version, ids in seen.items():
        print(f'- {version} — {len(ids)} task labels')


if __name__ == '__main__':
    import argparse
    from contextlib import redirect_stdout
    from io import StringIO

    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--check', action='store_true', help='fail if the committed task index differs')
    if parser.parse_args().check:
        with redirect_stdout(StringIO()) as result:
            render()
        if result.getvalue() != (ROOT / 'Questweft/docs/task-index.md').read_text(encoding='utf8'):
            raise SystemExit('Regenerate docs/task-index.md from the five matching checkouts')
    else:
        render()
