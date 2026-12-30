"""Independently check a stopped author/run.py --payment result and export text evidence."""
from gzip import decompress
from hashlib import md5, sha256
from itertools import permutations
from pathlib import Path
from uuid import UUID
import re
import sys
import zlib

if not __debug__:
    raise SystemExit('Run with assertions enabled')
root, out = map(Path, sys.argv[1:])
assert (root/'verified').is_file() and (root/'payment').is_file()
chapter = Path('chapters/000000000071A001.snbt')
saved = (root/'quests-first'/chapter).read_bytes()
assert saved == (root/'quests-restart'/chapter).read_bytes()
terms = saved.decode()
assert 'type: "questweft:hand_in"' in terms and 'count: 3L' in terms and 'output: "minecraft:bread"' in terms
chapter_id, quest, task = re.findall('id: "([0-9A-F]{16})"', terms)
assert chapter_id == '000000000071A001'
world = root/'server/world'
a, b = [UUID(bytes=md5(('OfflinePlayer:Weft'+n).encode()).digest(), version=3) for n in 'AB']
team = (world/'ftbquests'/f'{b}.snbt').read_text()
assert re.search(r'task_progress:\s*\{\s*"?'+task+r'"?:\s*3\s*\}',team)
assert task not in (world/'ftbquests'/f'{a}.snbt').read_text()
data = decompress((world/'playerdata'/f'{b}.dat').read_bytes())
stack = [b'\x01\x00\x05Count\x02', b'\x01\x00\x04Slot\x00', b'\x08\x00\x02id\x00\x0fminecraft:bread']
assert any(b'\x09\x00\x09Inventory\x0a\x00\x00\x00\x01'+b''.join(parts)+b'\x00' in data for parts in permutations(stack))
receipt, = (world/'questweft/hand-ins').glob('*.receipt')
assert receipt.stem == '21795aac-9790-4b7c-94d3-2e3dae000019'
def utf(value):
    raw = str(value).encode()
    return len(raw).to_bytes(2,'big') + raw
body = (b'\0\0\0\1'+utf(receipt.stem)+b'\1'+utf(b)*2+bytes.fromhex(quest+task)
        +utf('minecraft:bread')+(3).to_bytes(4,'big')+bytes(8)+utf('SETTLED'))
assert receipt.read_bytes() == body + zlib.crc32(body).to_bytes(8,'big')
events = []
for name in ['WeftA-first', 'server-first', 'server-restart', 'WeftB-restart']:
    log = (root/(name+'.log')).read_text()
    assert 'Not a registry ops' not in log
    events.extend(name+' '+line for line in log.splitlines() if any(s in line for s in
                  ('WEFT_HAND_IN ', 'WEFT_ID ', 'AUTHOR_PAYMENT ', 'AUTHOR_MEDIA ', 'WEFT_AUTHOR ')))
text = '\n'.join(events)+'\n'
for phase in ('echo','authored','reloaded','reader','after-denial'):
    assert f'WEFT_HAND_IN {phase} task={task} ' in text
assert 'debit=3 remaining=2 replay=0 author=0' in text and 'client progress=3 remaining=2' in text
out.mkdir()
(out/'chapter.snbt').write_bytes(saved)
(out/'reader.snbt').write_text(team)
(out/'events.txt').write_text(text+f'DISK task={task} progress=3 remaining=2 settled=1 CRC32=ok\n')
(out/'mods.sha256').write_text(''.join(sha256(j.read_bytes()).hexdigest()+'  '+str(j.relative_to(root))+'\n'
    for role in ('server','WeftA','WeftB') for j in sorted((root/role/'mods').glob('*.jar'))))
print('Hand-in save, restart, second client, payment and replay verified')
