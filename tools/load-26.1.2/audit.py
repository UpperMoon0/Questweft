"""Audit the captured physical ledger, workload, retained entries, save and shutdown files."""
import argparse
import csv
import hashlib
import json
import math
from pathlib import Path
import re
import shutil

ORDER = ('one-1', 'overlap-1', 'off-1', 'overlap-2', 'off-2', 'one-2')
HEAD = ('index,tick,work_ns,save_ns,heap_bytes,subscriptions,previous,readings,searches,owners,bindings,'
        'output_a,output_b,credit_a,credit_b,grid_a,grid_b,furnace_a,furnace_b,tick_ns').split(',')


def require(condition, what):
    if not condition:
        raise ValueError(what)


def digest(path):
    return hashlib.sha256(path.read_bytes()).hexdigest()


def team_file(number):
    return f'00000000-0071-d026-0000-{number:012d}.json5'


def export(raw, out):
    # Export the actual FTB files so that auditing does not require the world or a game.
    out.mkdir()
    for name in ('inputs.sha256', 'runs.txt'):
        shutil.copyfile(raw / name, out / name)
    hashes = (out / 'inputs.sha256').read_text()
    for label in ORDER:
        run = raw / label
        require((run / 'load.csv').read_bytes() == (raw / (label + '.csv')).read_bytes(), label)
        jars = sorted((run / 'mods').glob('*.jar'))
        require(len(jars) == 2 and all(f'{digest(p)}  {p.name}' in hashes for p in jars), label + ' mods')
        shutil.copyfile(run / 'load.csv', out / (label + '.csv'))
        snapshot = run / 'gametestserver/gametestworld/ftbquests'
        for i in (1, 2):
            path = snapshot / team_file(i)
            if path.exists():
                shutil.copyfile(path, out / f'{label}-team{i}.json5')


def percentile(rows, column, percent):
    values = sorted(row[column] for row in rows)
    return round(values[math.ceil(len(values) * percent / 100) - 1] / 1e6, 4)


def audit(out, label):
    active = ('off', 'one', 'overlap').index(label[:-2])
    with (out / (label + '.csv')).open() as stream:
        reader = csv.DictReader(stream)
        require(reader.fieldnames == HEAD, label + ' schema')
        rows = [{k: int(v) for k, v in row.items()} for row in reader]
    require([r['index'] for r in rows] == list(range(-5, 260)) + list(range(270, 280)), label + ' sequence')
    previous = [0, 0]
    for row in rows:
        n = row['index']
        name = f'{label} tick {n}'
        running = active if 0 <= n < 260 else 0
        require(row['tick'] == rows[0]['tick'] + n + 5, name + ' server gap')
        require(row['tick_ns'] >= row['save_ns'] + row['work_ns'] >= 0 and row['tick_ns'] > 0,
                name + ' time')
        require(row['heap_bytes'] > 0 and row['work_ns'] >= 0 and row['save_ns'] >= 0, name + ' invalid metrics')
        require((row['save_ns'] > 0) == (n == 230), name + ' save')
        for k, multiplier in [('subscriptions', 16), ('previous', 16 if n else 0), ('searches', 1),
                              ('readings', 4), ('owners', 3), ('bindings', 1)]:
            require(row[k] == running * multiplier, name + ' ' + k)
        for i, suffix in enumerate(('a', 'b')):
            count = row['output_' + suffix]
            if n < 260:
                require(previous[i] <= count <= 1 and (n < 220 or count == 1)
                        and (n >= 0 or count == 0), name + ' output ' + suffix)
                previous[i] = count
            else:
                require(count == -1, name + ' removed machine')
            require(row['credit_' + suffix] == (previous[i] if i < active else 0), name + ' credit ' + suffix)
            expected = max(1, min(n + 1, 260) // 20 * 20) if i < active and n >= 0 else 0
            require(row['grid_' + suffix] == row['furnace_' + suffix] == expected, name + ' sustained ' + suffix)
    for i in (1, 2):
        path = out / f'{label}-team{i}.json5'
        require(path.exists() == (i <= active), label + ' saved team ' + str(i))
        if not path.exists():
            continue
        source = path.read_text()
        require(f'uuid: "{team_file(i)[:-6].replace("-", "")}"' in source, label + ' saved UUID')
        body = source.split('task_progress: {', 1)[1].split('}', 1)[0]
        progress = re.findall(r'"(\d+)": (\d+)', body)
        expected = {'51004': '1', **{str(51100 + j): '260' for j in range(16)}}
        require(len(progress) == 17 and dict(progress) == expected, label + ' persisted task totals')
    steady = [r for r in rows if 40 <= r['index'] < 260 and r['index'] != 230]
    peak = max(steady, key=lambda r: r['tick_ns'])
    return dict(rows=len(rows), steady=len(steady), subscriptions=active * 16,
                produced=2, credited=active, tick_ms={f'p{p}': percentile(steady, 'tick_ns', p)
                for p in (50, 95, 99, 100)}, worst_index=peak['index'],
                over50=sum(r['tick_ns'] > 50_000_000 for r in steady),
                submit_p50_ms=percentile(steady, 'work_ns', 50),
                save_ms=round(rows[235]['save_ns'] / 1e6, 3),
                heap_mib=[round(n / (2 ** 20), 2) for n in
                          (rows[4]['heap_bytes'], max(r['heap_bytes'] for r in rows), rows[-1]['heap_bytes'])])


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument('results', type=Path)
    parser.add_argument('--export-from', type=Path)
    args = parser.parse_args()
    out = args.results
    if args.export_from:
        export(args.export_from, out)
    log = (out / 'runs.txt').read_text()
    lines = log.splitlines()
    require(len(lines) == 24, 'GameTest logs')
    for i, label in enumerate(ORDER):
        teams = ('off', 'one', 'overlap').index(label[:-2])
        _, position, status, result = lines[4 * i:4 * i + 4]
        require(position.startswith('LOAD26 area=') and position.endswith(f' teams={teams} seed=0')
                and status == f'LOAD26 passed teams={teams}' and 'All 2 required tests passed' in result,
                label + ' GameTest logs')
        x, y, z, x2, y2, z2 = map(int, position.split('area=')[1].split(' teams=')[0].split())
        require((x2-x, y2-y, z2-z) == (3, 1, 1), label + ' region geometry')
    require([s for s in log.splitlines() if s in ORDER] == list(ORDER), 'run order')
    require(digest(Path(__file__).with_name('Load.java')) + '  Load.java' in (out / 'inputs.sha256').read_text(),
            'fixture changed')
    results = {label: audit(out, label) for label in ORDER}
    text = json.dumps(results, indent=2) + '\n'
    if args.export_from:
        (out / 'summary.json').write_text(text)
    require((out / 'summary.json').read_text() == text, 'summary differs')
    print('Verified six runs, 1650 tick samples and six persisted teams')


if __name__ == '__main__':
    main()
