"""Verify native FTB saves before exporting a stopped --selectors run."""
from pathlib import Path
from hashlib import md5, sha256
from uuid import UUID
import re
import sys
from zipfile import ZipFile

if not __debug__:
    raise SystemExit("Run with assertions enabled")
root, out, old = map(Path, sys.argv[1:])
assert (root/'verified').exists() and (root/'selectors').exists()
chapter = 'chapters/000000000071A001.snbt'
data = (root/'quests-first'/chapter).read_bytes()
assert data == (root/'quests-restart'/chapter).read_bytes()
events, hashes = [], []
for role in ['WeftA-first','server-first','server-restart','WeftB-restart']:
    log = (root/(role+'.log')).read_text()
    assert 'Not a registry ops' not in log
    events.extend(role+' '+line for line in log.splitlines() if any(key in line for key in
                  ('WEFT_SELECTOR ', 'WEFT_ID ', 'WEFT_AUTHOR ', 'POLICY_OK ')))
text = '\n'.join(events)+'\n'
for actor, edit in [('WeftA','true'), ('WeftB','false')]:
    player = UUID(bytes=md5(('OfflinePlayer:'+actor).encode()).digest(),version=3)
    assert f'WEFT_ID {player} team={player} edit={edit}' in text
for role in ('server','WeftA','WeftB'):
    mods = root/role/'mods'
    with ZipFile(old) as ref, ZipFile(mods/'example.jar') as live:
        assert all(live.read(name)==ref.read(name) for name in ref.namelist() if name.endswith('.class'))
    for jar in sorted(mods.glob('*.jar')):
        hashes.append(sha256(jar.read_bytes()).hexdigest()+'  '+str(jar.relative_to(root)))
ids = {}
for task, key, value in [('questweft:item_production','recipe','minecraft:bread'),
                         ('questweft_mekanism:chemical_stock','filter','mekanism:hydrogen'),
                         ('questweft_mekanism:matrix_formed','filter','mekanism:induction_casing'),
                         ('policy_example:furnaces','filter','pairs')]:
    assert data.count(f'type: "{task}"'.encode())==1 and data.count(f'{key}: "{value}"'.encode())==1
    for phase in ('echo','authored','reloaded','reader','after-denial'):
        result, = re.findall(r'WEFT_SELECTOR '+phase+r' ([0-9A-F]{16}) '+task+' '+value+r'\b',text)
        assert result == ids.setdefault(task,result) and result.encode() in data
assert len(set(ids.values()))==4 and 'WEFT_SELECTOR highlight=1' in text
assert 'WEFT_SELECTOR cancelled=unchanged' in text and 'WEFT_SELECTOR invalid=blocked' in text
assert re.findall(r'WEFT_SELECTOR row=(\d) value=(\S+)',text)==[
    ('0','minecraft:bread'),('1','mekanism:hydrogen'),('2','mekanism:induction_casing')]
images = {}
for i in range(4):
    name = f'selector-{i}.png'
    image = (root/'WeftA/screenshots'/name).read_bytes()
    assert image[16:24] == bytes.fromhex('00000320000001e0')
    images[name] = image
out.mkdir()
for name, image in images.items():
    (out/name).write_bytes(image)
(out/'chapter.snbt').write_bytes(data)
(out/'events.txt').write_text(text+'DISK unchanged=4 providerClasses=identical\n')
(out/'mods.sha256').write_text('\n'.join(hashes)+'\n')
print('Four selectors and independent reader verified')
