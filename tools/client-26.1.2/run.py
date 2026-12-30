"""Run the Java fixtures in fresh disposable profiles, retaining the generated commands."""
import json
import os
from pathlib import Path
import shutil
import subprocess
import sys
import tempfile
import time

base = Path(sys.argv[1]).resolve(strict=True)
pack = Path(sys.argv[2]).resolve(strict=True)
mode = sys.argv[3]
assert mode in ('diag', 'author', 'observer', 'absent')
source = Path(__file__).resolve().parent
root = Path(tempfile.mkdtemp(dir=base))
print(root, flush=True)
original = base / 'build/classes/java/main'
classes = root / 'classes'
shutil.copytree(original, classes)
cp = json.loads((base / 'runClient.json').read_text())
json5 = next((Path.home() / '.gradle/caches/modules-2/files-2.1/de.marhali/json5-java/3.0.0').glob('*/json5-java-3.0.0.jar'))
subprocess.run(['javac', '-J-XX:ActiveProcessorCount=1', '-J-XX:TieredStopAtLevel=1', '-J-Xmx256m',
                '-proc:none', '-cp', cp[cp.index('-cp') + 1] + ':' + str(json5), '-d', classes,
                source / '../../neoforge-26.1.2/src/main/java/dev/nstut/questweft/Bindings.java', source / '../../neoforge-26.1.2/src/main/java/dev/nstut/questweft/ProcessingTask.java',
                source / '../../neoforge-26.1.2/src/main/java/dev/nstut/questweft/api/Metrics.java',
                *source.glob('*.java')], check=True)
children = {}
player = 'WeftB' if mode == 'observer' else 'WeftA'
deadline = time.monotonic() + 960


def start(name, stage):
    task = 'runClient' if name != 'server' else 'runGameTestServer'
    args = [a.replace(str(original), str(classes)) for a in json.loads((base / (task + '.json')).read_text())]
    directory = root / stage
    directory.mkdir(exist_ok=False)
    (directory / 'mods').mkdir()
    for jar in ([] if mode == 'absent' else pack.glob('*.jar')):
        shutil.copy2(jar, directory / 'mods')
    args[1:1] = ['-Dquestweft.loopbackDir=' + str(root), '-Dquestweft.mode=' + mode,
                 '-XX:ActiveProcessorCount=1', '-XX:TieredStopAtLevel=1', '-Xmx2g']
    if name == 'server' and mode in ('observer', 'absent'):
        shutil.copytree(Path(sys.argv[4]) / 'server/config/ftbquests', directory / 'config/ftbquests')
        if mode == "observer":
            shutil.copytree(Path(sys.argv[4]) / 'previews', root / 'previews')
    if name != 'server':
        (directory / 'config').mkdir()
        (directory / 'config/fml.toml').write_text('earlyWindowControl = false\n')
        args += ['--username', name, '--width', '1280', '--height', '800',
                 '--quickPlayMultiplayer', '127.0.0.1:25699']
        (directory / 'options.txt').write_text('onboardAccessibility:false\nrenderDistance:3\nsimulationDistance:5\nmaxFps:14\nguiScale:2\n')
    with (root / (stage + '.log')).open('w') as stream:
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


def stop(child):
    if child.poll() is None:
        child.terminate()
        try:
            child.wait(timeout=20)
        except subprocess.TimeoutExpired:
            child.kill()
            child.wait()


try:
    start('server', 'server')
    wait_for('CLIENT26_READY')
    start(player, player)
    if mode == 'diag':
        for index, name in enumerate(('WeftB', 'WeftA')):
            wait_for('CLIENT26_SWITCH ' + str(index))
            stop(children.pop(player))
            player = name
            start(player, 'return' if index else player)
    wait_for('CLIENT26_PASS')
    if children['server'].wait(timeout=180) != 0:
        raise RuntimeError('GameTest failed')
    for file in sorted(root.glob('*.log')):
        for line in file.read_text().splitlines():
            if line.startswith(('CLIENT26_', 'EDIT_', 'DIAG_')):
                print(file.stem, line)
finally:
    for process in children.values():
        stop(process)
