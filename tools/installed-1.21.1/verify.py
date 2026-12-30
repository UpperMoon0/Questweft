"""Verify the actual world and JARs. Export only selected non-sensitive evidence."""
from pathlib import Path
import gzip
import re
import shutil
import sys
import uuid
from matrix import digest
from play import ID, ORDER

sys.path.insert(0, str(Path(__file__).resolve().parent.parent/'recovery-26.1.2'))
from audit import Reader, receipt

if not __debug__:
    raise RuntimeError('Assertions required')

def manifest(path):
    return ''.join(f'{digest(jar)}  {jar.name}\n' for jar in sorted((path/'mods').glob('*.jar')))

def selected(path, markers):
    text=path.read_text(errors='replace')
    for marker in markers:
        assert marker in text, (path,marker)
    return '\n'.join(line.rstrip() for line in text.splitlines()
                     if any(marker in line for marker in markers))+'\n'

def saved(path):
    data=Reader(gzip.decompress(path.read_bytes()))
    assert data.unpack("B")==10 and data.string()==""
    root=data.nbt(10)
    assert not data.read()
    return root

def last(neo):
    marker = neo["questweft:last_debit"]
    return str(uuid.UUID(bytes=marker)) if isinstance(marker, bytes) else marker

def check_world(world):
    metadata=saved(world/'level.dat')['Data']
    newer=(world/'players/data').is_dir()
    folder='players/data' if newer else 'playerdata'
    local=saved(world/folder/(ID+'.dat'))
    if newer:
        assert str(uuid.UUID(bytes=metadata['singleplayer_uuid']))==ID
    for player in ([local] if newer else [metadata['Player'],local]):
        assert str(uuid.UUID(bytes=player['UUID']))==ID
        assert player['XpTotal']==7
        assert sum(item.get('count',1) for item in player['Inventory'] if item['id']=='minecraft:bread')==5
        neo=player['NeoForgeData']
        assert last(neo)==ORDER
        assert neo['PlayerPersisted']['questweft:v1:751003']['units']==3
    directory=world/'questweft/hand-ins'
    record,=directory.glob('*.receipt')
    assert record.stem==ORDER
    details=receipt(record)
    assert details==(ID,ID,0x751002,0x751003,'minecraft:bread',3,0,'SETTLED'), details
    assert receipt(record.with_suffix('.guard'))==details[:-1]+('PENDING',)
    data=(world/'ftbquests'/(ID+('.json5' if newer else '.snbt'))).read_text()
    progress=re.search(r'\btask_progress:\s*\{([^}]*)\}',data)[1].strip()
    assert progress==('"7671811": 3,' if newer else '0000000000751003: 3L'),progress
    return f'{ID} payment {ORDER} {details}\nHost save: 5 bread, 3 personal, 7 XP. Team: {progress}\n'

def audit(dedicated,client,out):
    name=dedicated.name
    inputs=(dedicated/'mods.sha256').read_text()
    assert inputs==manifest(dedicated)
    report=None
    if (dedicated/'console.log').is_file():
        report=selected(dedicated/'console.log', ['For help, type', '/questweft personal', '0 open hand-in receipts',
                                                 'Saved the game', 'All dimensions are saved'])
    elif client is None:
        raise RuntimeError("Expected dedicated log")
    assert (dedicated/'world/level.dat').is_file()
    out.mkdir(parents=True,exist_ok=True)
    (out/(name+'.sha256')).write_text(inputs)
    if report:
        (out/(name+'.server.log')).write_text(report)
    if client is None:
        return
    assert inputs==manifest(client)
    report=check_world(client/'saves/world')
    replay=(client/'replay.log').exists()
    if replay:
        assert check_world(client/'before-replay')==report
        report+='Identical audited balances and operation before and after reopening.\n'
    for filename in ['client.log','replay.log']:
        if filename=='replay.log' and not (client/filename).exists():
            continue
        report+=selected(client/filename,['WeftA joined the game','Existing operation. No new payment attempted.',
                                          'Your hand-in: 3 / 3', 'Stopping server'])
    (out/(name+'.client.log')).write_text(report)
    images=sorted((client/'screenshots').glob('*.png'))
    assert len(images)==1+int(replay)
    for i,image in enumerate(images):
        shutil.copyfile(image,out/(name+f'-{i}.png'))

if __name__=='__main__':
    server,client,out=map(Path,sys.argv[1:4])
    for name in sys.argv[4:]:
        audit(server/name,None if str(client)=='-' else client/name,out)
        print('Verified',name)
