"""Verify the stopped dedicated-server worlds and emit a reviewable log extract."""
from collections import Counter
from pathlib import Path
import hashlib
import os
import runpy
import sys
import zlib

read = runpy.run_path(str(Path(__file__).resolve().parents[1] / 'hand-in/audit.py'))['read']
owner = '7bbdb0b1-1967-335b-be5d-3c1a10fe3328'
full = os.environ.get("FULL") == "true"
for base in sys.argv[1:]:
    for n in (10000, 100000):
        trial = Path(base) / str(n)
        print("Initial receipts", n)
        for jar in sorted((trial / 'mods').glob('*.jar')):
            print(hashlib.sha256(jar.read_bytes()).hexdigest(), jar.name)
        log = (trial / 'startup.log').read_text()
        assert 'BENCH_PASS' in log and '0 blocking receipts' in log
        if 'first_operator_listing' in log:
            assert '0 open hand-in receipts' in log
        for line in log.splitlines():
            if 'Prepared hand-in' in line or 'BENCH_' in line or 'open hand-in receipts' in line:
                print(line)
        world = trial / 'world'
        player = read(world / f'playerdata/{owner}.dat')
        bread = sum(x['Count'] for x in player['Inventory'] if x['id'] == 'minecraft:bread')
        team = read(world / 'data/ftb_lib/teams/ftbquests/alpha.dat')
        state = bread, player['XpTotal'], team['Tasks'].get('00751003', 0), team.get('ClaimedTeamRewards', [])
        assert state == (2, 14, 0, []), state
        ledger = world / 'questweft/hand-ins'
        counts = Counter()
        names = {item.name for item in ledger.iterdir()}
        assert len(names) == 2*(n+3)
        synthetic = 0
        checked = 0
        for name in names:
            if not name.endswith('.receipt'):
                continue
            path = ledger / name
            assert path.stem + '.guard' in names
            if path.stem.startswith('71120000-'):
                synthetic += 1
                if not full and int(path.stem[-12:], 16) not in (1, n//2, n-1):
                    continue
            checked += 1
            pair = []
            for ext, header, stage in [('.receipt', 1, b'SETTLED'), ('.guard', 0x47554152, b'PENDING')]:
                raw = path.with_suffix(ext).read_bytes()
                assert zlib.crc32(raw[:-8]) == int.from_bytes(raw[-8:], 'big'), path
                assert int.from_bytes(raw[:4], 'big') == header and raw[:-8].endswith(stage), path
                assert raw[6:42] == path.stem.encode() and owner.encode() in raw, path
                pair.append(raw[4:-10-len(stage)])
            assert pair[0] == pair[1], path
            kind, = [key for key in ('minecraft:bread', 'shared_xp') if key.encode() in pair[0]]
            counts[kind] += 1
        assert counts == {'minecraft:bread': n+1 if full else 5, 'shared_xp': 2}, counts
        assert synthetic == n-1 and checked == (n+3 if full else 7)
        print('DISK_PASS bread XP progress claims', state, 'total pairs', n+3, 'verified CRC pairs', dict(counts))
