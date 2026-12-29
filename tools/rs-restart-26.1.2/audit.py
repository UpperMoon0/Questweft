"""Independently check every retained RS sample and final persisted FTB totals."""
import argparse
from collections import namedtuple
import hashlib
import json
from pathlib import Path
import re
import shutil
from uuid import UUID

BRANCHES = ('control', 'clean', 'crash')
Row = namedtuple('Row', 'phase tick uptime disk task state iron nuggets held_iron held_out delivered stone jobs crafts '
                         'rival_jobs rival_crafts stored attempts')
OWNER_FILE = '00000000-0000-659c-0000-000000000001.json5'


def require(ok, what):
    if not ok:
        raise ValueError(what)


def records(source, target):
    lines = [line for line in source.read_text(errors='replace').splitlines() if line.startswith('RS26')]
    target.write_text('\n'.join(lines) + '\n')


def phases(mode):
    return [mode] + ([] if mode == 'control' else ['resume']) + ['verify']


def export(root, dest):
    dest.mkdir()
    records(root / 'seed.log', dest / 'seed.txt')
    shutil.copyfile(root / 'checkpoint-crash.json5', dest / 'checkpoint-crash.json5')
    files = [*sorted((root / 'mods').glob('*.jar')), Path(__file__).with_name('Restart.java')]
    (dest / 'inputs.sha256').write_text(''.join(
        hashlib.sha256(p.read_bytes()).hexdigest() + '  ' + p.name + '\n' for p in files))
    for mode in BRANCHES:
        run = root / mode
        for ext in ['exits.txt', 'seed.sha256']:
            shutil.copyfile(run / ext, dest / f'{mode}-{ext}')
        for phase in phases(mode):
            records(run / f'{phase}.log', dest / f'{mode}-{phase}.txt')
        teams = run / 'world/ftbquests'
        require(sorted(p.name for p in teams.glob('*.json5')) == [OWNER_FILE], mode + ' unexpected saved team')
        shutil.copyfile(teams / OWNER_FILE, dest / f'{mode}-owner.json5')


def parse(path, phase):
    rows = []
    markers = {}
    for line in path.read_text().splitlines():
        if line.startswith('RS26_'):
            require(line not in markers, 'duplicate event ' + line)
            markers[line] = len(rows)
            continue
        cells = line.split()
        require(len(cells) == len(Row._fields) + 1 and cells[:2] == ['RS26', phase], 'bad record ' + line)
        row = Row(phase, *map(int, cells[2:4]), *cells[4:7], *map(int, cells[7:]))
        require(row.tick > 0 and row.uptime > 0 and row.attempts == len(rows) + 1, 'invalid clock')
        if rows:
            require(row.tick == rows[-1].tick + 1 and row.uptime == rows[-1].uptime + 1, 'network sample gap')
        require(min(row[6:]) >= 0 and row.stored == row.iron + row.nuggets, 'physical disk mismatch')
        require(row.rival_jobs == row.rival_crafts == 0, 'rival credited')
        require(9 * (row.iron + row.held_iron) + row.nuggets + row.held_out + row.delivered == 81,
                'iron or nuggets lost or duplicated')
        require(9 * row.crafts == row.nuggets + row.held_out + row.delivered, 'wrong internal craft count')
        require(row.stone in (1600, 1728) and (row.stone == 1600 or row.delivered == 0), 'blocked barrel changed')
        if row.task == '-':
            require(row.state == 'idle' and row.held_iron == row.held_out == 0, 'idle state inconsistent')
            if phase == 'seed':
                require(row.jobs == row.crafts == 0 and row.iron == 9 and row.stone == 1728, 'invalid seed')
            else:
                require(row.jobs == 1 and row.crafts == 9, 'missing or duplicate root credit')
        else:
            require(row.state in ('READY', 'RUNNING') and row.jobs == 0 and row.stone == 1728,
                    'unexpected cancellation, active job credited, or barrel opened early')
        rows.append(row)
    require(rows, f'no ledger {path}')
    return rows, markers


