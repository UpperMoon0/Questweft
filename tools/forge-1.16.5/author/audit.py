"""Export disposable run evidence, or check an exported directory with one argument."""
from pathlib import Path
import hashlib
import re
import shutil
import struct
import sys

if not __debug__:
    raise RuntimeError("Run without -O")
root = Path(sys.argv[1])
chapter = '000000000071A001.snbt'
if len(sys.argv) == 3:
    out = Path(sys.argv[2])
    out.mkdir()
    for marker in ('saved', 'verified', 'stop-first', 'stop-restart'):
        assert (root / marker).exists()
    for phase in ('first', 'restart'):
        source = root / ('quests-' + phase) / 'chapters'
        assert list(source.glob('*.snbt')) == [source / chapter]
        shutil.copy(source / chapter, out / (phase + '.snbt'))
    shutil.copy(root / 'cancelled.snbt', out)
    for ledger in (root / 'server/world/ftbquests').glob('*.snbt'):
        shutil.copy(ledger, out)
    if (root / 'WeftA/screenshots/placement.png').is_file():
        shutil.copy(root / 'WeftA/screenshots/placement.png', out)
    for frame in (root / 'WeftB/screenshots').glob('*.png'):
        shutil.copy(frame, out)
    with (out / 'events.txt').open('w') as events:
        for name in ('WeftA-first', 'server-first', 'WeftB-restart', 'server-restart'):
            print('---', name, file=events)
            for line in (root / (name + '.log')).read_text().splitlines():
                if re.search(r'\]: (AUTHOR_|WEFT_)', line):
                    print(line, file=events)
    with (out / 'mods.sha256').open('w') as hashes:
        for jar in sorted((root / 'server/mods').glob('*.jar')):
            print(hashlib.sha256(jar.read_bytes()).hexdigest(), '', jar.name, file=hashes)
    root = out

empty = (root / 'cancelled.snbt').read_text()
assert chapter[:-5] in empty and re.search(r'quests: \[\s*\]', empty) and 'tasks:' not in empty
saved = (root / 'first.snbt').read_bytes()
assert saved == (root / 'restart.snbt').read_bytes()
events = (root / 'events.txt').read_text()
proxy = 'WEFT_PROXY ' in events
extended = 'WEFT_OFFLINE all=0 editor=0' in events
size = 9 if extended else 5
duration = 1200 if extended else 60
below = 'WEFT_BELOW remainingFive=0 editor=0' if extended else 'WEFT_BELOW all=0 editor=0'
for key, count in [('AUTHOR_CANCEL ', 1), ('AUTHOR_SEND ', size), ('AUTHOR_REJECT ', size + 1),
                   ('AUTHOR_MISSING ', 1), ('AUTHOR_PERMISSION ', 1), ('AUTHOR_CAPTURE ', size * 2 + 2 * proxy),
                   (below, 1), ('AUTHOR_COMPLETE ', 1), ('WEFT_AUTHOR verified', 1)]:
    assert events.count(key) == count, key
assert 'bread=5 rpm=16.0 machine=false controller=0 disk=0/1000' in events
assert 'bread=12 rpm=64.0 machine=true controller=1 disk=750/1000' in events
author, reader = [p.read_text() for p in sorted(root.glob('????????-*.snbt'))]
assert 'name: "WeftA"' in author and 'can_edit: true' in author and 'task_progress: { }' in author
assert 'name: "WeftB"' in reader and 'can_edit: false' in reader
ledger = dict(re.findall(r'([A-F0-9]{16}): (\d+)', reader.split('task_progress: {')[1].split('}')[0]))
assert len(ledger) == size
expected = [('questweft:items', 'minecraft:bread', 10), ('questweft_create:rpm', 'create:millstone', 32),
            ('questweft_mekanism:machine_active', 'mekanism:basic_smelting_factory', 1),
            ('questweft_ae2:controller', '', 1), ('questweft_refined_storage:disk_percent', 'refinedstorage:1k_storage_disk', 50)]
if extended:
    expected.extend([('questweft:infrastructure', 'minecraft:barrel', 1), ('questweft_ae2:online', '', 1),
                     ('questweft_refined_storage:online', '', 1), ('questweft_refined_storage:controller', '', 1)])
    offline = 'Network unavailable. Check power and reconnect the device.'
    inactive = ['Current 5 items · Target 10 items', 'Current 16 RPM · Target 32 RPM',
                'Current 0 active machines · Target 1 active machine', 'Current 0 · Target 1',
                'Current 0% · Target 50%', 'No reading. Check the target, filter and input side.', offline, offline, offline]
    active = ['Current 12 items · Target 10 items', 'Current 64 RPM · Target 32 RPM',
              'Current 1 active machine · Target 1 active machine', 'Current 1 · Target 1',
              'Current 75% · Target 50%', 'Current 1 · Target 1', 'Current 1 network · Target 1 network',
              'Current 1 network · Target 1 network', 'Current 1 · Target 1']
