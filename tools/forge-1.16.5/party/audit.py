"""Audit the two saved payment snapshots and verify the original v1 receipt checksums."""
from collections import Counter
from hashlib import sha256
from pathlib import Path
import sys
import re
import zlib

sys.path.insert(0,str(Path(__file__).resolve().parents[1]))
from flat import read_nbt, verify_world

if not __debug__ or len(sys.argv)!=2:
    raise SystemExit('python3 -B audit.py RUN')
run=Path(sys.argv[1])
world=run/'server/world'
print(verify_world(world))
tcp=(run/'disposable-loop').exists()
personal=0x7BB011 if tcp else 0x72B104
journal=world/'questweft/hand-ins'
players={'WeftA':'7bbdb0b1-1967-335b-be5d-3c1a10fe3328','WeftB':'825aeb94-1e3d-361c-9365-6e51a5ac3ebb'}
receipts=list(journal.glob('*.receipt'))
assert len(receipts)==len(list(journal.glob('*.guard')))==(7 if tcp else 4)
payments=Counter()
claims=[]
teams=set()
for path in receipts:
    receipt=path.read_bytes()
    assert receipt[:6]==b'\0\0\0\1\0$' and receipt[6:42].decode()==path.stem
    assert receipt[42:45]==b'\1\0$' and receipt[81:83]==b'\0$'
    player=receipt[45:81].decode()
    teams.add(receipt[83:119].decode())
    task=int.from_bytes(receipt[127:135],'big')
    if tcp and task==0x7BB013:
        assert receipt[135:146]==b'\0\tshared_xp'
        assert int.from_bytes(receipt[146:150],'big')==11
        claims.append(player)
        end=158
    else:
        assert receipt[135:152]==b'\0\x0fminecraft:bread'
        amount=int.from_bytes(receipt[152:156],'big')
        payments[task,player,amount]+=1
        end=164
    assert receipt[end:-8]==b'\0\7SETTLED'
    guard=path.with_suffix('.guard').read_bytes()
    assert guard[:-8]==receipt[:end]+b'\0\7PENDING'
    for raw in receipt,guard:
        assert zlib.crc32(raw[:-8])==int.from_bytes(raw[-8:],'big')
assert len(teams)==1
expected=Counter((personal,p,n) for p in players.values() for n in (1,2))
if tcp:
    # B opened the shared order. Either player may win the race for the balance.
    assert (run/'restored').is_file()
    expected[0x7BB012,players["WeftB"],1]+=1
    assert sum(payments[0x7BB012,p,2] for p in players.values())==1
    winner=next(p for p in players.values() if payments[0x7BB012,p,2])
    expected[0x7BB012,winner,2]+=1
    saved=(world/'ftbquests'/(next(iter(teams))+'.snbt')).read_text()
    assert saved.count('00000000007BB011: 3\n')==saved.count('00000000007BB012: 3\n')==1
    assert re.search(r'claimed_rewards: \{\s*"0{32}:00000000007BB013": [0-9]+L\s*\}',saved)
    print('PASS saved FTB progress 3/3 for both tasks and one team claim')
assert payments==expected and len(claims)==int(tcp)
print('PASS',len(receipts),'settled receipts and matching guards for one party')
experience=[]
for name,player in players.items():
    path=world/'playerdata'/(player+'.dat')
    data=read_nbt(path)
    bread=(8 if tcp else 5)-sum(n*count for (_,p,n),count in payments.items() if p==player)
    assert data['Inventory']==[dict(Count=bread,Slot=0,id='minecraft:bread')]
    xp=data['XpTotal']
    assert xp==(18 if player in claims else 7)
    experience.append(xp)
    assert data['ForgeData']['PlayerPersisted']['questweft:v1:%x'%personal]['units']==3
    print('PASS',name,player,'bread=%d paid=3 xp=%d'%(bread,xp),'player.dat',sha256(path.read_bytes()).hexdigest())
assert sorted(experience)==([7,18] if tcp else [7,7])
