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
for helper in ['Loopback.java', 'LoopbackClient.java', 'EditorTargets.java']:
    source = base.parents[1] / 'src/multiplayer/java/dev/nstut/questweft' / helper
    if source.read_bytes() != Path(__file__).with_name(helper).read_bytes():
        raise RuntimeError(f'Please rebuild the test profile with the current {helper}')
editor = base.parents[1] / 'src/multiplayer/java/dev/nstut/questweft/EditorInteraction.java'
expected = Path(__file__).resolve().parents[2] / 'neoforge-1.21.1/src/editorTest/java/dev/nstut/questweft/EditorInteraction.java'
if editor.read_bytes() != expected.read_bytes():
    raise RuntimeError("Rebuild with the current editor checks")
restart = len(sys.argv) == 4
root = Path(tempfile.mkdtemp(dir=base))
if restart:
    old = Path(sys.argv[3]).resolve(strict=True)
    if old.parent != base or not (old / 'saved').is_file():
        raise RuntimeError('Supply completed author run from the same profile')
    shutil.copytree(old / 'server', root / 'server')
    shutil.copytree(old / 'previews', root / 'previews')
print(root, flush=True)
children = {}
deadline = time.monotonic() + 1100


def start(name):
    task = 'runClient' if name == 'client' else 'runGameTestServer'
    args = json.loads((base / (task + '.json')).read_text())
    vm = next(arg.replace("RunProgramArgs.txt", "RunVmArgs.txt") for arg in args if "RunProgramArgs.txt" in arg)
    if vm not in args:
        args.insert(1, vm)
    directory = root / name
    directory.mkdir(exist_ok=restart)
    (directory / 'mods').mkdir(exist_ok=restart)
    for jar in pack.glob('*.jar'):
        shutil.copy2(jar, directory / 'mods')
    args[1:1] = ['-Dquestweft.observe=' + str(restart).lower(), '-Dquestweft.loopbackDir=' + str(root), '-XX:ActiveProcessorCount=1',
                 '-XX:TieredStopAtLevel=1', '-Xmx2700m']
    if name == 'client':
        (directory / 'config').mkdir()
        (directory / 'config/fml.toml').write_text('earlyWindowControl = false\n')
        args += ['--username', 'WeftReader' if restart else 'WeftAuthor', '--width', '1100', '--height', '720',
                 '--quickPlayMultiplayer', '127.0.0.1:25697']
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
    wait_for('EDIT_READY')
    start('client')
    wait_for('EDIT_PASS')
    if children['server'].wait(timeout=180) != 0:
        raise RuntimeError('GameTest failed')
    for name in ['server', 'client']:
        for line in (root / (name + '.log')).read_text(errors='replace').splitlines():
            if line.startswith('EDIT_'):
                print(line)
    if not restart:
        (root / 'saved').touch()
finally:
    for process in children.values():
        if process.poll() is None:
            process.terminate()
            try:
                process.wait(timeout=20)
            except subprocess.TimeoutExpired:
                process.kill()
                process.wait()
