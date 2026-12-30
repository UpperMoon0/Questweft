"""Extract packet evidence from a completed run, or independently audit the saved CSVs."""
from collections import Counter
import csv
import hashlib
import json
from pathlib import Path
import shutil
import sys

RUNS = ('off-1', 'one-1', 'overlap-1', 'overlap-2', 'one-2', 'off-2')
PLAYERS = ('WeftA', 'WeftB')
DIRECTIONS = ('in', 'out')


def capture(root, target):
    target.mkdir()
    hashes = {}
    for folder in ('seed/mods', 'WeftA/mods', 'WeftB/mods'):
        for path in sorted((root / folder).glob('*.jar')):
            hashes[path.relative_to(root).as_posix()] = hashlib.sha256(path.read_bytes()).hexdigest()
    (target / 'sha256.json').write_text(json.dumps(hashes, indent=2) + '\n')
    for player in PLAYERS:
        lines = (root / (player + '.log')).read_text().splitlines()
        (target / (player + '.txt')).write_text(''.join(line + '\n' for line in lines if
            'Connecting to 127.0.0.1, 25693' in line or 'FTB Quests/]: Read ' in line))
    for name in RUNS:
        out = target / name
        out.mkdir()
        for file in ('samples.csv', 'trace.csv', 'packets.csv', 'payloads.csv'):
            shutil.copy(root / name / file, out / file)
        for file in ('profile.csv', 'scheduler.csv'):
            if (root / name / file).is_file():
                shutil.copy(root / name / file, out)
        lines = (root / (name + '.log')).read_text().splitlines()
        (out / 'events.txt').write_text(''.join(line + '\n' for line in lines if
            'WEFT_' in line or ' joined the game' in line or 'UUID of player Weft' in line))


def rows(path):
    with path.open(newline='') as f:
        return list(csv.DictReader(f))


def audit(path, soak=False):
    length = 3660 if soak else 500
    teams = ['off', 'one', 'overlap'].index(path.name.split('-')[0])
    events = (path / 'events.txt').read_text()
    assert 'WEFT_LOAD_COMPLETE ' + str(teams) in events
    assert 'WEFT_CHUNK_READY ' in events
    if not soak:
        assert 'WEFT_TOTAL 1 4 ' + ('1 4 0' if teams else '0 0 0') in events
    for player in PLAYERS:
        assert events.count(player + ' joined the game') == 1
    samples = rows(path / 'samples.csv')
    trace = rows(path / 'trace.csv')
    packets = rows(path / 'packets.csv')
    payloads = rows(path / 'payloads.csv')
    assert len(samples) == len(trace) == length and len(packets) == length * 2
    counts, custom, channels = {}, Counter(), Counter()
    totals = {p: Counter() for p in PLAYERS}
    phases = {}
    for p in packets:
        player, tick = p['player'], int(p['tick'])
        assert 1 <= tick <= length and player in PLAYERS
        for direction in DIRECTIONS:
            key = tick, player, direction
            assert key not in counts and int(p[direction]) >= 0
            counts[key] = int(p[direction])
            totals[player][direction] += counts[key]
    for row in payloads:
        key = int(row['tick']), row['player'], row['direction']
        n = int(row['count'])
        assert n > 0 and row['channel'] not in ('', 'null')
        custom[key] += n
        assert custom[key] <= counts[key]
        channels[row['direction'] + ' ' + row['channel']] += n
    for player in PLAYERS:
        assert all(totals[player][d] > 0 for d in DIRECTIONS)
    outputs = []
    polls = Counter()
    for i, (sample, reading) in enumerate(zip(samples, trace), 1):
        assert int(sample['tick']) == int(reading['sample']) == i
        assert int(sample['elapsed_ns']) > 0 and int(reading['io_ns']) >= 0
        if i > 1:
            assert int(reading['server_tick']) > int(trace[i - 2]['server_tick'])
        phase = ('baseline' if i <= 10 else 'warmup' if i <= 50 else 'cooldown' if i > length - 10
                 else 'save' if i % 1200 == 271 else 'reload' if i % 1200 == 381 else 'steady')
        assert sample['phase'] == phase and int(sample['players']) == 2
        assert (int(reading['io_ns']) > 0) == (phase in ('save', 'reload'))
        assert int(reading['io_ns']) <= int(sample['elapsed_ns'])
        by_direction = {d: sum(counts[i, p, d] for p in PLAYERS) for d in DIRECTIONS}
        assert int(sample['packets']) == sum(by_direction.values())
        phases.setdefault(phase, Counter()).update(by_direction)
        active = 10 < i <= length - 10
        assert int(sample['teams']) == teams * active
        assert int(sample['subscriptions']) == 16 * teams * active
        polls[int(sample['polls'])] += 1
        assert int(sample['machines']) == 2 * active
        assert int(sample['loaded_chunks']) == int(sample['forced_chunks']) == int(active)
        assert int(reading['rival']) == 0
        if not active:
            assert int(sample['retained']) == int(sample['polls']) == 0
        else:
            physical = int(reading['gravel']), int(reading['iron'])
            assert int(reading['owner_mill']) == physical[0] * bool(teams)
            assert int(reading['owner_factory']) == physical[1] * bool(teams)
            assert int(sample['output']) == sum(physical) - (sum(outputs[-1]) if outputs else 0)
            outputs.append(physical)
    if soak:
        import re
        grids = re.findall(r'WEFT_GRID (\S+) ticks=(\d+) rival=0', events)
        assert Counter(k for k,n in grids if 3400 <= int(n) <= 3640) == Counter({
            'questweft_ae2:online': 2, 'questweft_refined_storage:online': 2})
        if (path/'profile.csv').exists():
            profile = rows(path/'profile.csv')
            assert len(profile) == length and set(profile[0]) == {'sample', 'cpu_ns', 'allocated_bytes', 'gc_ms'}
            assert any(int(row['cpu_ns']) > 0 and int(row['allocated_bytes']) > 0 for row in profile)
            for i,row in enumerate(profile, 1):
                assert int(row['sample']) == i and all(int(n) >= 0 for n in row.values())
        a, b = outputs[-1]
        assert a > 0 and b > 0 and f'WEFT_TOTAL {a} {b} {a} {b} 0' in events
        assert polls[0] == 20 and max(polls) <= 12
        assert all(int(s['polls']) == 12 for s in samples if s['phase'] == 'steady')
        assert [int(s['tick']) for s in samples if s['heap_after_gc_bytes']] == [length - 10, length]
    else:
        assert outputs[-1] == (1, 4)
        assert polls == (Counter({0: 20, 2 * teams + 2: 480}) if teams else Counter({0: 500}))
    return outputs, dict(players=totals, phases=phases, custom=channels, ticks_by_polls=polls, output=outputs[-1])


if __name__ == '__main__':
    if not __debug__:
        raise SystemExit('Assertions required')
    soak = '--soak' in sys.argv
    if soak:
        sys.argv.remove('--soak')
        RUNS = ('overlap-1',)
    target = Path(sys.argv[-1])
    if len(sys.argv) == 3:
        capture(Path(sys.argv[1]), target)
    for player in PLAYERS:
        client = (target / (player + '.txt')).read_text()
        assert client.count('Connecting to 127.0.0.1, 25693') == len(RUNS)
        assert client.count('21 objects') == len(RUNS)
    results = {}
    expected = None
    for name in RUNS:
        output, results[name] = audit(target / name, soak)
        if expected is None:
            expected = output
        assert output == expected, name
    print(json.dumps(results, indent=2))
