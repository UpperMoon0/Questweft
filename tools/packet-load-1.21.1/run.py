"""Run the generated development commands in a new offline GameTest world."""
import json
import os
from pathlib import Path
import shutil
import subprocess
import sys
import tempfile
import time

base = Path(sys.argv[1]).resolve() / 'neoforge-1.21.1/build/loopback'
pack = Path(sys.argv[2]).resolve(strict=True)
for helper in ['Loopback.java', 'LoopbackClient.java', 'PacketMeter.java']:
    source = base.parents[1] / 'src/multiplayer/java/dev/nstut/questweft' / helper
    if source.read_bytes() != Path(__file__).with_name(helper).read_bytes():
        raise RuntimeError(f'Please rebuild the test profile with the current {helper}')
root = Path(tempfile.mkdtemp(dir=base))
print(root, flush=True)
children = {}
deadline = time.monotonic() + 1100


def start(name):
    task = 'runClient' if name != 'server' else 'runGameTestServer'
    args = json.loads((base / (task + '.json')).read_text())
    vm = next(arg.replace("RunProgramArgs.txt", "RunVmArgs.txt") for arg in args if "RunProgramArgs.txt" in arg)
    if vm not in args:
        args.insert(1, vm)
    directory = root / name
    directory.mkdir(exist_ok=False)
    (directory / 'mods').mkdir(exist_ok=False)
    for jar in pack.glob('*.jar'):
        shutil.copy2(jar, directory / 'mods')
    args[1:1] = ['-Dquestweft.loopbackDir=' + str(root), '-XX:ActiveProcessorCount=1',
                 '-XX:TieredStopAtLevel=1', '-Xmx2700m']
    if name != 'server':
        (directory / 'config').mkdir()
        (directory / 'config/fml.toml').write_text('earlyWindowControl = false\n')
        args += ['--username', name, '--width', '640', '--height', '360',
                 '--quickPlayMultiplayer', '127.0.0.1:25698']
        (directory / 'options.txt').write_text('renderDistance:3\nsimulationDistance:5\nmaxFps:12\nguiScale:2\n')
    with (root / (name + '.log')).open('w') as stream:
        children[name] = subprocess.Popen(args, cwd=directory, stdout=stream, stderr=subprocess.STDOUT,
                                         env=dict(os.environ, QUESTWEFT_EDITOR_PACK='1', LP_NUM_THREADS='1', ALSOFT_DRIVERS='null'))


def wait_for(marker):
    while time.monotonic() < deadline:
        if marker in (root / 'server.log').read_text(errors='replace'):
            return
        for name, child in children.items():
            if child.poll() is not None:
                raise RuntimeError(f'{name} exited before {marker}, check {root}')
        time.sleep(1)
    raise TimeoutError(marker)


try:
    start('server')
    wait_for('METER_READY')
    start('WeftA')
    start('WeftB')
    wait_for('METER_PASS')
    if children['server'].wait(timeout=180) != 0:
        raise RuntimeError('GameTest failed')
    for line in (root / 'server.log').read_text(errors='replace').splitlines():
        if line.startswith('METER_'):
            print(line)
finally:
    for process in children.values():
        if process.poll() is None:
            process.terminate()
            try:
                process.wait(timeout=20)
            except subprocess.TimeoutExpired:
                process.kill()
                process.wait()
