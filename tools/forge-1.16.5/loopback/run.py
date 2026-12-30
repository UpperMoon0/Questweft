"""Run disposable two-client offline Forge acceptance with a fresh results directory."""
import hashlib
import json
import os
from pathlib import Path
import sys
sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from flat import seed_world
import shutil
import subprocess
import time
import uuid

template, build, root = (Path(p).resolve() for p in sys.argv[1:4])
previous = Path(sys.argv[4]).resolve() if len(sys.argv) == 5 else None
assert 'eula=true' in (template / 'eula.txt').read_text()
cfg = json.loads((build / 'client.json').read_text())
assert cfg['env']['MOD_CLASSES'] and cfg['main']
java = str(Path(os.environ['JAVA8']) / 'bin/java')
root.mkdir()
(root / 'disposable-loop').touch()
server = root / 'server'
server.mkdir()
if previous:
    if not (previous / 'restored').is_file() or not (previous / 'disposable-loop').is_file():
        raise ValueError('Expected completed loopback fixture')
    for directory in ('world', 'config'):
        shutil.copytree(previous / 'server' / directory, server / directory)
    (root / 'crossing').touch()
(server / 'libraries').symlink_to(template / 'libraries', target_is_directory=True)
for file in ('eula.txt', 'forge-1.16.5-36.2.42.jar', 'minecraft_server.1.16.5.jar'):
    shutil.copy(template / file, server)
mods = server / 'mods'
mods.mkdir()
for prefix in ('architectury', 'ftb-library', 'ftb-quests', 'ftb-teams', 'item-filters'):
    [jar] = (template / 'mods').glob(prefix + '*.jar')
    shutil.copy(jar, mods)
shutil.copy(build / 'disposable-only.jar', mods)
if not previous:
    seed_world(server / 'world')
(server / 'server.properties').write_text('''server-ip=127.0.0.1
server-port=25689
online-mode=false
max-players=2
view-distance=3
level-type=default
level-seed=1048576
generate-structures=false
spawn-protection=0
allow-nether=false
difficulty=peaceful
enable-rcon=false
enable-query=false
''')
processes = []
common = [java, '-XX:ActiveProcessorCount=2', '-XX:TieredStopAtLevel=1',
          '-Dweft.root=' + str(root), '-Dhttp.proxyHost=127.0.0.1', '-Dhttp.proxyPort=1',
          '-Dhttps.proxyHost=127.0.0.1', '-Dhttps.proxyPort=1', '-Dhttp.nonProxyHosts=127.*|localhost']


def start(directory, label, args, extra=None):
    env = {k: os.environ[k] for k in ('PATH', 'HOME', 'DISPLAY', 'XAUTHORITY', 'LANG') if k in os.environ}
    env.update(LIBGL_ALWAYS_SOFTWARE='1', LP_NUM_THREADS='1', ALSOFT_DRIVERS='null')
    env.update(extra or {})
    with (root / (label + '.log')).open('w') as log:
        proc = subprocess.Popen(common + args, cwd=directory, env=env, stdin=subprocess.PIPE,
                                stdout=log, stderr=subprocess.STDOUT)
    processes.append((proc, label))
    return proc


def wait(marker, *alive):
    end = time.monotonic() + 240
    while not (root / marker).exists():
        for proc, label in processes:
            if proc in alive and proc.poll() is not None:
                raise RuntimeError(label + ' exited before ' + marker)
        if time.monotonic() >= end:
            raise TimeoutError(marker)
        time.sleep(.25)
    print('WEFT_LOOP', marker, flush=True)


def client(name, stage):
    path = root / name
    path.mkdir(exist_ok=True)
    (path / 'options.txt').write_text('renderDistance:3\nmaxFps:25\nenableVsync:false\nguiScale:2\n')
    digest = hashlib.md5(('OfflinePlayer:' + name).encode()).digest()
    player = uuid.UUID(bytes=digest, version=3)
    return start(path, name + '-' + stage,
                 ['-Xmx1600m', '-Dweft.client=' + stage] + cfg['vm']
                 + ['-cp', cfg['cp'], cfg['main']] + cfg['args']
                 + ['--username', name, '--uuid', str(player), '--accessToken', '0', '--server', '127.0.0.1',
                    '--port', '25689', '--width', '800', '--height', '480'], cfg['env'])


def finish(process):
    if process.wait(90) != 0:
        raise RuntimeError('Unexpected exit ' + str(process.returncode))


try:
    for cycle in ((2,) if previous else (1, 2)):
        stage = 'first' if cycle == 1 else 'restart'
        srv = start(server, 'server-' + stage, ['-Xmx1600m', '-Dweft.restart=' + str(cycle == 2).lower(),
                                              '-jar', 'forge-1.16.5-36.2.42.jar', 'nogui'])
        wait('boot' + str(cycle), srv)
        b = client('WeftB', stage)
        time.sleep(6)
        a = client('WeftA', stage)
        if cycle == 1:
            wait('accepted', srv, a, b)
            wait('gone', srv, b)
            finish(a)
            a = client('WeftA', 'back')
            wait('returned', srv, a, b)
            (root / 'stop-back').touch()
        else:
            wait('verified' if previous else 'restored', srv, a, b)
        (root / ('stop-' + stage)).touch()
        finish(a)
        finish(b)
        srv.stdin.write(b'stop\n')
        srv.stdin.flush()
        finish(srv)
    print('WEFT_CROSSING_PASS' if previous else 'WEFT_TWO_CLIENT_PASS')
finally:
    for proc, _ in processes:
        if proc.poll() is None:
            proc.terminate()
            try:
                proc.wait(20)
            except subprocess.TimeoutExpired:
                proc.kill()
                proc.wait()
