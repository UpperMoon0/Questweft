"""Audit the three completed Cloud profiles, retaining paired text and native capture checksums."""
import hashlib
from pathlib import Path
import re
import struct
import sys


def require(ok, message):
    if not ok:
        raise ValueError(message)


def log(root, name):
    return (root / (name + '.log')).read_text(errors='strict').splitlines()


def one(lines, prefix):
    rows = [line for line in lines if line.startswith(prefix)]
    require(len(rows) == 1, (prefix, rows))
    print(rows[0])
    return rows[0]


def capture(root, client, name):
    data = (root / client / 'screenshots' / (name + '.png')).read_bytes()
    require(data.startswith(b'\x89PNG\r\n\x1a\n') and struct.unpack('>II', data[16:24]) == (1280, 800), name)
    print(name + '.png', hashlib.sha256(data).hexdigest())


def passed(root):
    server = log(root, 'server')
    one(server, 'CLIENT26_PASS')
    require(any('required tests passed' in row for row in server), 'GameTest did not pass')
    return server


def editor(author, observer):
    saved = passed(author)
    passed(observer)
    created, loaded = log(author, 'WeftA'), log(observer, 'WeftB')
    one(saved, 'EDIT_PERMISSION ')
    one(created, 'EDIT_RETAINED ')
    for line in created:
        if line.startswith('EDIT_CATALOG '):
            print(line)
    clicks = [line for line in created if line.startswith('EDIT_MENU ')]
    labels = [line.removeprefix('EDIT_MENU ').split(' cursor ')[0] for line in clicks]
    require(labels == [
        'Questweft', 'Items in stock', 'FTB Quests', 'Next Page', 'Previous Page', 'Back',
        'Questweft', 'Next Page', 'Loaded infrastructure',
        'Refined Storage', 'Refined Storage · Storage network online',
        'Refined Storage', 'Next Page', 'Next Page', 'Refined Storage · Disk utilization by type (%)',
    ], labels)
    require('Image' in clicks[0] and 'Image' not in clicks[2], 'Chapter and Add Task menus')
    for line in clicks:
        print(line)
    for name in ['chapter-menu', 'stock-page', 'infrastructure-page', 'missing-provider']:
        capture(author, 'WeftA', name)
    spots = set()
    chapter = (author / 'server/config/ftbquests/quests/chapters/0000000000721001.json5').read_text()
    print("Saved chapter", hashlib.sha256(chapter.encode()).hexdigest())
    for i, metric in enumerate(('questweft:items', 'questweft:infrastructure',
                                'questweft_refined_storage:online', 'questweft_refined_storage:disk_percent')):
        one(created, 'EDIT_REJECTED ' + metric + ' ')
        preview = one(created, f'EDIT_PREVIEW {metric} ').split(' ', 2)[2]
        actual = one(created, f'EDIT_RECEIVED WeftA {metric} ').split(' ', 3)[3]
        received = one(loaded, f'EDIT_RECEIVED WeftB {metric} ').split(' ', 3)[3]
        require(actual == received and received.endswith(preview) and '1200 ticks' in preview, metric)
        placement = one(saved, f'EDIT_SAVED {i} ')
        spots.add(placement.split()[2])
        task_id = int(placement.split("task=")[1])
        require(f'id: "{task_id:016X}"' in chapter and f'type: "{metric}"' in chapter, 'saved task')
        capture(author, 'WeftA', 'objective-' + str(i))
        for phase in (2*i, 2*i+1):
            line = one(loaded, f'EDIT_READING {metric} phase={phase} ')
            progress = int(re.search(r'progress=(\d+)', line).group(1))
            require(progress >= 20 if phase % 2 else progress == 0, line)
    require(len(spots) == 4, 'overlapping placements')
    for item in ('minecraft:bread', 'minecraft:barrel', 'refinedstorage:1k_storage_disk'):
        require(any(line.startswith('EDIT_CATALOG ') and line.endswith(' ' + item) for line in created), item)


def diagnostics(root):
    server = passed(root)
    names = ('missing zero private recovered remote unloaded loaded network offline repaired blocked '
             'unblocked slow smelt other-team other-stock rejoin restored grace expired resumed stale fresh').split()
    teams = set()
    for i, name in enumerate(names):
        client = 'WeftA' if i < 14 else 'WeftB' if i < 16 else 'return'
        begin = one(server, f'DIAG_BEGIN {i} {name} ')
        teams.add(begin.split('team=')[1])
        row = one(log(root, client), 'DIAG_HOVER ' + name + ' ')
        require('Current 59 ' not in row, 'foreign value')
        if name in ('missing', 'private', 'unloaded', 'offline', 'blocked', 'other-team'):
            require('Current ' not in row, 'unexpected disclosure')
        if name in ('slow', 'smelt'):
            require('Last 600 ticks:' in row and 'sustained ticks remaining' in row, row)
        elif name not in ("blocked", "stale"):
            require('of 6000 ticks left' in row, row)
        if name == "stale":
            require("Waiting for a reading" in row and "Current " not in row, row)
        capture(root, client, name)
    require(len(teams) == 2, 'team count')
    for name in ('grace', 'expired', 'resumed'):
        one(server, 'DIAG_GRACE ' + name + ' ')


if __name__ == '__main__':
    if len(sys.argv) not in (3, 4):
        raise SystemExit("Usage: verify.py AUTHOR OBSERVER [DIAGNOSTICS]")
    editor(Path(sys.argv[1]), Path(sys.argv[2]))
    if len(sys.argv) == 4:
        diagnostics(Path(sys.argv[3]))
