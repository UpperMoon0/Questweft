"""Audit separate world copies and the same reconnecting client after switch.py."""
import re
import shutil
import sys
from pathlib import Path
from switch import LAST
from verify import last, ID, ORDER, saved, receipt, selected, manifest

root,out=map(Path,sys.argv[1:])
out.mkdir()
client=root/'client'
images=sorted((client/'screenshots').glob('*.png'))
assert len(images)==3
inputs=manifest(client)
(out/'mods.sha256').write_text(inputs)
for i,port in enumerate([25732,25733,25732]):
    base=root/str(port)
    assert manifest(base)==inputs==(base/'mods.sha256').read_text()
    assert (base/'ops.json').read_text().strip()=='[]'
    world=root/'first' if i==0 else base/'world'
    newer=(world/'players/data').is_dir()
    who=saved(world/('players/data' if newer else 'playerdata')/(ID+'.dat'))
    units=1 if not i else 3
    bread=sum(item.get('count',1) for item in who['Inventory'] if item['id']=='minecraft:bread')
    assert bread==8-units
    assert who.get('XpTotal',0)==(7 if i else 0)
    neo=who['NeoForgeData']
    assert neo['PlayerPersisted']['questweft:v1:751003']['units']==units
    assert last(neo)==(LAST if i==2 else ORDER)
    data=(world/'ftbquests'/(ID+('.json5' if newer else '.snbt'))).read_text()
    progress=re.search(r'\btask_progress:\s*\{([^}]*)\}',data)[1].strip()
    assert progress==(f'"7671811": {units},' if newer else f'0000000000751003: {units}L')
    folder=world/'questweft/hand-ins'
    expected={ORDER:(3 if i==1 else 1,0)}
    if i==2:
        expected[LAST]=(2,1)
    assert {f.stem for f in folder.glob('*.receipt')}==set(expected)
    report=f'Session {i} on 127.0.0.1:{port}, non-operator {ID}. Bread {bread}, units {units}, XP {who.get("XpTotal",0)}.\n'
    for uid,(amount,before) in expected.items():
        req=receipt(folder/(uid+'.receipt'))
        assert req==(ID,ID,0x751002,0x751003,'minecraft:bread',amount,before,'SETTLED')
        assert receipt(folder/(uid+'.guard'))==req[:-1]+('PENDING',)
        report+=f'{uid} {req}\n'
    report+=selected(root/f'server-{i}.log',['WeftA joined the game','WeftA left the game','0 open hand-in receipts'])
    report+=selected(root/f'client-{i}.log',['Existing operation. No new payment attempted.', f'Your hand-in: {units} / 3'])
    (out/f'session-{i}.log').write_text(report)
    shutil.copyfile(images[i],out/f'session-{i}.png')
    print(report.splitlines()[0])