rows = saved.decode().split('tasks: [{')
assert len(rows) == size + 1
for i, (metric, target, amount) in enumerate(expected):
    quest = re.findall(r'id: "([A-F0-9]{16})"', rows[i])[-1]
    task = rows[i + 1].split('}]')[0]
    code = re.search(r'id: "([A-F0-9]{16})"', task)[1]
    for field in (f'type: "{metric}"', f'filter: "{target}"', f'threshold: {amount}L', f'duration: {duration}',
                  'scope: "LINKED"', 'aggregation: "SUM"', 'comparison: "MINIMUM"', 'grace: 0'):
        assert field in task, field
    for phase in ('first', 'restart'):
        assert f'AUTHOR_REOPEN {phase} {metric} quest={quest} task={code} ' in events
    for phase in ('authored', 'reloaded', 'after-denial', 'completed'):
        assert f'WEFT_TERMS {phase} {code} {metric} ' in events
    assert f'AUTHOR_HOVER {metric} ' in events
    if extended:
        low = events.split(f'AUTHOR_HOVER {metric} hovered=true progress=0/1200 ')[1].splitlines()[0]
        high = events.split(f'AUTHOR_ABOVE {metric} hovered=true progress=')[1].splitlines()[0]
        assert inactive[i] in low and (i < 5 or 'Current ' not in low)
        assert active[i] in high and 20 <= int(high.split('/1200 ')[0]) < duration
    else:
        assert f'AUTHOR_ABOVE {metric} hovered=true progress=60/60' in events
    samples = [(int(t), int(n)) for t, n in re.findall(fr'WEFT_PROGRESS {code} elapsed=(\d+) progress=(\d+)', events)]
    elapsed, final = samples[-1]
    assert [t for t, _ in samples[:-1]] == list(range(20 if extended else 1, elapsed, 20 if extended else 1))
    assert all(0 <= n <= min(duration, t) for t, n in samples)
    assert elapsed >= duration and final == duration and ledger[code] == str(duration)
    assert f'WEFT_COMPLETE {metric} elapsed={elapsed} progress={duration}' in events
    for stage in ('below', 'above'):
        data = (root / f'{stage}-{i}.png').read_bytes()
        assert data[:8] == b'\x89PNG\r\n\x1a\n' and struct.unpack('>II', data[16:24]) == (800, 480)
    print(metric, code, f'{duration}/{duration} after', elapsed, 'ticks')
if proxy:
    for phase in ('authorized', 'foreign', 'restored'):
        info = events.split('WEFT_PROXY ' + phase + ' ')[1].splitlines()[0]
        assert int(re.search(r'resolutions=(\d+)', info)[1]) > 0
        assert (int(re.search(r'reads=(\d+)', info)[1]) == 0) == (phase == 'foreign')
        same_team = re.search(r'linked=([\w-]+)', info)[1] == re.search(r'owner=([\w-]+)', info)[1]
        assert same_team == (phase != 'foreign')
    denial = events.split('AUTHOR_PROXY proxy-denied questweft:items hovered=true progress=0/1200 ')[1].splitlines()[0]
    assert denial == ('[Items in stock >= 10 items bread for 1200 ticks, 0:00 / 1:00 [0%], '
                      '1200 of 1200 ticks left · Grace remaining 0 ticks, Access blocked. Ask the team owner to check permissions.]')
    assert inactive[0] in events.split('AUTHOR_PROXY proxy-restored questweft:items hovered=true progress=0/1200 ')[1].splitlines()[0]
    for frame in ('proxy-denied.png', 'proxy-restored.png'):
        assert struct.unpack('>II', (root / frame).read_bytes()[16:24]) == (800, 480)
    layouts = re.findall(r'AUTHOR_LAYOUT (\S+) width=400 panel=(\d+)\+(\d+) close=(\d+)\+(\d+) title=(.*)', events)
    assert len(layouts) == 20
    for kind, left, width, close, button, title in layouts:
        assert 0 <= int(left) <= int(close) < int(close) + int(button) <= int(left) + int(width) <= 400
        if kind == expected[2][0]:
            assert title == 'Mekanism machine active'
    assert '>= 1 active machine mekanism:basic_smelting_factory for 1200 ticks' in events.split(
        'AUTHOR_ABOVE questweft_mekanism:machine_active ')[1].splitlines()[0]
    sx, sy = re.search(r'AUTHOR_TREE_SELECT right-click x=(\S+) y=(\S+) entry=Items in stock ', events).groups()
    first_quest = re.findall(r'id: "([A-F0-9]{16})"', rows[0])[-1]
    first_task = re.search(r'id: "([A-F0-9]{16})"', rows[1])[1]
    assert f'AUTHOR_TREE_SYNC quest={first_quest} task={first_task} x={sx} y={sy}' in events
    assert f'x: {sx}d' in rows[0] and f'y: {sy}d' in rows[0]
    x, y = map(int, re.search(r'AUTHOR_MENU_HIT x=(\d+) y=(\d+) hover=true', events).groups())
    w, h = struct.unpack('>II', (root / 'placement.png').read_bytes()[16:24])
    assert 0 < x < w and 0 < y < h
    print('PASS native menu placement, backing denial and repair, 20 panel bounds')
print(f'PASS blank cancel, {size} network tasks, restart, denial, two ledgers, {size * 2} objective frames')
