"""Create the stopped seed on a copy of the unstarted offline server."""
from pathlib import Path
import shutil
import subprocess
import sys
import tempfile
import time

source = Path(sys.argv[1]).resolve(strict=True)
settings = (source/'server.properties').read_text().splitlines()
if (source/'world').exists() or 'eula=true' not in (source/'eula.txt').read_text().splitlines():
    raise ValueError('Expected EULA-accepted, unstarted disposable server')
for entry in ('online-mode=false','server-ip=127.0.0.1','server-port=25700','level-type=minecraft:flat',
              'level-seed=20261229','generate-structures=false','view-distance=3','simulation-distance=3'):
    if entry not in settings:
        raise ValueError('Missing '+entry)
root = Path(tempfile.mkdtemp())
print(root,flush=True)
for name in ('eula.txt','server.properties'):
    shutil.copyfile(source/name,root/name)
shutil.copytree(source/'mods',root/'mods')
(root/'libraries').symlink_to((source/'libraries').resolve())
log = root/'console.log'
with log.open('w') as stream:
    process = subprocess.Popen(['java','-XX:ActiveProcessorCount=1','-XX:TieredStopAtLevel=1','-Xmx1850m',
                                '@libraries/net/neoforged/neoforge/26.1.2.76/unix_args.txt','nogui'],
                               cwd=root,stdin=subprocess.PIPE,stdout=stream,stderr=subprocess.STDOUT,text=True)


def issue(command):
    print(command,file=process.stdin,flush=True)


def wait_for(marker):
    end = time.monotonic()+360
    while marker not in log.read_text(errors='replace'):
        if process.poll() is not None or time.monotonic()>end:
            raise RuntimeError('Expected '+marker)
        time.sleep(1)


try:
    wait_for('Done (')
    issue('forceload add 1600 1600')
    issue('gamerule minecraft:random_tick_speed 0')
    wait_for('random_tick_speed is now set to')
    for x in (1604,1609):
        issue(f'setblock {x} 100 1604 minecraft:furnace')
        issue(f'setblock {x} 100 1605 refinedstorage:creative_controller')
        issue(f'setblock {x} 101 1605 refinedstorage:autocrafter')
    wait_for('Changed the block at 1609, 101, 1605')
    issue('difficulty peaceful')
    issue('forceload remove 1600 1600')
    issue('save-all flush')
    issue('stop')
    if process.wait(timeout=180) or log.read_text(errors='replace').count('Changed the block at') != 6:
        raise RuntimeError('Incomplete factory setup')
finally:
    if process.poll() is None:
        process.terminate()
        process.wait(timeout=60)
