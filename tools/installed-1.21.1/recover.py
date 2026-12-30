"""Recover a disposable integrated host from an injected post-debit, pre-credit snapshot."""
import json
from pathlib import Path
import re
import shutil
import sys

from play import ID, ORDER, play
from verify import check_world, manifest, receipt, selected

def prepare(seed, core, work):
    # The real player save contains the personal units, debit marker and XP payout.
    # Only replace team credit and the receipt stage, and only in a fresh copy.
    expected = check_world(seed/'saves/world')
    work.mkdir()
    for directory in ['saves', 'mods', 'config']:
        shutil.copytree(seed/directory, work/directory)
    shutil.copyfile(seed/'options.txt', work/'options.txt')
    previous, = (work/'mods').glob('questweft-neoforge-*.jar')
    assert core.name == previous.name
    shutil.copyfile(core, previous)
    world = work/'saves/world'
    before, = (world/'questweft/hand-ins').glob('*.receipt')
    pending = before.with_suffix('.guard')
    assert receipt(pending) == receipt(before)[:-1] + ('PENDING',)
    shutil.copyfile(pending, before)
    team = world/'ftbquests'/(ID + ('.json5' if (world/'players/data').is_dir() else '.snbt'))
    data = team.read_text()
    for field in ['task_progress', 'started', 'completed']:
        data, count = re.subn(r'\b'+field+r':\s*\{[^}]*\}',field+': {}',data)
        assert count == 1
    team.write_text(data)
    assert receipt(before)[-1] == 'PENDING'
    assert before.stem == ORDER
    shutil.copytree(world, work/'injected')
    return expected

def main(profile, seed, core, work, output):
    expected = prepare(seed, core, work)
    inputs = manifest(work)
    play(json.loads((profile/'command.json').read_text()), work, True)
    assert manifest(work) == inputs
    assert check_world(work/'saves/world') == expected
    log = selected(work/'replay.log', [
        'WeftA joined the game', 'Restored the previous hand-in without another payment.',
        'Existing operation. No new payment attempted.', 'Your hand-in: 3 / 3', 'Stopping server'])
    image, = (work/'screenshots').glob('*.png')
    output.mkdir()
    (output/'mods.sha256').write_text(inputs)
    (output/'host.log').write_text(
        'Injected PENDING receipt from guard, empty task progress and completion, preserved host NBT.\n'
        + expected + log)
    shutil.copyfile(image, output/'host.png')
    print(log)

if __name__ == '__main__':
    main(*map(Path, sys.argv[1:]))
