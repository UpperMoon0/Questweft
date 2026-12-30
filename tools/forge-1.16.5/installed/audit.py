"""Recheck both installed-server saves against all six original chapters."""
from collections import Counter
from hashlib import sha256
from pathlib import Path
import re
import sys

if not __debug__ or len(sys.argv)!=2:
    raise SystemExit('python3 -B audit.py EVIDENCE')
sys.path.insert(0,str(Path(__file__).resolve().parents[1]/'absence'))
from audit import snbt

root = Path(sys.argv[1])

def hashes(path):
    result = {}
    for line in path.read_text().splitlines():
        digest,name = line.split('  ')
        assert re.fullmatch('[a-f0-9]{64}',digest) and name not in result
        result[name] = digest
    return result

saved = root
if (root/'saved.sha256').exists():
    # Reuse the identical historical SNBT only after checking every file.
    saved = root.parent
    expected = hashes(root/'saved.sha256')
    paths = [saved/name for name in ('initial-data.snbt','restart-data.snbt','sources.sha256')]
    for folder in ('sources','initial','restart'):
        paths.extend((saved/folder).glob('*.snbt'))
    assert expected == {str(p.relative_to(saved)):sha256(p.read_bytes()).hexdigest() for p in paths}
sources = {p.name:p for p in (saved/'sources').glob('*.snbt')}
mods = hashes(root/'mods.sha256')
assert len(mods)==15
assert {name for name in mods if name.startswith('questweft')} == {
        'questweft'+suffix+'-forge-1.16.5-0.0.1.jar'
        for suffix in ('','-create','-mekanism','-ae2','-refined-storage')}
assert hashes(saved/'sources.sha256') == {name: sha256(path.read_bytes()).hexdigest() for name,path in sources.items()}
assert len(sources) == 6

def index(paths):
    result = {}
    ids = set()
    for path in paths:
        chapter = snbt(path)
        assert chapter['id']=='"'+path.stem+'"'
        ids.add(chapter['id'])
        for quest in chapter['quests']:
            ids.add(quest['id'])
            for task in quest['tasks']:
                assert task['id'] not in result and task['type'].startswith('"questweft')
                ids.add(task['id'])
                result[task['id']] = chapter['id'], quest['id'], task
    assert len(ids)==60 and all(re.fullmatch(r'"[0-9A-F]{16}"',id) for id in ids)
    assert len(result)==28 and len({q for c,q,t in result.values()})==26
    return result

original = index(sources.values())
for stage in ('initial','restart'):
    events = (root/(stage+'.txt')).read_text()
    assert all(name in events for name in mods)
    assert 'Starting Minecraft server on 127.0.0.1:' in events
    assert '/FATAL]' not in events
    if (root/'initial-world.txt').exists():
        assert '/ERROR]' not in events
        settings = (root/(stage+'-world.txt')).read_text()
        assert settings == (root/'initial-world.txt').read_text()
        assert settings.startswith('flat seed=1048576 layers=bedrock/1,dirt/2,grass_block/1 dimensions=')
        assert all(key in settings for key in ('minecraft:overworld','minecraft:the_end','minecraft:the_nether'))
    else:
        # Earlier historical evidence used the vanilla flat preset fallback.
        assert all('[minecraft/DimensionGeneratorSettings]' in line
                   for line in events.splitlines() if '/ERROR]' in line)
    positions = [events.index(text) for text in ('Done (','Loaded 1 chapter groups, 6 chapters, 26 quests, 0 reward tables',
                 '0 open hand-in receipts','Saved the game','Stopping server')]
    assert positions==sorted(positions)
    assert 'version: 13' in (saved/(stage+'-data.snbt')).read_text()
    files = sorted((saved/stage).glob('*.snbt'))
    assert {path.name for path in files} == set(sources)
    rewritten = index(files)
    assert rewritten.keys()==original.keys()
    for task_id, (chapter,quest,task) in original.items():
        actual = rewritten[task_id]
        assert actual[:2]==(chapter,quest)
        assert task.items() <= actual[2].items(), (task_id,task,actual[2])
    assert all(path.read_bytes()!=sources[path.name].read_bytes() for path in files)
    for path in files:
        assert path.read_bytes()==(saved/'initial'/path.name).read_bytes()
print('PASS two boots, 6 chapters, 26 quests, 28 tasks, same IDs, explicit settings and types')
print(Counter(t['type'].split(':')[0].strip('"') for c,q,t in original.values()))
