"""Upgrade a disposable copy, then restore a second copy directly from the unchanged backup."""
from hashlib import sha256
from pathlib import Path
import os
import shutil
import subprocess
import sys
import time

sys.path.insert(0,str(Path(__file__).resolve().parents[1]))
from flat import verify_world

if not __debug__ or len(sys.argv)!=4:
    raise SystemExit('python3 -B rollback.py PREVIOUS_SERVER CURRENT_SERVER NEW_RUN')
old,current,out=[Path(x).resolve() for x in sys.argv[1:]]
java=Path(os.environ['JAVA8'])/'bin/java'
assert 'eula=true' in (old/'eula.txt').read_text().splitlines()
assert (old/'world/level.dat').is_file()
assert not out.is_relative_to(old) and not out.is_relative_to(current)
assert 'online-mode=false' in (old/'server.properties').read_text()
out.mkdir()
proof=out/'evidence'
proof.mkdir()

def manifest(path):
    return {p.relative_to(path).as_posix():sha256(p.read_bytes()).hexdigest()
            for p in sorted(path.rglob('*')) if p.is_file()}

def write(name,entries):
    (proof/name).write_text(''.join(f'{digest}  {file}\n' for file,digest in entries.items()))

def state(server):
    return {key+'/'+name:value for key in ('world','config','defaultconfigs')
            for name,value in manifest(server/key).items()}

def state_digest(server):
    return sha256(repr(state(server)).encode()).hexdigest()

backup=state_digest(old)
oldmods=manifest(old/'mods')
newmods=manifest(current/'mods')
assert len(oldmods)==len(newmods)==15 and oldmods.keys()==newmods.keys()
assert {k for k in oldmods if oldmods[k]!=newmods[k]}=={k for k in oldmods if k.startswith('questweft-')}
chapters=Path('config/ftbquests/quests/chapters')
expected=manifest(old/chapters)
assert len(expected)==6
write('chapters.sha256',expected)
for phase,candidate,artifacts in [('upgrade',current,newmods),('restore',old,oldmods)]:
    server=out/phase
    server.mkdir()
    for key in ('world','config','defaultconfigs'):
        shutil.copytree(old/key,server/key)
    assert state_digest(server)==backup
    shutil.copytree(candidate/'mods',server/'mods')
    assert manifest(server/'mods')==artifacts
    write(phase+'-mods.sha256',artifacts)
    for file in ('eula.txt','forge-1.16.5-36.2.42.jar','minecraft_server.1.16.5.jar'):
        shutil.copy(old/file,server)
    (server/'libraries').symlink_to((old/'libraries').resolve(strict=True),target_is_directory=True)
    (server/'server.properties').write_text("""server-ip=127.0.0.1
server-port=25761
online-mode=false
enable-rcon=false
enable-query=false
view-distance=3
level-type=default
generate-structures=false
level-seed=1048576
spawn-protection=0
allow-nether=false
""")
    log=out/(phase+'.log')
    with log.open('wb') as stream:
        proc=subprocess.Popen([java,'-XX:ActiveProcessorCount=2','-XX:TieredStopAtLevel=1','-Xmx1800m',
                               '-Dhttps.proxyHost=127.0.0.1','-Dhttps.proxyPort=1',
                               '-jar','forge-1.16.5-36.2.42.jar','nogui'],cwd=server,
                              stdin=subprocess.PIPE,stdout=stream,stderr=subprocess.STDOUT)
        try:
            deadline=time.monotonic()+240
            while 'Loaded 1 chapter groups, 6 chapters, 26 quests, 0 reward tables' not in log.read_text():
                if proc.poll() is not None or time.monotonic()>deadline:
                    raise RuntimeError('Startup failed, inspect '+str(log))
                time.sleep(0.5)
            proc.communicate(b'questweft receipts\nsave-all flush\nstop\n',timeout=120)
            assert proc.returncode==0
        finally:
            if proc.poll() is None:
                proc.kill()
                proc.wait()
    text=log.read_text()
    assert '/ERROR]' not in text and '/FATAL]' not in text
    assert all(k in text for k in (*artifacts,'0 open hand-in receipts','Saved the game','Stopping server'))
    assert state_digest(old)==backup and manifest(old/'mods')==oldmods
    assert manifest(server/chapters)==expected and manifest(server/'mods')==artifacts
    result=[line for line in text.splitlines() if any(k in line for k in
            ('Loaded 1 chapter groups','Starting Minecraft server on','Done (','open hand-in receipts',
             'Saved the game','Stopping server','Reloading ResourceManager'))]
    result.extend([verify_world(server/'world'), 'PASS restored input tree SHA256 '+backup,
                   'PASS unchanged backup and six matching chapter files'])
    (proof/(phase+'.txt')).write_text('\n'.join(result)+'\n')
    print(phase,*result,sep='\n')
