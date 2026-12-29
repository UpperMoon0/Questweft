"""Export one Forge 1.16.5 author run or verify a previously exported directory."""
import hashlib
from pathlib import Path
import re
import shutil
import struct
import sys

CHAPTER = '000000000071A001'
FRAMES = {'menu-last.png', 'menu-first.png', 'placement.png', 'draft.png',
          'cancel-action.png', 'cancelled.png', 'saved.png', 'add-task.png'}
METRICS = ['questweft:items', 'questweft_create:rpm', 'questweft_mekanism:machine_active',
           'questweft_ae2:controller', 'questweft_refined_storage:disk_percent',
           'questweft:infrastructure', 'questweft_ae2:online', 'questweft_refined_storage:online',
           'questweft_refined_storage:controller']


def hashes(files):
    return ''.join(f'{hashlib.sha256(p.read_bytes()).hexdigest()}  {p.name}\n' for p in sorted(files))


def export(run, out):
    for marker in ('cancelled', 'authored', 'saved', 'stop-first'):
        assert (run / marker).is_file(), marker
    chapters = run / 'quests-first/chapters'
    chapter = chapters / (CHAPTER + '.snbt')
    assert list(chapters.glob('*.snbt')) == [chapter]
    assert 'guiScale:2' in (run / 'WeftA/options.txt').read_text().splitlines()
    out.mkdir()
    shutil.copy(chapter, out / 'first.snbt')
    shutil.copy(run / 'cancelled.snbt', out)
    for frame in (run / 'WeftA/screenshots').glob('*.png'):
        shutil.copy(frame, out)
    with (out / 'events.txt').open('w', encoding='utf-8') as events:
        for name in ('WeftA-first', 'server-first'):
            print('---', name, file=events)
            for line in (run / (name + '.log')).read_text(encoding='utf-8').splitlines():
                if re.search(r'\]: (AUTHOR_|WEFT_)', line):
                    print(line, file=events)
    (out / 'mods.sha256').write_text(hashes((run / 'server/mods').glob('*.jar')))
    (out / 'evidence.sha256').write_text(hashes(out.iterdir()))


