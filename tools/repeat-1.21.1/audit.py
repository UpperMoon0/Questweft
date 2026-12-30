"""Check closed-world player snapshots, persisted FTB reset counts and receipts."""
import gzip
from pathlib import Path
import re
import sys
sys.path.insert(0,str(Path(__file__).resolve().parent.parent/'recovery-26.1.2'))
from audit import Reader, players, receipt, uid

def inventory(file):
    data=Reader(gzip.decompress(file.read_bytes()))
    assert data.unpack("B")==10 and data.string()==""
    root=data.nbt(10)
    assert not data.read()
    held,=root['Inventory']
    assert held['id']=='minecraft:bread'
    return held['count'], root.get('XpTotal',0)

base=Path(sys.argv[1])
team=None
prior={}
for phase in range(5):
    if phase==3:
        prior=first_two
    cycle_index=min(2,phase)
    world=base/f'save{phase}'
    newer=(world/'players/data').is_dir()
    folder=world/('players/data' if newer else 'playerdata')
    values=[inventory(folder/(payer+'.dat')) for payer in players[:2]]
    assert values==[[(11,0),(10,7)],[(9,7),(9,7)],[(6,9),(9,7)]][cycle_index], values
    journal=world/'questweft/hand-ins'
    rows={p.stem:receipt(p) for p in journal.glob('*.receipt')}
    guards={p.stem:receipt(p) for p in journal.glob('*.guard')}
    assert guards=={k:v[:-1]+('PENDING',) for k,v in rows.items()}
    assert all(rows[k]==v for k,v in prior.items())
    prior=rows
    if phase==1: first_two=rows
    if team is None:
        team=rows[uid('part-0')][1]
    for cycle in range(min(phase+1,2)):
        for prefix,who,amount,before in [('part-',cycle,1,0),('final-',1-cycle,2,1)]:
            key=uid(prefix+str(cycle))
            assert rows[key]==(players[who],team,0x751002,0x751003,'minecraft:bread',amount,before,'SETTLED')
    if phase>=2:
        assert rows[uid('reduced')]==(players[0],team,0x751002,0x751003,'minecraft:bread',3,0,'CREDITED' if phase==2 else 'SETTLED')
    grants=sorted((v for v in rows.values() if v[4]=='shared_xp'),key=lambda v:v[6])
    assert grants==[(players[who],team,0x751002,0x751004,'shared_xp',7,i,'PENDING' if i==2 else 'SETTLED')
                   for i,who in enumerate([1,0,0][:phase+1])]
    assert len(rows)==[3,6,8][cycle_index]
    data=(world/'ftbquests'/(team+('.json5' if newer else '.snbt'))).read_text()
    for name in ['task_progress','claimed_rewards']:
        assert not re.search(r'\b'+name+r':\s*\{([^}]*)\}',data)[1].strip()
    count=re.search(r'completion_count:\s*\{([^}]*)\}',data)[1].strip()
    assert count==(f'"7671810": {cycle_index+1},' if newer else f'0000000000751002: {cycle_index+1}'),count
    print(f'DISK phase={phase} held/XP={values} count={cycle_index+1} receipts={len(rows)} grants={[v[-1] for v in grants]}')
