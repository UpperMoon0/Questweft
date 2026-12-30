"""Check the paused worlds independently of server output."""
from pathlib import Path
import re
import sys
import zlib

sys.path.insert(0, str(Path(__file__).resolve().parents[1] / 'recovery-26.1.2'))
from audit import Reader, uid, team


def stock(path):
    region = (path / 'r.0.0.mca').read_bytes()
    offset = 4096 * int.from_bytes(region[:3], 'big')
    size = int.from_bytes(region[offset:offset+4], 'big')
    assert offset >= 8192 and region[offset+4] == 2
    data = Reader(zlib.decompress(region[offset+5:offset+4+size]))
    assert data.unpack('B') == 10 and data.string() == ''
    entities = data.nbt(10)['block_entities']
    assert not data.read()
    barrel, = [b for b in entities if (b['x'], b['y'], b['z']) == (0, 100, 0)]
    assert barrel['id'] == 'minecraft:barrel'
    item, = barrel['Items']
    assert item['Slot'] == 0 and item['id'] == 'minecraft:bread'
    return item['count']


def provider(path, before=0):
    raw = path.read_bytes()
    data = Reader(raw)
    assert data.unpack('i') == 1 and data.string() == path.stem
    assert data.unpack('B') == 0 and data.string() == identity
    assert data.unpack('q') == task - 1 and data.unpack('q') == task
    assert data.string() == 'minecraft:bread' and data.unpack('i') == 1 and data.unpack('q') == before
    stage = data.string()
    assert data.unpack('q') == zlib.crc32(raw[:-8]) and not data.read()
    return stage


def progress(path, amount):
    file, = (path / 'ftbquests').glob(identity + '.*')
    if file.suffix == '.json5':
        team(path, identity, {task: amount} if amount else {}, None)
    else:
        assert file.suffix == '.snbt'
        data = file.read_text()
        assert 'uuid: "' + identity.replace('-', '') + '"' in data
        assert re.search(r'claimed_rewards:\s*\{\s*\}', data)
        body = re.search(r'task_progress:\s*\{([^}]*)\}', data)[1].strip()
        assert body == (f'{task:016x}: {amount}L' if amount else ''), body


identity = uid('OfflinePlayer:WeftA')
task = 0x751003
lost, paid = uid('lost'), uid('paid')
history = [lost+' initial 8', lost+' removed 7', lost+' restored 8', paid+' removed 7']
if __name__ == '__main__':
    for step in range(4):
        path = Path(sys.argv[1]) / f'save{step}'
        expected = {lost: 'VOID' if step else 'PENDING'}
        if step:
            expected[paid] = 'CREDITED' if step == 1 else 'SETTLED'
        directory = path / 'questweft/hand-ins'
        for extension in ['receipt', 'guard']:
            rows = {p.stem: provider(p) for p in directory.glob('*.' + extension)}
            assert rows == (expected if extension == 'receipt' else dict.fromkeys(expected, 'PENDING')), rows
        assert (path / 'provider.log').read_text().splitlines() == (history if step else history[:2])
        assert stock(path) == 7
        progress(path, int(step > 0))
        print(f'DISK step={step} bread=7 progress={int(step > 0)} ledger={4 if step else 2} receipts={expected}')
