"""Start a loopback Forge server and matching unmodified installed client under a private Xvfb."""
import hashlib
import os
from pathlib import Path
import shutil
import subprocess
import sys
import time

if not __debug__ or len(sys.argv)!=11:
    raise SystemExit('python3 -B smoke.py PREVIOUS_SERVER OFFLINE_INSTALL CLIENT_JSON NEW_RUN full|missing-client|missing-pair CORE CREATE AE2 MEK RS')
old,home,cfg,out=(Path(p).resolve() for p in sys.argv[1:5])
mode=sys.argv[5]
assert mode in ('full','missing-client','missing-pair')
candidate={Path(p).name:Path(p).resolve(strict=True) for p in sys.argv[6:]}
assert set(candidate)=={j.name for j in (old/'mods').glob('questweft-*.jar')} and len(candidate)==5
assert 'eula=true' in (old/'eula.txt').read_text().splitlines()
assert 'online-mode=false' in (old/'server.properties').read_text()
assert not out.is_relative_to(old)
out.mkdir()
server=out/'server'
game=out/'client'
game.mkdir()
for key in ('world','config','defaultconfigs'):
    shutil.copytree(old/key,server/key)
for target in (game,server):
    (target/'mods').mkdir()
    for j in (old/'mods').glob('*.jar'):
        if mode=='missing-pair' and j.name=='Refined-Storage.jar':
            continue
        if j.name.startswith('questweft-refined-storage-') and (
                mode=='missing-pair' or target==game and mode=='missing-client'):
            continue
        shutil.copy(candidate.get(j.name,j),target/'mods')
for f in ('eula.txt','forge-1.16.5-36.2.42.jar','minecraft_server.1.16.5.jar'):
    shutil.copy(old/f,server)
(server/'libraries').symlink_to((old/'libraries').resolve(strict=True),target_is_directory=True)
(game/'options.txt').write_text('renderDistance:3\nmaxFps:25\nenableVsync:false\nguiScale:2\n')
(server/'server.properties').write_text("""server-ip=127.0.0.1
server-port=25762
online-mode=false
enable-rcon=false
enable-query=false
view-distance=3
level-type=default
generate-structures=false
level-seed=1048576
spawn-protection=0
difficulty=peaceful
allow-nether=false
""")

def jars(root):
    return {j.name:hashlib.sha256(j.read_bytes()).hexdigest() for j in sorted((root/'mods').glob('*.jar'))}
mods=jars(server)
clientmods=jars(game)
assert len(mods)==(13 if mode=='missing-pair' else 15)
assert len(clientmods)==len(mods)-(1 if mode=='missing-client' else 0)
assert clientmods.items()<=mods.items()
for label,files in [('server',mods),('client',clientmods)]:
    (out/(label+'-mods.sha256')).write_text(''.join(digest+'  '+name+'\n' for name,digest in files.items()))
java=Path(os.environ['JAVA8'])/'bin/java'
srvlog=out/'server.log'
clilog=out/'client.log'
tasks=[]

def start(args,path,log):
    with log.open('wb') as stream:
        p=subprocess.Popen(args,cwd=path,stdout=stream,stderr=subprocess.STDOUT,stdin=subprocess.PIPE)
    tasks.append(p)
    return p

def wait(log,*terms):
    deadline=time.monotonic()+360
    while not all(term in log.read_text(errors='replace') for term in terms):
        if any(p.poll() is not None for p in tasks) or time.monotonic()>deadline:
            raise RuntimeError('Inspect '+str(log)+' and partner process. Waiting for '+repr(terms))
        time.sleep(1)
    print('PASS',*terms,flush=True)

try:
    srv=start([java,'-XX:ActiveProcessorCount=2','-XX:TieredStopAtLevel=1','-Xmx1800m',
               '-Dhttps.proxyHost=127.0.0.1','-Dhttps.proxyPort=1',
               '-jar','forge-1.16.5-36.2.42.jar','nogui'],server,srvlog)
    wait(srvlog,'Loaded 1 chapter groups, 6 chapters, 26 quests, 0 reward tables')
    cli=start([sys.executable,'-B',Path(__file__).resolve().with_name('client.py'),
               home,game,cfg,'WeftA','25762'],game,clilog)
    wait(srvlog,'WeftA joined the game')
    srv.stdin.write(b'list uuids\nsay Questweft installed smoke\n')
    srv.stdin.flush()
    wait(clilog,'Questweft installed smoke')
    time.sleep(3)
    assert cli.poll() is None
    srv.stdin.write(b'questweft receipts\nsave-all flush\nstop\n')
    srv.stdin.flush()
    assert srv.wait(120)==0
    assert (server/'world/playerdata/7bbdb0b1-1967-335b-be5d-3c1a10fe3328.dat').is_file()
    assert 'Saved the game' in srvlog.read_text() and '0 open hand-in receipts' in srvlog.read_text()
    assert '/ERROR]' not in srvlog.read_text() and '/FATAL]' not in srvlog.read_text()
    assert '/FATAL]' not in clilog.read_text() and mods==jars(server) and clientmods==jars(game)
    print('PASS saved UUID, unchanged jars and clean server stop')
finally:
    for p in reversed(tasks):
        if p.poll() is None:
            p.terminate()
            try:
                p.wait(20)
            except subprocess.TimeoutExpired:
                p.kill()
                p.wait()
