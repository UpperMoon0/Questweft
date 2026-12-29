"""Load an authored FTB pack without RS and its adapter, then restore both."""
import hashlib
import json
import os
from pathlib import Path
import shutil
import subprocess
import sys
import tempfile

version, project, author, pack = sys.argv[1:]
base = Path(project).resolve()
old = version == '1.21.1'
if old:
    base = base / 'neoforge-1.21.1'
else:
    assert version == '26.1.2'
profile = (base/'build/loopback') if old else base
run = Path(tempfile.mkdtemp(dir=base))
print(run, flush=True)
work = run/'server'
work.mkdir()
original = base/'build/classes/java/main'
classes = run/'classes'
shutil.copytree(original, classes)
args = [a.replace(str(original),str(classes)) for a in json.loads((profile/'runGameTestServer.json').read_text())]
vm = next(arg.replace('RunProgramArgs.txt','RunVmArgs.txt') for arg in args if 'RunProgramArgs.txt' in arg)
if vm not in args:
    args.insert(1,vm)
source = Path(__file__).resolve().parent/version/'Loopback.java'
subprocess.run(['javac','-J-XX:ActiveProcessorCount=1','-J-XX:TieredStopAtLevel=1','-J-Xmx256m','-proc:none','-cp',args[args.index('-cp')+1],'-d',classes,source],check=True)
config = work/'config/ftbquests'
shutil.copytree(Path(author)/'server/config/ftbquests',config)
chapter, = (config/'quests/chapters').glob('*')
original_digest = hashlib.sha256(chapter.read_bytes()).hexdigest()
print('MOD_ORIGINAL',original_digest)
mods = sorted(Path(pack).glob('*.jar'))
rs = [p for p in mods if p.name.startswith(('questweft_refined_storage-', 'refined-storage-'))]
if len(rs)!=2:
    raise ValueError('Expected RS and adapter')
(work/'mods').mkdir()
for present in [False, True]:
    for jar in mods:
        if present or jar not in rs:
            shutil.copyfile(jar,work/'mods'/jar.name)
    log = run/('restored.log' if present else 'absent.log')
    with log.open('w') as stream:
        process = subprocess.run(args[:1]+['-Dweft.present='+str(present).lower(),'-XX:ActiveProcessorCount=1',
                  '-XX:TieredStopAtLevel=1','-Xmx1800m']+args[1:],cwd=work,stdout=stream,stderr=subprocess.STDOUT,timeout=450)
    text = log.read_text(errors='replace')
    for s in text.splitlines():
        if s.startswith('MOD_'):
            print(s)
    if process.returncode or 'MOD_CHECK' not in text or 'required tests passed' not in text:
        raise RuntimeError('Check '+str(log))
    digest = hashlib.sha256(chapter.read_bytes()).hexdigest()
    print('MOD_SAVED',digest,flush=True)
    if digest != original_digest:
        raise RuntimeError('Changed chapter after server shutdown')
