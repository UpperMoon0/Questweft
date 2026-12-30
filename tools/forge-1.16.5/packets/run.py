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

long_run = sys.argv[4:] == ['--prolonged']
soak = long_run or sys.argv[4:] == ['--soak']
template, build, root = (Path(p).resolve() for p in sys.argv[1:4])
if 'eula=true' not in (template / 'eula.txt').read_text().splitlines():
    raise ValueError('An EULA-accepted disposable server template is required')
cfg = json.loads((build / 'client.json').read_text())
assert cfg['env']['MOD_CLASSES'] and cfg['main']
java = str(Path(os.environ['JAVA8']) / 'bin/java')
root.mkdir()

server = root / 'seed'
server.mkdir()
(server / 'disposable-load').touch()
(server / 'libraries').symlink_to(template / 'libraries', target_is_directory=True)
for file in ('eula.txt', 'forge-1.16.5-36.2.42.jar', 'minecraft_server.1.16.5.jar'):
    shutil.copy(template / file, server)
mods = server / 'mods'
shutil.copytree(template / 'mods', mods)
shutil.copy(build / 'disposable-only.jar', mods)
seed_world(server / 'world')
(server / 'server.properties').write_text('''server-ip=127.0.0.1
server-port=25693
online-mode=false
max-players=2
view-distance=3
level-type=default
level-seed=1048576
generate-structures=false
spawn-protection=0
allow-nether=false
difficulty=peaceful
spawn-animals=false
spawn-monsters=false
spawn-npcs=false
enable-rcon=false
enable-query=false
''')
processes = []
common = [java, '-Dweft.long=' + str(long_run).lower(), '-XX:ActiveProcessorCount=2', '-XX:TieredStopAtLevel=1',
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
    end = time.monotonic() + 540
    while not (root / marker).exists():
        for proc, label in processes:
            if proc in alive and proc.poll() is not None:
                raise RuntimeError(label + ' exited before ' + marker)
        if time.monotonic() >= end:
            raise TimeoutError(marker)
        time.sleep(.25)
    print('WEFT_PACKETS', marker, flush=True)


def client(name):
    path = root / name
    path.mkdir(exist_ok=True)
    shutil.copytree(build / 'mapped', path / 'mods', dirs_exist_ok=True)
    (path / 'options.txt').write_text('renderDistance:3\nmaxFps:12\nenableVsync:false\nguiScale:2\n')
    digest = hashlib.md5(('OfflinePlayer:' + name).encode()).digest()
    player = uuid.UUID(bytes=digest, version=3)
    return start(path, name,
                 ['-Xmx1728m', '-Dweft.player=' + name] + cfg['vm']
                 + ['-cp', cfg['cp'], cfg['main']] + cfg['args']
                 + ['--username', name, '--uuid', str(player), '--accessToken', '0', '--width', '800', '--height', '480'], cfg['env'])


def finish(process):
    if process.wait(2700 if long_run else 540 if soak else 90) != 0:
        raise RuntimeError('Unexpected exit ' + str(process.returncode))


def launch(path, count, sequence):
    return start(path, path.name, ['-Xmx1728m', '-Dweft.soak=' + str(soak).lower(), '-Dweft.teams=' + str(count), '-Dweft.run=' + str(sequence),
                                   '-jar', 'forge-1.16.5-36.2.42.jar', 'nogui'])


try:
    started = time.monotonic()
    seed = launch(server, 3, 0)
    clients = [client(name) for name in ('WeftA', 'WeftB')]
    if seed.wait(540) != 0 or 'WEFT_SEED_READY' not in (root / 'seed.log').read_text():
        raise RuntimeError('Seed failed')
    print('Seed ready', round(time.monotonic() - started, 1))
    for i, name in enumerate(['overlap-1'] if soak else ['off-1', 'one-1', 'overlap-1', 'overlap-2', 'one-2', 'off-2'], 1):
        path = root / name
        shutil.copytree(server, path, symlinks=True)
        count = ['off', 'one', 'overlap'].index(name.split('-')[0])
        srv = launch(path, count, i)
        wait('ready-' + str(i), srv, *clients)
        for player in ('WeftA', 'WeftB'):
            wait(player + '-' + str(i), srv, *clients)
        finish(srv)
        if 'WEFT_LOAD_COMPLETE ' + str(count) not in (root / (name + '.log')).read_text():
            raise RuntimeError('Missing results for ' + name)
        print(name, 'completed after', round(time.monotonic() - started, 1))
    (root / 'stop').touch()
    for player in clients:
        finish(player)
    print('WEFT_PACKETS_PASS')
finally:
    for proc, _ in processes:
        if proc.poll() is None:
            proc.terminate()
            try:
                proc.wait(20)
            except subprocess.TimeoutExpired:
                proc.kill()
                proc.wait()
