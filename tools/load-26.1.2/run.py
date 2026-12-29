"""Run serial, isolated NeoForge 26.1.2 servers against an immutable pair of RS jars."""
import hashlib
import json
from pathlib import Path
import shutil
import subprocess
import sys
import tempfile

project = Path(sys.argv[1]).resolve(strict=True)
mods = Path(sys.argv[2]).resolve(strict=True)
root = Path(tempfile.mkdtemp(dir=project))
print(root, flush=True)
command = json.loads((project / 'runGameTestServer.json').read_text())
jars = sorted(mods.glob('*.jar'))
if len(jars) != 2:
    raise ValueError('Expected Refined Storage and its Questweft adapter')
flags = ['-XX:ActiveProcessorCount=2', '-XX:TieredStopAtLevel=1', '-Xms512m', '-Xmx2304m']
(root / 'inputs.sha256').write_text(''.join(
    hashlib.sha256(p.read_bytes()).hexdigest() + '  ' + p.name + '\n'
    for p in jars + [project / 'src/main/java/dev/nstut/questweft/Load.java']))
for label in ['one-1', 'overlap-1', 'off-1', 'overlap-2', 'off-2', 'one-2']:
    count = ['off', 'one', 'overlap'].index(label[:-2])
    world = root / label
    (world / 'mods').mkdir(parents=True)
    for jar in jars:
        shutil.copy2(jar, world / 'mods')
    print('Starting', label, flush=True)
    args = command[:1] + flags + ['-Dquestweft.teams=' + str(count)] + command[1:]
    log = world / 'server.log'
    with log.open('w') as stream:
        result = subprocess.run(args, cwd=world, stdout=stream, stderr=subprocess.STDOUT, timeout=600)
    output = log.read_text(errors='replace')
    if result.returncode or f'LOAD26 passed teams={count}' not in output or 'All 2 required tests passed' not in output:
        raise RuntimeError(f'GameTest failed, check {log}')
    shutil.copyfile(world / 'load.csv', root / (label + '.csv'))
    with (root / 'runs.txt').open('a') as logbook:
        print(label, file=logbook)
        for line in output.splitlines():
            if 'LOAD26' in line or 'required tests passed' in line:
                print(line, file=logbook)
    print('Passed', label, flush=True)
