"""Read only the trusted fixture's saved chunk and owner ledger on each side of recovery."""
from collections import Counter
import hashlib
from io import BytesIO
from pathlib import Path
import re
import struct
import sys
import zlib


def decode_chunk(raw):
    stream = BytesIO(raw)

    def number(fmt):
        return struct.unpack('>' + fmt, stream.read(struct.calcsize('>' + fmt)))[0]

    def string():
        return stream.read(number('H')).decode('utf-8', 'replace')

    def value(kind):
        if 1 <= kind <= 6:
            return number('bhiqfd'[kind - 1])
        if kind == 8:
            return string()
        if kind == 9:
            child = number('B')
            return [value(child) for _ in range(number('i'))]
        if kind == 10:
            data = {}
            while True:
                child = number('B')
                if child == 0:
                    return data
                key = string()
                data[key] = value(child)
        return stream.read({7: 1, 11: 4, 12: 8}[kind] * number('i'))

    assert number('B') == 10
    string()
    return value(10)['Level']


def check(root, after):
    region = (root / 'world/region/r.3.3.mca').read_bytes()
    sector = int.from_bytes(region[528:531], 'big') * 4096
    length = int.from_bytes(region[sector:sector+4], 'big')
    assert region[sector+4] == 2
    data = zlib.decompress(region[sector+5:sector+4+length])
    chunk = decode_chunk(data)
    assert (chunk['xPos'], chunk['zPos']) == (100, 100)
    print('after' if after else 'before', 'LastUpdate', chunk['LastUpdate'])
    print('region', hashlib.sha256(region).hexdigest(), 'chunk', hashlib.sha256(data).hexdigest())
    tiles = {(t['x'], t['y'], t['z']): t for t in chunk['TileEntities']}
    assembler = tiles[1607, 106, 1605]
    cell = tiles[1604, 106, 1605]['inv']['item0']['tag']
    slot = assembler['inv']['item0']
    assert 'myPlan' not in assembler and 'pushDirection' not in assembler
    if after:
        assert not slot and cell.get('ic', 0) == 0, (slot, cell)
    else:
        assert cell['ic'] == cell['#0']['cnt'] == 7 and cell['#0']['is']['id'] == 'minecraft:oak_log'
        assert slot['id'] == 'minecraft:oak_log' and slot['Count'] == 1
    items = Counter()
    for stack in tiles[1605, 105, 1606]['Items']:
        items[stack['id']] += stack['Count']
    assert items == ({'minecraft:stick': 64, 'minecraft:iron_nugget': 81} if after else {'minecraft:stone': 1728}), items
    file = root / 'world/ftbquests/7bbdb0b1-1967-335b-be5d-3c1a10fe3328.snbt'
    ledger = dict(re.findall(r'([A-F0-9]{16}): (\d+)', file.read_text().split('task_progress: {')[1].split('}')[0]))
    assert ledger == {'0000000000752006': '1', **({'0000000000752005': '1'} if after else {})}
    print('ME count', cell.get('ic', 0), 'assembler slot 0', slot, 'barrel', dict(items), 'owner', ledger)


if __name__ == '__main__':
    if not __debug__:
        raise RuntimeError('Disable Python optimizations')
    check(Path(sys.argv[1]), False)
    check(Path(sys.argv[2]), True)
