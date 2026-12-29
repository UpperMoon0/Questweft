"""Audit three dedicated runs and independently check player/team NBT and receipt CRC."""
from pathlib import Path
import hashlib
import runpy
import sys
import zlib

root = Path(sys.argv[1])
read = runpy.run_path(str(Path(__file__).resolve().parents[2] / 'hand-in/audit.py'))['read']
for path in sorted((root / 'mods').glob('*.jar')):
    print(hashlib.sha256(path.read_bytes()).hexdigest(), path.name)
for phase in [1, 2, 3]:
    log = (root / f'{phase}.log').read_text()
    assert f'REPEAT_PASS phase={phase}' in log
    for row in log.splitlines():
        if 'REPEAT_' in row:
            print(row[row.index('REPEAT_'):])
world = root / 'world'
owner = '7bbdb0b1-1967-335b-be5d-3c1a10fe3328'
data = read(world / f'playerdata/{owner}.dat')
bread = sum(item['Count'] for item in data['Inventory'] if item['id'] == 'minecraft:bread')
team = read(world / 'data/ftb_lib/teams/ftbquests/alpha.dat')
disk = bread, data['XpTotal'], team['Tasks'].get('00751003', 0), team.get('ClaimedTeamRewards', [])
assert disk == (2, 14, 0, []), disk
print('Saved bread XP progress claims', disk)
ledger = []
for path in sorted((world / 'questweft/hand-ins').glob('*.receipt')):
    raw = path.read_bytes()
    assert path.stem.encode() in raw and owner.encode() in raw and raw[:-8].endswith(b'SETTLED')
    assert zlib.crc32(raw[:-8]) == int.from_bytes(raw[-8:], 'big')
    assert path.with_suffix('.guard').exists()
    kind, = [key for key in ['minecraft:bread', 'shared_xp'] if key.encode() in raw]
    ledger.append(kind)
    print(path.stem, kind, 'SETTLED')
assert sorted(ledger) == ['minecraft:bread'] * 2 + ['shared_xp'] * 2
