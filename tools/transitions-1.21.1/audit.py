"""Audit closed snapshots independently of the transition subscriber's output."""
from pathlib import Path
import re
import sys
sys.path.insert(0,str(Path(__file__).resolve().parent.parent/'installed-1.21.1'))
from verify import saved
from audit import receipt, uid

root=Path(sys.argv[1])
people=[uid("OfflinePlayer:Weft"+suffix) for suffix in "ABCDE"]
prior={}
for step in range(4):
    world=root/f'save{step}'
    newer=(world/'players/data').is_dir()
    folder=world/('players/data' if newer else 'playerdata')
    ext='.json5' if newer else '.snbt'
    held=[]
    for who in people:
        player=saved(folder/(who+'.dat'))
        stack,=player['Inventory']
        assert stack['id']=='minecraft:bread'
        ledger=player.get('NeoForgeData',{}).get('PlayerPersisted',{}).get('questweft:v1:752003',{})
        held.append((stack['count'],ledger.get('units',0),player.get('XpTotal',0)))
    assert held==[
        [(11,0,0),(12,0,0),(11,1,0),(12,0,0),(12,0,0)],
        [(11,0,0),(12,0,0),(11,1,0),(11,0,0),(12,0,0)],
        [(11,0,7),(11,1,0),(9,3,5),(8,0,0),(12,0,0)],
        [(11,0,7),(9,3,5),(9,3,5),(8,0,0),(12,0,0)]
    ][step],held
    if step==1:
        prev=root/'save0'/folder.relative_to(world)/(people[2]+'.dat')
        assert prev.read_bytes()==(folder/prev.name).read_bytes()
    receipts=world/'questweft/hand-ins'
    rows={p.stem:receipt(p) for p in receipts.glob('*.receipt')}
    assert len(rows)==[2,3,7,8][step],rows
    assert all(rows[k]==v for k,v in prior.items())
    assert all(v[-1]=='SETTLED' for v in rows.values())
    assert {p.stem:receipt(p) for p in receipts.glob('*.guard')}=={k:v[:-1]+('PENDING',) for k,v in rows.items()}
    prior=rows
    old=rows[uid('shared-start')][1]
    parties=[p for p in (world/'ftbteams/party').glob('*'+ext) if 'owner: "'+people[1]+'"' in p.read_text()]
    party,=parties
    text=party.read_text()
    team=re.search(r'\bid: "([^"]+)"',text)[1]
    assert (team==old)==(step==0)
    ranks=re.search(r'ranks:\s*\{([^}]*)\}',text)[1]
    assert set(re.findall(r'[a-f0-9-]{36}',ranks))==set(people[:4])
    for key,who,group,task,amount,before in [
        ('personal-start',2,old,0x752003,1,0),
        ('shared-start',0,old,0x751003,1,0),
        ('shared-middle',3,old,0x751003,1,1),
        ('second-personal',1,team,0x752003,1,0),
        ('finish-C',2,team,0x752003,2,1),
        ('shared-final',3,team,0x751003,3,0),
        ('finish-B',1,team,0x752003,2,3)
    ][:([2,3,6,7][step])]:
        assert rows[uid(key)]==(people[who],group,task-1,task,'minecraft:bread',amount,before,'SETTLED'),key
    if step>=2:
        grant,=[v for v in rows.values() if v[4]=='shared_xp']
        # getCompletionCount on a completed, nonrepeatable quest returns one.
        assert grant==(people[0],team,0x751002,0x751004,'shared_xp',7,1,'SETTLED')
    data=(world/'ftbquests'/(team+ext)).read_text()
    progress=re.search(r'task_progress:\s*\{([^}]*)\}',data)[1]
    values={int(k,10 if newer else 16):int(v) for k,v in re.findall(r'"?([0-9a-fA-F]+)"?:\s*(\d+)',progress)}
    expected=[1,0,3,3][step]
    assert values==({0x751003:expected,0x752003:expected} if expected else {}),values
    claims=re.search(r'claimed_rewards:\s*\{([^}]*)\}',data)[1]
    keys=re.findall(r'"([^"]+)":\s*\d+',claims)
    assert keys==(['0'*32+':0000000000751004'] if step>=2 else []),keys
    if step==1:
        old_data=(world/'ftbquests'/(old+ext)).read_text()
        archived=re.search(r'task_progress:\s*\{([^}]*)\}',old_data)[1]
        assert {int(k,10 if newer else 16):int(v) for k,v in re.findall(r'"?([0-9a-fA-F]+)"?:\s*(\d+)',archived)}=={0x751003:2,0x752003:1}
    print(f'DISK step={step} party={team} members=4 owner=B held/personal/XP={held} settled={len(rows)}')
