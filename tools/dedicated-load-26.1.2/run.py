"""Six frozen saves, two persistent offline development clients, one dedicated server at a time."""
from pathlib import Path
import hashlib
import json
import os
import shutil
import subprocess
import sys
import tempfile
import time

profile, seed = (Path(s).resolve(strict=True) for s in sys.argv[1:])
here = Path(__file__).parent.resolve()
root = Path(tempfile.mkdtemp())
print(root, flush=True)
image = root / 'image'
image.mkdir()
for name in ['world','config','defaultconfigs','mods']:
    shutil.copytree(seed/name, image/name)
for name in ['server.properties','eula.txt']:
    shutil.copyfile(seed/name, image/name)
with (image / "server.properties").open("a") as settings:
    settings.write("\ndifficulty=peaceful\nspawn-monsters=false\n")
(image/'libraries').symlink_to((seed/'libraries').resolve())
assert 'server-port=25700' in (image/'server.properties').read_text().splitlines()
subprocess.run(['bash',here/'prepare-server.sh',image], check=True)
def digest(folder):
    sha = hashlib.sha256()
    for f in sorted(folder.rglob('*')):
        if f.is_file():
            sha.update(f.relative_to(folder).as_posix().encode() + b'\0' + hashlib.sha256(f.read_bytes()).digest())
    return sha.hexdigest()

flags = ['-Xms512m', '-Xmx1800m', '-XX:ActiveProcessorCount=1','-XX:TieredStopAtLevel=1','-Dweft.control='+str(root)]
children = []
def start(args, cwd, log):
    with log.open('w') as stream:
        p = subprocess.Popen(args, cwd=cwd, stdout=stream, stderr=subprocess.STDOUT,
                             env=dict(os.environ, LP_NUM_THREADS='1', ALSOFT_DRIVERS='null'))
    children.append(p)
    return p

def client(name):
    directory = root / name
    (directory/'config').mkdir(parents=True)
    (directory/'mods').mkdir()
    for jar in (seed/'mods').glob('*storage*.jar'):
        shutil.copyfile(jar, directory/'mods'/jar.name)
    (directory/'config/fml.toml').write_text('earlyWindowControl = false\n')
    (directory/'options.txt').write_text('onboardAccessibility:false\nrenderDistance:3\nsimulationDistance:5\nmaxFps:10\nguiScale:2\n')
    cmd = json.loads((profile/'runClient.json').read_text())
    cmd[1:1] = flags
    start(cmd + ['--username',name,'--width','640','--height','360'], directory, root/(name+'.log'))

try:
    client('WeftA')
    client('WeftB')
    for index, label in enumerate(['one-1','overlap-1','off-1','overlap-2','off-2','one-2']):
        count = ['off','one','overlap'].index(label[:-2])
        work = root/label
        shutil.copytree(image,work,symlinks=True)
        check = digest(work/'world')
        if check != digest(image/'world'):
            raise ValueError('World changed')
        print(label, check, flush=True)
        cmd = ['java'] + flags + ['-Dweft.trial='+str(index),'-Dweft.teams='+str(count),
                '-XX:StartFlightRecording=filename=profile.jfr,settings=profile,dumponexit=true',
                '@libraries/net/neoforged/neoforge/26.1.2.76/unix_args.txt','nogui']
        p = start(cmd,work,work/'console.log')
        end = time.monotonic()+380
        while p.poll() is None:
            if time.monotonic() > end or any(c.poll() is not None for c in children[:2]):
                raise RuntimeError('Timeout or lost client')
            time.sleep(1)
        if p.returncode or f'FACTORY_PASS {index} {count}' not in (work/'console.log').read_text(errors='replace'):
            raise RuntimeError('Failed '+label)
        print('Passed',label,flush=True)
finally:
    for p in reversed(children):
        if p.poll() is None:
            p.terminate()
            try:
                p.wait(timeout=20)
            except subprocess.TimeoutExpired:
                p.kill()
                p.wait()
