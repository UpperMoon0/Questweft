"""Launch disposable Forge 1.20.1 GameTest and two real development clients, on loopback only."""
import gzip
import hashlib
import json
import os
from pathlib import Path
import subprocess
import tempfile
import time
import uuid
import sys
import shutil

if os.environ.get('LOOPBACK_EULA') != 'true':
    raise SystemExit('Set LOOPBACK_EULA=true only after accepting the Minecraft EULA.')
base = Path(__file__).resolve().parents[2] / 'forge-1.20.1/build/loopback'
root = Path(tempfile.mkdtemp(dir=base))
print(root, flush=True)
restart = len(sys.argv) == 3 and sys.argv[1] == "--restart"
if restart:
    previous = Path(sys.argv[2]).resolve()
    if previous.parent != base or not (previous / "WeftB-split").is_file():
        raise RuntimeError("Expected completed disposable loopback run")
    shutil.copytree(previous / "server", root / "server")
children = {}
deadline = time.monotonic() + 1200


def check_receipt(player, units, suffix='.dat'):
    """Match the two typed fields of this fixture's receipt in either NBT key order."""
    offline = ('OfflinePlayer:' + player).encode()
    player_id = uuid.UUID(bytes=hashlib.md5(offline).digest(), version=3)
    player_file = root / 'server/world/playerdata' / (str(player_id) + suffix)
    saved = gzip.decompress(player_file.read_bytes())
    key = b'\x0a\x00\x13questweft:v1:71a017'
    terms = b'\x08\x00\x05terms\x00\x15minecraft:bread/3/1/7'
    paid = b'\x04\x00\x05units' + units.to_bytes(8, 'big')
    if not any(key + fields + b'\x00' in saved for fields in (terms + paid, paid + terms)):
        raise RuntimeError(f'{player} did not save {units} personal unit(s)')
    print(f'QUESTWEFT_LOCAL_SAVE {player} saved {units} personal unit(s)', flush=True)


def start(name, client='', rejoin=False):
    task = 'runClient' if client else 'runGameTestServer'
    launch = json.loads((base / (task + '.json')).read_text())
    command = ['java', *launch['args']]
    env = {**os.environ, **launch['env']}
    env.pop('JAVA_TOOL_OPTIONS', None)
    env.pop('_JAVA_OPTIONS', None)
    assert command[command.index('-cp') + 1]
    directory = root / name
    directory.mkdir(exist_ok=restart)
    if restart:
        command.insert(1, "-Dquestweft.restart=true")
    command[1:1] = ['-Dquestweft.loopbackDir=' + str(root), '-XX:ActiveProcessorCount=2',
                    '-XX:TieredStopAtLevel=1', '-Xmx2400m', '-Dquestweft.rejoin=' + str(rejoin).lower()]
    if not client:
        (directory / 'server.properties').write_text('level-type=minecraft:flat\ngenerate-structures=false\nserver-ip=127.0.0.1\n')
        (directory / 'eula.txt').write_text('eula=true\n')
    if client:
        assets = directory / 'assets'
        assets.mkdir()
        command[command.index('--assetsDir') + 1] = str(assets)
        (directory / 'config').mkdir()
        (directory / 'config/fml.toml').write_text('earlyWindowControl = false\n')
        for key in ('--username', '--width', '--height', '--uuid'):
            if key in command:
                at = command.index(key)
                del command[at:at+2]
        command += ['--username', client, '--width', '960', '--height', '540',
                    '--quickPlayMultiplayer', '127.0.0.1:25674']
        (directory / 'options.txt').write_text('onboardAccessibility:false\nguiScale:2\nsoundCategory_master:0.0\nrenderDistance:3\nsimulationDistance:5\nmaxFps:10\n')
    with (root / (name + '.log')).open('w') as stream:
        children[name] = subprocess.Popen(command, cwd=directory, env=env, stdout=stream, stderr=subprocess.STDOUT)


def wait_for(marker):
    while time.monotonic() < deadline:
        for name, process in children.items():
            if name != 'server' and process.poll() is not None and not (name == 'first' and process.returncode == 0):
                raise RuntimeError(f'{name} exited before {marker}, check {root}')
        for line in (root / 'server.log').read_text(errors='replace').splitlines():
            if marker in line:
                print(line[line.index(marker):], flush=True)
                return
        if children['server'].poll() is not None:
            raise RuntimeError(f'Server exited before {marker}, check {root}')
        time.sleep(2)
    raise TimeoutError(marker)


try:
    start('server')
    if restart:
        wait_for('QUESTWEFT_RESTART_READY')
        start('observer', 'WeftB')
        wait_for('QUESTWEFT_RESTART_PASS')
        if children['server'].wait(timeout=300) != 0:
            raise RuntimeError("Restart check failed")
        for key in ['below', 'above']:
            print((root / key).read_text())
        sys.exit(0)
    wait_for('QUESTWEFT_LOCAL_READY')
    start('first', 'WeftA')
    wait_for('WeftA joined the game')
    start('second', 'WeftB')
    wait_for('QUESTWEFT_LOCAL_REJOIN')
    if children['first'].wait(timeout=90) != 0:
        raise RuntimeError('First client failed to shut down')
    check_receipt('WeftA', 1)
    start('rejoin', 'WeftA', True)
    wait_for('QUESTWEFT_PARTY_READY')
    wait_for('QUESTWEFT_LOCAL_SYNC_OK')
    for marker in ['UUID', 'RACE', 'HAND_IN', 'REWARD', 'PERSONAL', 'SPLIT']:
        wait_for('QUESTWEFT_LOCAL_' + marker)
    if children['server'].wait(timeout=300) != 0:
        raise RuntimeError('GameTest failed')
    for player in ['WeftA', 'WeftB']:
        check_receipt(player, 3)
    for name in ['second', 'rejoin']:
        if children[name].poll() not in (None, 0):
            raise RuntimeError(f'{name} failed during disconnect')
    for key in ['WeftA-first', 'WeftB-first', 'WeftA-back', 'WeftB-after', 'WeftA-party', 'WeftB-party', 'WeftA-split', 'WeftB-split',
                'WeftA-edit', 'WeftB-edit', 'WeftA-reload']:
        print((root / key).read_text())
finally:
    for process in children.values():
        if process.poll() is None:
            process.terminate()
            try:
                process.wait(timeout=20)
            except subprocess.TimeoutExpired:
                process.kill()
                process.wait()
