"""Verify an imported One Minute Factory chapter using the real reader and saved ledger."""
from pathlib import Path
import hashlib
import re
import shutil
import struct
import sys
import zlib

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from absence.audit import CHAPTER, check_initial, mods, snapshot


def check_frame(path):
    '''The reader always captures 800×480 noninterlaced RGBA frames.'''
    data = path.read_bytes()
    assert data[:8] == b'\x89PNG\r\n\x1a\n', path
    offset = 8
    compressed = bytearray()
    while True:
        size, kind = struct.unpack_from('>I4s', data, offset)
        end = offset + 8 + size
        assert end + 4 <= len(data), path
        assert zlib.crc32(data[offset + 4:end]) == struct.unpack_from('>I', data, end)[0], path
        if offset == 8:
            assert kind == b'IHDR'
            assert struct.unpack('>IIBBBBB', data[offset + 8:end]) == (800, 480, 8, 6, 0, 0, 0), path
        if kind == b'IDAT':
            compressed.extend(data[offset + 8:end])
        offset = end + 4
        if kind == b'IEND':
            assert size == 0 and offset == len(data), path
            break
    stride = 1 + 800 * 4
    decoder = zlib.decompressobj()
    pixels = decoder.decompress(compressed, 480 * stride + 1)
    assert decoder.eof and not decoder.unused_data and len(pixels) == 480 * stride, path
    assert all(mode <= 4 for mode in pixels[::stride]), path
    return hashlib.sha256(data).digest()


if not __debug__ or len(sys.argv) not in (2,3):
    raise SystemExit('python3 example.py [RUN] EVIDENCE')
root = Path(__file__).resolve().parents[3]
example = root / 'forge-1.16.5/examples/chapters/000000000071A001.snbt'
out = Path(sys.argv[-1])
if len(sys.argv) == 3:
    run = Path(sys.argv[1])
    assert all((run / name).exists() for name in ('verified','above','stop-restart'))
    out.mkdir()
    shutil.copy(run / 'quests-restart/chapters' / example.name, out)
    for path in (run / 'server/world/ftbquests').glob('*.snbt'):
        shutil.copy(path, out)
    with (out / 'events.txt').open('w') as log:
        for name in ('server','WeftB'):
            for line in (run / (name + '-restart.log')).read_text().splitlines():
                if re.search(r'\]: (WEFT_(AUTHOR|TERMS|ID|COMPLETE|OFFLINE|BELOW|PROXY)|AUTHOR_(REOPEN|ABOVE|HOVER|COMPLETE|PERMISSION)) ', line):
                    print(line, file=log)
    for index in range(9):
        shutil.copy(run / f'WeftB/screenshots/above-{index}.png', out)
    (out/'mods.sha256').write_text(''.join(f'{hashlib.sha256(p.read_bytes()).hexdigest()}  {p.name}\n'
                                          for p in sorted((run / 'server/mods').glob('*.jar'))))
assert (out/example.name).read_bytes() == example.read_bytes()
events = (out/'events.txt').read_text()
assert 'WEFT_AUTHOR verified' in events and 'AUTHOR_PERMISSION non-editor' in events
assert 'AUTHOR_COMPLETE all nine' in events and 'WEFT_OFFLINE all=0' in events
assert 'WEFT_BELOW remainingFive=0' in events
records = snapshot(out)
tasks = check_initial(records)
assert events.count('WEFT_COMPLETE ') == len(tasks)
assert len(mods(out)) == 15
frames = set()
for index, quest in enumerate(records[CHAPTER]['quests']):
    code = quest['tasks'][0]['id'].strip('"')
    metric = tasks[code]
    parent = quest['id'].strip('"')
    assert f'WEFT_TERMS reloaded {code} {metric} ' in events
    assert f'WEFT_TERMS completed {code} {metric} ' in events
    assert f'AUTHOR_REOPEN restart {metric} quest={parent} task={code} LINKED SUM MINIMUM ' in events
    assert f'AUTHOR_HOVER {metric} hovered=true progress=0/1200 ' in events
    assert f'AUTHOR_ABOVE {metric} hovered=true' in events
    assert int(re.search('WEFT_COMPLETE ' + re.escape(metric) + r' elapsed=(\d+) progress=1200$', events, re.M)[1]) >= 1200
    frames.add(check_frame(out / f'above-{index}.png'))
assert len(frames) == len(tasks)
print('PASS chapter loaded, nine server completions, nine client readings, no author credit')
