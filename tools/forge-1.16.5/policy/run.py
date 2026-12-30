"""Build a separate integration with Java 8 and run two fresh, loopback-only dedicated servers."""
import hashlib
import json
from pathlib import Path
import sys
sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from flat import seed_world
import shutil
import subprocess
import time

template, client, jar, kube, rhino, java, out = [Path(x).resolve() for x in sys.argv[1:]]
here = Path(__file__).parent
assert 'eula=true' in (template / 'eula.txt').read_text()
assert not (template / 'world').exists() and not out.is_relative_to(template)
out.mkdir()
classes = out / 'classes'
(classes / 'META-INF').mkdir(parents=True)
lang = classes / 'assets/policy_example/lang'
lang.mkdir(parents=True)
(lang / 'en_us.json').write_text(json.dumps({
    'ftbquests.task.policy_example.furnaces': 'Furnaces',
    'ftbquests.task.policy_example.batch': 'Completed batches',
    'policy_example.amount': '%s furnaces',
    'policy_example.grouping': 'Grouping (blank or pairs)',
    'policy_example.bad_group': 'Use pairs or leave grouping blank.'
}))
(classes / 'META-INF/mods.toml').write_text('''modLoader="javafml"
loaderVersion="[36,)"
license="MIT"
[[mods]]
modId="policy_example"
version="0.0.1"
displayName="Questweft policy example"
[[dependencies.policy_example]]
modId="questweft"
mandatory=true
versionRange="[0.0.1]"
ordering="AFTER"
side="BOTH"
''')
# The author fixture exports its mapped dependencies in client.json. Exclude project outputs.
deps = [p for p in json.loads(client.read_text())['cp'].split(':') if p.endswith('.jar') and 'questweft' not in p.lower()]
subprocess.run([java / 'bin/javac', '-proc:none', '-cp', ':'.join([str(jar), *deps]),
                '-d', classes, here / 'Example.java'], check=True)
example = out / 'example.jar'
subprocess.run([java / 'bin/jar', 'cf', example, '-C', classes, '.'], check=True)
for label in ('without', 'with'):
    server = out / label
    shutil.copytree(template, server)
    seed_world(server / 'world')
    (server / 'server.properties').write_text('server-ip=127.0.0.1\nserver-port=25720\nonline-mode=false\n'
        'view-distance=3\nlevel-type=default\ngenerate-structures=false\nlevel-seed=1048576\n')
    mods = server / 'mods'
    for f in [jar, example]:
        shutil.copy(f, mods)
    if label == 'with':
        shutil.copy(kube, mods)
        shutil.copy(rhino, mods)
        scripts = server / 'kubejs/server_scripts'
        scripts.mkdir(parents=True)
        shutil.copy(here / 'commits.js', scripts)
    log = out / (label + '.log')
    with log.open('wb') as stream:
        process = subprocess.Popen([java / 'bin/java', '-XX:ActiveProcessorCount=2', '-XX:TieredStopAtLevel=1',
            '-Xmx2200m', '-jar', 'forge-1.16.5-36.2.42.jar', 'nogui'], cwd=server,
            stdin=subprocess.PIPE, stdout=stream, stderr=subprocess.STDOUT)
        try:
            for _ in range(180):
                if process.poll() is not None:
                    raise RuntimeError(log)
                if b'POLICY_OK' in log.read_bytes():
                    break
                time.sleep(1)
            else:
                raise TimeoutError(log)
            process.communicate(b'save-all flush\nstop\n', timeout=90)
            assert process.returncode == 0
        finally:
            if process.poll() is None:
                process.kill()
                process.wait()
    lines = log.read_text().splitlines()
    active = str(label == 'with').lower()
    assert sum('POLICY_SCRIPT_OK' in line for line in lines) == int(label == 'with')
    assert any('POLICY_OK' in line and line.endswith(f'kubejs={active} rhino={active}') for line in lines)
    assert any('Saved the game' in line for line in lines)
    print(label)
    for mod in sorted(mods.glob('*.jar')):
        print(hashlib.sha256(mod.read_bytes()).hexdigest(), mod.name)
    for line in lines:
        if any(marker in line for marker in ('POLICY_', 'Saved the game', 'Stopping server')):
            print(line)
