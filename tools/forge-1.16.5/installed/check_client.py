"""Check raw installed-client logs and saved files from the disposable smoke runner."""
from pathlib import Path
from hashlib import sha256
import re
import sys

if not __debug__ or len(sys.argv)!=3:
    raise SystemExit('python3 -B check_client.py RUN full|missing-pair|missing-client')
out=Path(sys.argv[1])
mode=sys.argv[2]
assert mode in ('full','missing-pair','missing-client')
for name in ('server','client'):
    folder=out/name/'mods'
    jars=sorted(folder.glob('*.jar'))
    assert len(jars)==(13 if mode=='missing-pair' else 14 if mode=='missing-client' and name=='client' else 15)
    expected=''.join(sha256(p.read_bytes()).hexdigest()+'  '+p.name+'\n' for p in jars)
    assert expected==(out/(name+'-mods.sha256')).read_text()
    assert ('Refined-Storage.jar' in expected)==(mode!='missing-pair')
    assert ('questweft-refined-storage-' in expected)==(mode=='full' or mode=='missing-client' and name=='server')
server=(out/'server.log').read_text()
client=(out/'client.log').read_text(errors='replace')
uid='7bbdb0b1-1967-335b-be5d-3c1a10fe3328'
assert (out/'server/world/playerdata'/(uid+'.dat')).is_file()
assert all(term in server for term in ('Loaded 1 chapter groups, 6 chapters, 26 quests',
        'WeftA joined the game','WeftA ('+uid+')','0 open hand-in receipts','Saved the game','Stopping server'))
assert re.search(r'\[FTB Quests/\]: Read [0-9]+ bytes, 61 objects',client)
assert '[CHAT] [Server] Questweft installed smoke' in client
assert '/FATAL]' not in client and '/FATAL]' not in server
for line in client.splitlines():
    if '/ERROR]' in line:
        assert line.endswith(('Failed to verify authentication',"Couldn\'t set icon")),line
errors=[line.split(']: ',1)[1] for line in server.splitlines() if '/ERROR]' in line]
if mode=='missing-pair':
    known=['This world was saved with mod '+mod+' which appears to be missing, things may not work well'
           for mod in ('refinedstorage','questweft_refined_storage')]
    known+=['Unidentified mapping from registry minecraft:'+kind for kind in ('block','item')]
    known+=['There are unidentified mappings in this world - we are going to attempt to process anyway']
    assert sorted(errors)==sorted(known),errors
    entries=re.findall(r'^\t([^\s:]+):[^\s]+: [0-9]+$',server,re.MULTILINE)
    assert entries and set(entries)=={'refinedstorage'}
    print('Expected Forge missing mod and registry errors:',len(errors),'RS registry entries:',len(entries))
else:
    assert not errors,errors
print('PASS',mode,'saved UUID, unchanged jars, 61 FTB objects, chat, forced save and server stop')