def audit(root, mode, disk):
    expected_exits = [p + (' 71' if p == 'crash' else ' 0') for p in phases(mode)]
    require((root / f'{mode}-exits.txt').read_text().splitlines() == expected_exits, 'wrong exit')
    timeline = []
    summary = {}
    for phase in phases(mode):
        rows, markers = parse(root / f'{mode}-{phase}.txt', phase)
        summary[phase] = dict(samples=len(rows), uptime_first=rows[0].uptime, uptime_last=rows[-1].uptime)
        require(all(row.disk == disk for row in rows), 'disk replaced')
        expected = {'RS26_SUBMITTED', 'RS26_CHECKPOINT'} if phase == mode else set()
        if phase in ('control', 'resume'):
            expected.add('RS26_DELIVERED')
            require(markers.get('RS26_DELIVERED') == len(rows), 'delivery not final')
        require(set(markers) == expected, 'unexpected submission or checkpoint')
        first = rows[0]
        if phase == mode:
            require(markers['RS26_SUBMITTED'] == 0 and first.state == 'READY' and first.iron == 9, 'start')
            task = str(UUID(first.task))
            checkpoint = markers['RS26_CHECKPOINT']
            require(checkpoint > 0 and (mode == 'control' or checkpoint == len(rows)), 'wrong checkpoint')
            saved = rows[checkpoint - 1]
            require(saved.state == 'RUNNING' and saved.held_iron == 7 and saved.nuggets == 18 and saved.crafts == 2,
                    'wrong pending checkpoint')
            summary['task'] = task
        elif phase == 'resume':
            require(first.state == 'RUNNING' and first.task == task, 'active order missing on resume')
            summary[phase]['first_crafts'] = first.crafts
        else:
            require(len(rows) == 25 and all(r.delivered == 81 and r.stored == 0 for r in rows),
                    'delivery changed after restart')
        for row in rows:
            if timeline:
                prev = timeline[-1]
                require(row.crafts >= prev.crafts and row.delivered >= prev.delivered and row.jobs >= prev.jobs
                        and row.stone <= prev.stone, 'progress reversed')
            require(row.task == '-' or row.task == task, 'task identity changed')
            timeline.append(row)
    blocked = sum(r.jobs == 1 and r.nuggets == 81 and r.stone == 1728 for r in timeline)
    require(blocked >= 15, 'insufficient full-barrel retries')
    owner = (root / f'{mode}-owner.json5').read_text()
    body = owner.split('task_progress: {', 1)[1].split('}', 1)[0]
    require('uuid: "000000000000659c0000000000000001"' in owner and
            sorted(re.findall(r'"(\d+)": (\d+)', body)) == [('62004', '1'), ('62005', '9')], 'saved totals')
    summary.update(blocked=blocked, delivered=timeline[-1].delivered, crafts=timeline[-1].crafts,
                   jobs=timeline[-1].jobs, rival=timeline[-1].rival_jobs)
    return summary


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument('results', type=Path)
    parser.add_argument('--export-from', type=Path)
    args = parser.parse_args()
    root = args.results
    if args.export_from:
        export(args.export_from, root)
    source = Path(__file__).with_name('Restart.java')
    require(hashlib.sha256(source.read_bytes()).hexdigest() + '  Restart.java' in (root / 'inputs.sha256').read_text(),
            'fixture changed')
    seed, markers = parse(root / 'seed.txt', 'seed')
    require(len(seed) == 1 and not markers, 'seed state')
    disk = str(UUID(seed[0].disk))
    digests = {(root / f'{mode}-seed.sha256').read_text().strip() for mode in BRANCHES}
    require(len(digests) == 1 and re.fullmatch('[a-f0-9]{64}', next(iter(digests))), 'different seed inputs')
    checkpoint = (root / 'checkpoint-crash.json5').read_text().split('task_progress: {', 1)[1].split('}', 1)[0]
    require(re.findall(r'"(\d+)": (\d+)', checkpoint) == [('62005', '2')], 'unexpected FTB crash checkpoint')
    summary = {mode: audit(root, mode, disk) for mode in BRANCHES}
    text = json.dumps(dict(disk=disk, runs=summary), indent=2) + '\n'
    if args.export_from:
        (root / 'summary.json').write_text(text)
    require((root / 'summary.json').read_text() == text, 'recorded summary differs')
    print('Verified the same disk, 81 deliveries, nine internal operations, one job and no rival credit in each run')


if __name__ == '__main__':
    main()
