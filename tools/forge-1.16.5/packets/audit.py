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
        lines = (root / (name + '.log')).read_text().splitlines()
        (out / 'events.txt').write_text(''.join(line + '\n' for line in lines if
            'WEFT_' in line or ' joined the game' in line or 'UUID of player Weft' in line))


def rows(path):
    with path.open(newline='') as f:
        return list(csv.DictReader(f))


def audit(path):
    teams = ['off', 'one', 'overlap'].index(path.name.split('-')[0])
    events = (path / 'events.txt').read_text()
    assert 'WEFT_LOAD_COMPLETE ' + str(teams) in events
    assert 'WEFT_CHUNK_READY ' in events
    assert 'WEFT_TOTAL 1 4 ' + ('1 4 0' if teams else '0 0 0') in events
    for player in PLAYERS:
        assert events.count(player + ' joined the game') == 1
    samples = rows(path / 'samples.csv')
    trace = rows(path / 'trace.csv')
    packets = rows(path / 'packets.csv')
    payloads = rows(path / 'payloads.csv')
    assert len(samples) == len(trace) == 500 and len(packets) == 1000
    counts, custom, channels = {}, Counter(), Counter()
    totals = {p: Counter() for p in PLAYERS}
    phases = {}
    for p in packets:
        player, tick = p['player'], int(p['tick'])
        assert 1 <= tick <= 500 and player in PLAYERS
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
        phase = ('baseline' if i <= 10 else 'warmup' if i <= 50 else 'cooldown' if i > 490
                 else 'save' if i == 271 else 'reload' if i == 381 else 'steady')
        assert sample['phase'] == phase and int(sample['players']) == 2
        by_direction = {d: sum(counts[i, p, d] for p in PLAYERS) for d in DIRECTIONS}
        assert int(sample['packets']) == sum(by_direction.values())
        phases.setdefault(phase, Counter()).update(by_direction)
        active = 10 < i <= 490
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
    assert outputs[-1] == (1, 4)
    assert polls == (Counter({0: 20, 2 * teams + 2: 480}) if teams else Counter({0: 500}))
    return outputs, dict(players=totals, phases=phases, custom=channels, ticks_by_polls=polls, output=outputs[-1])


if __name__ == '__main__':
    if not __debug__:
        raise SystemExit('Assertions required')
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
        output, results[name] = audit(target / name)
        if expected is None:
            expected = output
        assert output == expected, name
    print(json.dumps(results, indent=2))
