"""Connect the same unmodified offline client A -> B -> A, with dedicated worlds on separate ports."""
from pathlib import Path
import json
import os
import shutil
import subprocess
import sys
import time
from input_x11 import Driver
from play import CHAPTER, ID, NAME, ORDER, offline

LAST=offline("installed-finish")

def wait(process,log,text,timeout=500,count=1):
    end=time.monotonic()+timeout
    while log.read_text(errors='replace').count(text)<count:
        if time.monotonic()>end or process.poll() is not None:
            raise RuntimeError(f"No {text!r} in {log}")
        time.sleep(.5)

def say(server,command):
    server.stdin.write(command+'\n')
    server.stdin.flush()
    time.sleep(.5)

def setup(seed,work,port,newer):
    work.mkdir()
    for name in ['world','mods']:
        shutil.copytree(seed/name,work/name)
    for name in ['eula.txt','mods.sha256']:
        shutil.copyfile(seed/name,work/name)
    (work/'libraries').symlink_to((seed/'libraries').resolve())
    # Generate this test's own loopback-only properties rather than copying unrelated settings.
    (work/'server.properties').write_text(f"""server-ip=127.0.0.1
server-port={port}
online-mode=false
view-distance=3
simulation-distance=3
difficulty=peaceful
spawn-protection=0
max-tick-time=-1
""")
    path=work/'config/ftbquests/quests/chapters'
    path.mkdir(parents=True)
    if newer:
        shutil.copyfile(Path(__file__).resolve().parent.parent/"repeat-26.1.2/data.json5",path.parent/"data.json5")
    (path/('0000000000751001.'+('json5' if newer else 'snbt'))).write_text(
        CHAPTER if newer else CHAPTER.replace(',\n','\n').replace('count: 3','count: 3L'))

def session(root,profile,seed,i):
    cmd=json.loads((profile/'command.json').read_text())
    newer='26.1.2' in cmd
    loader='26.1.2.76' if newer else '21.1.240'
    port=25733 if i==1 else 25732
    world=root/str(port)
    if i<2:
        setup(seed,world,port,newer)
    client=root/'client'
    if i==0:
        (client/'config').mkdir(parents=True)
        shutil.copytree(seed/'mods',client/'mods')
        (client/'config/fml.toml').write_text('earlyWindowControl = false\n')
        (client/'options.txt').write_text('onboardAccessibility:false\nskipMultiplayerWarning:true\nrenderDistance:3\nsimulationDistance:5\nmaxFps:15\nguiScale:2\n')
    control=Driver()
    args=[cmd[0],'-XX:ActiveProcessorCount=1','-XX:TieredStopAtLevel=1','-Xmx1600m',
          f'@libraries/net/neoforged/neoforge/{loader}/unix_args.txt','nogui']
    slog=root/f'server-{i}.log'
    clog=root/f'client-{i}.log'
    with slog.open("w") as output, clog.open("w") as cout:
        server=subprocess.Popen(args,cwd=world,stdin=subprocess.PIPE,stdout=output,stderr=subprocess.STDOUT,text=True)
        try:
            wait(server,slog,'For help, type')
            address=f'127.0.0.1:{port}'
            game=subprocess.Popen(cmd+['--username',NAME,'--uuid',ID,'--accessToken','0',
                                       '--quickPlayMultiplayer',address],cwd=client,stdout=cout,stderr=subprocess.STDOUT,
                                  env=dict(os.environ,LP_NUM_THREADS='1',ALSOFT_DRIVERS='null',LIBGL_ALWAYS_SOFTWARE='1'))
            try:
                wait(game,slog,NAME+' joined the game')
                wait(game,clog,"received translation table",100)
                time.sleep(18)
                if i<2:
                    say(server,'execute at WeftA run setblock ~ ~-1 ~ barrel')
                    say(server,'execute at WeftA run questweft bind WeftA ~ ~-1 ~')
                    say(server,'item replace entity WeftA weapon.mainhand with bread 8')
                    wait(server,slog,'Replaced a slot',15)
                payment='questweft personal 751003 '+('3' if i==1 else '1')+' '+ORDER
                status='Your hand-in: '+('1' if i==0 else '3')+' / 3'
                control.command(payment)
                if i==2:
                    wait(game,clog,'Existing operation. No new payment attempted.',15)
                    control.command('questweft personal 751003 2 '+LAST)
                else:
                    wait(game,clog,status,20)
                    control.command(payment)
                wait(game,clog,'Existing operation. No new payment attempted.',15)
                wait(game,clog,status,20)
                control.command('questweft status 751003')
                wait(game,clog,status,20,count=2)
                control.key('F2')
                time.sleep(2)
                control.close()
                if game.wait(timeout=60):
                    raise RuntimeError(clog)
                wait(server,slog,'WeftA left the game',30)
            finally:
                if game.poll() is None:
                    game.kill()
                    game.wait()
            server.communicate('questweft receipts\nsave-all flush\nstop\n',timeout=120)
            if server.returncode:
                raise RuntimeError(slog)
        finally:
            if server.poll() is None:
                server.kill()
                server.wait()
    if i==0:
        shutil.copytree(world/'world',root/'first')
    print('Passed',address,i,flush=True)

if __name__=='__main__':
    profile,seed,root=map(Path,sys.argv[1:])
    root.mkdir()
    for i in range(3):
        session(root,profile,seed,i)