def verify(root):
    files = [root / name for name in FRAMES | {'first.snbt', 'cancelled.snbt', 'events.txt', 'mods.sha256'}]
    assert (root / 'evidence.sha256').read_text() == hashes(files), 'Evidence hash mismatch'
    jars = (root / 'mods.sha256').read_text().splitlines()
    assert all(re.fullmatch(r'[0-9a-f]{64}  .+\.jar', line) for line in jars)
    assert any(line.endswith('  disposable-only.jar') for line in jars)
    assert {p.name for p in root.glob('*.png')} == FRAMES
    sizes = set()
    for frame in FRAMES:
        data = (root / frame).read_bytes()
        assert data.startswith(b'\x89PNG\r\n\x1a\n') and data.endswith(b'IEND\xaeB\x60\x82'), frame
        sizes.add(struct.unpack('>II', data[16:24]))
    assert len(sizes) == 1
    width, height = sizes.pop()
    assert (width, height) in ((800, 480), (1440, 900))
    events = (root / 'events.txt').read_text(encoding='utf-8')
    captures = re.findall(r'AUTHOR_MENU_CAPTURE .*?([\w-]+\.png)$', events, re.M)
    assert sorted(captures) == sorted(FRAMES), captures
    rows = re.findall(r'AUTHOR_MENU_ROWS tree=(true|false) rows=(\d+) other=(\d+) height=(\d+) content=(\d+)', events)
    # AuthorClient.checkMenu removes every registered task title once before emitting this marker.
    assert len(rows) == 3 and rows[0] == rows[1] and rows[0][0] == 'true' and rows[2][0] == 'false', rows
    tree, native, visible, content = map(int, rows[0][1:])
    add, other, add_visible, add_content = map(int, rows[2][1:])
    assert 0 < native == other < add < tree
    assert visible == add_visible == height // 2 - 8 and visible < add_content < content
    edges = re.findall(r'AUTHOR_MENU_EDGE step=(\d+) title=(.+?) scroll=([\d.]+) wheel=(\d+)', events)
    assert [e[0] for e in edges] == ['2', '3', '10'], edges
    bottom, top, last = edges
    assert bottom[1] != top[1]
    # The edge row can be entirely visible with up to three inset pixels still outside.
    assert 0 <= content - visible - float(bottom[2]) <= 3 and 0 <= float(top[2]) <= 3
    assert 0 <= add_content - add_visible - float(last[2]) <= 3
    assert 0 < int(bottom[3]) < int(top[3]) < int(last[3])
    assert re.findall(r'AUTHOR_TREE_PASS captures=8 wheel=(\d+)', events) == [last[3]]
    assert events.count('AUTHOR_MENU_TRACK top') == 1
    assert re.findall(r'AUTHOR_MENU_ACTION (\w+) ', events) == ['cancel', 'accept']
    hits = re.findall(r'AUTHOR_MENU_HIT x=(\d+) y=(\d+) hover=true scroll=([\d.]+)', events)
    assert len(hits) == events.count('AUTHOR_MENU_HIT ') == 2
    for x, y, scroll in hits:
        assert 0 <= int(x) < width // 2 and 0 <= int(y) < height // 2
        assert 0 <= float(scroll) <= content - visible
    clicks = re.findall(r'AUTHOR_TREE_SELECT right-click x=(\S+) y=(\S+) cancel=(true|false)', events)
    assert [p[2] for p in clicks] == ['true', 'false']
    assert all((float(x), float(y)) != (0, 0) for x, y, _ in clicks)
    x, y, _ = clicks[1]
    empty = (root / 'cancelled.snbt').read_text()
    assert f'id: "{CHAPTER}"' in empty and re.search(r'quests: \[\s*\]', empty) and 'tasks:' not in empty
    assert events.count('AUTHOR_CANCEL ') == 1 and 'AUTHOR_CANCEL questweft:items ' in events
    assert re.findall(r'AUTHOR_SEND (\S+) ', events) == METRICS
    for flag in ('WEFT_AUTHOR cancelled', 'WEFT_AUTHOR authored', 'WEFT_AUTHOR saved'):
        assert events.count(flag) == 1, flag
    saved = (root / 'first.snbt').read_text()
    assert f'id: "{CHAPTER}"' in saved and saved.count('tasks:') == len(METRICS)
    assert re.findall(r'type: "([^"]+)"', saved) == METRICS
    ids = re.findall(r'id: "([A-F0-9]{16})"', saved)
    assert ids[0] == CHAPTER and len(set(ids)) == len(ids) == 1 + 2 * len(METRICS)
    for metric, quest, task in zip(METRICS, ids[1::2], ids[2::2]):
        assert f'AUTHOR_REOPEN first {metric} quest={quest} task={task} LINKED SUM MINIMUM ' in events
        assert f'WEFT_TERMS authored {task} {metric} ' in events
    first, stock = saved.split('tasks: [{', 1)
    assert f'x: {x}d' in first and f'y: {y}d' in first
    for field in ('filter: "minecraft:bread"', 'threshold: 10L', 'duration: 1200', 'scope: "LINKED"'):
        assert field in stock.split('}]', 1)[0]
    sync = f'AUTHOR_TREE_SYNC quest={ids[1]} task={ids[2]} x={x} y={y}'
    assert events.count('AUTHOR_TREE_SYNC ') == 1 and any(line.endswith(sync) for line in events.splitlines())
    print(f'PASS {width}x{height} scale 2, {tree}/{add} rows, {native} native tasks, {last[3]} wheel events')
    print(f'PASS eight frames, empty cancel, nine saved tasks, {sync}')


if __name__ == '__main__':
    if not __debug__ or len(sys.argv) not in (2, 3):
        raise SystemExit('Use python3 menu_audit.py [run] export without -O')
    destination = Path(sys.argv[-1])
    if len(sys.argv) == 3:
        export(Path(sys.argv[1]), destination)
    verify(destination)
