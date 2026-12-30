"""Run disposable two-client offline Forge acceptance with a fresh results directory."""
import argparse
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

parser = argparse.ArgumentParser(description=__doc__)
for arg in ('template', 'build', 'root'):
    parser.add_argument(arg, type=Path)
parser.add_argument('resume', nargs='?', type=Path)
parser.add_argument('--desktop', action='store_true', help='Use 1440x900 for the author instead of 800x480')
parser.add_argument('--menu-only', action='store_true', help='Stop after the author and server have saved and exited')
parser.add_argument('--example', type=Path, help='Replace the disposable author chapter before reader startup')
parser.add_argument("--port", type=int, default=25689)
parser.add_argument('--payment', action='store_true', help='Author a hand-in and debit on the second client')
parser.add_argument('--selectors', action='store_true', help='Exercise native ID search and a separate policy provider')
args = parser.parse_args()
if args.selectors and (args.payment or args.menu_only or args.resume or args.example):
    parser.error('Selectors require both phases on a blank world')
if args.payment and (args.resume or args.menu_only or args.example):
    parser.error('Payment requires both phases on a blank world')
if args.example and (args.menu_only or args.example.name != '000000000071A001.snbt'):
    parser.error('Expected a reader phase and the One Minute Factory chapter')
if args.resume and args.menu_only:
    parser.error('A reader restart cannot be combined with --menu-only')
template, build, root = (p.resolve() for p in (args.template, args.build, args.root))
assert 'eula=true' in (template / 'eula.txt').read_text()
cfg = json.loads((build / 'client.json').read_text())
assert cfg['env']['MOD_CLASSES'] and cfg['main']
java = str(Path(os.environ['JAVA8']) / 'bin/java')
root.mkdir()
(root / 'disposable-author').touch()
if args.selectors:
    (root / 'selectors').touch()
if args.payment:
    (root / 'payment').touch()
server = root / 'server'
server.mkdir()
(server / 'libraries').symlink_to(template / 'libraries', target_is_directory=True)
for file in ('eula.txt', 'forge-1.16.5-36.2.42.jar', 'minecraft_server.1.16.5.jar'):
    shutil.copy(template / file, server)
mods = server / 'mods'
shutil.copytree(template / 'mods', mods)
shutil.copy(build / 'disposable-only.jar', mods)
if not args.resume:
    seed_world(server / 'world')
(server / 'server.properties').write_text(f'''server-ip=127.0.0.1
server-port={args.port}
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
cycles = (1,) if args.menu_only else (1, 2)
if args.resume:
    source = args.resume.resolve()
    if not (source / 'saved').exists() or (source / 'reader').exists():
        raise ValueError("Expected stopped author server before second player joined")
    for name in ('world', 'config'):
        shutil.copytree(source / 'server' / name, server / name)
    shutil.copytree(source / 'quests-first', root / 'quests-first')
    for name in ('cancelled.snbt', 'WeftA-first.log', 'server-first.log', 'saved', 'stop-first'):
        shutil.copy(source / name, root / name)
    if (source / 'WeftA/screenshots/placement.png').is_file():
        shutil.copytree(source / 'WeftA/screenshots', root / 'WeftA/screenshots')
    cycles = (2,)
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
    end = time.monotonic() + 660
    while not (root / marker).exists():
        for proc, label in processes:
            if proc in alive and proc.poll() is not None:
                raise RuntimeError(label + ' exited before ' + marker)
        if time.monotonic() >= end:
            raise TimeoutError(marker)
        time.sleep(.25)
    print('WEFT_AUTHOR', marker, flush=True)


def client(name, stage):
    path = root / name
    path.mkdir(exist_ok=True)
    shutil.copytree(build / 'mapped', path / 'mods', dirs_exist_ok=True)
    width, height = ('1440', '900') if args.desktop and stage == 'first' else ('800', '480')
    scale = 2
    (path / 'options.txt').write_text(f'tutorialStep:none\nrenderDistance:3\nmaxFps:25\nenableVsync:false\nguiScale:{scale}\n')
    digest = hashlib.md5(('OfflinePlayer:' + name).encode()).digest()
    player = uuid.UUID(bytes=digest, version=3)
    return start(path, name + '-' + stage,
                 ['-Xmx2304m', '-Dweft.client=' + stage] + cfg['vm']
                 + ['-cp', cfg['cp'], cfg['main']] + cfg['args']
                 + ['--username', name, '--uuid', str(player), '--accessToken', '0', '--server', '127.0.0.1',
                    '--port', str(args.port), '--width', width, '--height', height], cfg['env'])


def finish(process):
    if process.wait(90) != 0:
        raise RuntimeError('Unexpected exit ' + str(process.returncode))


try:
    for cycle in cycles:
        stage = 'first' if cycle == 1 else 'restart'
        if cycle == 2 and args.example:
            target = server / 'config/ftbquests/quests/chapters' / args.example.name
            assert target.is_file()
            shutil.copyfile(args.example, target)
            print('WEFT_IMPORT', hashlib.sha256(target.read_bytes()).hexdigest())
        srv = start(server, 'server-' + stage, ['-Xmx2304m', '-Dforge.readTimeout=150', '-Dweft.restart=' + str(cycle == 2).lower(),
                                              '-jar', 'forge-1.16.5-36.2.42.jar', 'nogui'])
        wait('boot' + str(cycle), srv)
        player = client('WeftA' if cycle == 1 else 'WeftB', stage)
        wait('saved' if cycle == 1 else 'verified', srv, player)
        (root / ('stop-' + stage)).touch()
        finish(player)
        srv.stdin.write(b'stop\n')
        srv.stdin.flush()
        finish(srv)
        shutil.copytree(server / 'config/ftbquests/quests', root / ('quests-' + stage))
    print('WEFT_MENU_PASS' if args.menu_only else 'WEFT_AUTHOR_PASS')
finally:
    for proc, _ in processes:
        if proc.poll() is None:
            proc.terminate()
            try:
                proc.wait(20)
            except subprocess.TimeoutExpired:
                proc.kill()
                proc.wait()
