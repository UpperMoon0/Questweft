"""Run on a new disposable copy of the stopped 1.16.5 author/proxy-layout server."""
import hashlib
from pathlib import Path
import re
import shutil
import subprocess
import sys
import time

matrix = sys.argv[-1] == '--matrix'
source, jar, out, java = [Path(s).resolve() for s in sys.argv[1:5]]
assert len(sys.argv) == 5 + matrix
server = out / 'server'
chapter = Path('config/ftbquests/quests/chapters/000000000071A001.snbt')
teams = Path('world/ftbquests')
inputs = [chapter, *(p.relative_to(source) for p in sorted((source / teams).glob('*.snbt')))]
assert len(inputs) == 3 and 'eula=true' in (source / 'eula.txt').read_text()
assert 'server-ip=127.0.0.1' in (source / 'server.properties').read_text().splitlines()
assert not out.is_relative_to(source)
out.mkdir()
shutil.copytree(source, server, ignore=shutil.ignore_patterns('logs', 'disposable-only.jar'))
mods = server / 'mods'
shutil.copyfile(jar, mods / 'disposable-only.jar')
pair = ['Refined-Storage.jar', 'questweft-refined-storage-forge-1.16.5-0.0.1.jar']
ids = re.findall(r'id: "([A-F0-9]{16})"', (server / chapter).read_text())[2::2]
assert len(ids) == 9

def snapshot(name):
    dest = out / name
    dest.mkdir()
    for p in inputs:
        shutil.copyfile(server / p, dest / p.name)
    (dest / 'mods.sha256').write_text(''.join(
        f'{hashlib.sha256(p.read_bytes()).hexdigest()}  {p.name}\n' for p in sorted(mods.glob('*.jar'))))

snapshot('initial')
groups = {
    'create': ['Create.jar', 'flywheel-486392-3459739.jar', 'questweft-create-forge-1.16.5-0.0.1.jar'],
    'mekanism': ['Mekanism.jar', 'questweft-mekanism-forge-1.16.5-0.0.1.jar'],
    'ae2': ['AE2.jar', 'questweft-ae2-forge-1.16.5-0.0.1.jar'],
    'refined_storage': pair,
}
phases = ['present', 'core', *groups, 'restored'] if matrix else ['present', 'absent', 'restored']
for phase in phases:
    for key, names in groups.items():
        enabled = phase in ('present', 'restored', key) or (phase == 'absent' and names != pair)
        for name in names:
            a, b = mods / name, out / name
            if enabled and b.exists():
                b.rename(a)
            elif not enabled and a.exists():
                a.rename(b)
    print(phase, flush=True)
    log = out / (phase + '.log')
    before = {p: (server / p).stat().st_mtime_ns for p in inputs}
    with log.open('wb') as stream:
        process = subprocess.Popen([java, '-XX:ActiveProcessorCount=2', '-XX:TieredStopAtLevel=1',
            '-Xmx2304m', '-Dprobe.tasks=' + ','.join(ids), '-jar', 'forge-1.16.5-36.2.42.jar', 'nogui'],
            cwd=server, stdin=subprocess.PIPE, stdout=stream, stderr=subprocess.STDOUT)
        try:
            for _ in range(240):
                if process.poll() is not None:
                    raise RuntimeError(log)
                if b'RS_CHECK saved' in log.read_bytes():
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
    snapshot(phase)
    events = [line.split('RS_CHECK ')[-1] for line in log.read_text().splitlines()
              if 'RS_CHECK ' in line or 'Saved the game' in line or 'Stopping server' in line]
    for p in inputs:
        assert (server / p).stat().st_mtime_ns > before[p], p
        events.append('rewritten ' + p.name)
    (out / phase / 'events.txt').write_text('\n'.join(events) + '\n')
