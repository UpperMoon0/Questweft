"""Launch two isolated, regular Forge server processes from the five built JARs."""
import argparse
from hashlib import sha256
import os
from pathlib import Path
import shutil
import subprocess
import sys
import time
from zipfile import ZipFile

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from flat import seed_world, verify_world

if not __debug__:
    raise SystemExit('Assertions required')
parser = argparse.ArgumentParser()
parser.add_argument('template', type=Path)
parser.add_argument('out', type=Path)
parser.add_argument('jars', type=Path, nargs=5)
parser.add_argument('--port', type=int, default=25758)
args = parser.parse_args()
root = Path(__file__).resolve().parents[3]
java = Path(os.environ['JAVA8']).resolve() / 'bin/java'
template = args.template.resolve()
out = args.out.resolve()
assert not out.is_relative_to(template)
assert 'eula=true' in (template/'eula.txt').read_text().splitlines()
assert not (template/'world').exists()
out.mkdir()
server = out/'server'
server.mkdir()
seed_world(server/"world")
for name in ('eula.txt','forge-1.16.5-36.2.42.jar','minecraft_server.1.16.5.jar'):
    shutil.copy(template/name,server)
(server/'libraries').symlink_to((template/'libraries').resolve(strict=True),target_is_directory=True)
(server/'server.properties').write_text(f"""server-ip=127.0.0.1
server-port={args.port}
online-mode=false
enable-rcon=false
enable-query=false
view-distance=3
level-type=default
generate-structures=false
level-seed=1048576
spawn-protection=0
allow-nether=false
""")
mods = server/'mods'
mods.mkdir()
for p in (template/'mods').glob('*.jar'):
    if not p.name.lower().startswith('questweft'):
        shutil.copy(p,mods)
assert len(list(mods.glob('*.jar'))) == 10
for p in args.jars:
    assert p.is_file() and p.name.startswith('questweft-') and p.name.endswith('forge-1.16.5-0.0.1.jar')
    assert not (mods/p.name).exists()
    shutil.copy(p,mods)
    with ZipFile(mods/p.name) as jar:
        assert jar.read('LICENSE').startswith(b'MIT License')
        assert b'Implementation-Version: 0.0.1' in jar.read('META-INF/MANIFEST.MF')
        assert b'license="MIT"' in jar.read('META-INF/mods.toml')
        assert not any(name.endswith(('/Probe.class','/Workshop.class','/PacketLoad.class',
                                      '/AuthorClient.class','/HandInServer.class','/LegacyFactoryTest.class'))
                       for name in jar.namelist())
evidence = out/'evidence'
evidence.mkdir()
def hashes(folder):
    return ''.join(sha256(p.read_bytes()).hexdigest() + '  ' + p.name + '\n'
                   for p in sorted(folder.iterdir()) if p.is_file())
(evidence/'mods.sha256').write_text(hashes(mods))
quests = server/'config/ftbquests/quests'
chapters = quests/'chapters'
chapters.mkdir(parents=True)
for name in ('Questweft','Questweft-AE2','Questweft-Create','Questweft-Mekanism','Questweft-Refined-Storage'):
    repo = root.parent/name
    folder = repo/'forge-1.16.5/examples/chapters'
    if not folder.is_dir():
        folder = repo/'docs/evidence/1.16.5/chapters'
    files = list(folder.glob('*.snbt'))
    assert files, folder
    for path in files:
        assert not (chapters/path.name).exists()
        shutil.copy(path,chapters)
assert len(list(chapters.glob('*.snbt'))) == 6
shutil.copytree(chapters,evidence/'sources')
(evidence/'sources.sha256').write_text(hashes(chapters))
# Trigger FTB's real full write on load via its built-in fileVersion migration.
(quests/'data.snbt').write_text('{version: 12}\n')
for stage in ('initial','restart'):
    log = out/(stage+'.log')
    with log.open('wb') as stream:
        process = subprocess.Popen([java,'-XX:ActiveProcessorCount=2','-XX:TieredStopAtLevel=1','-Xmx2048m',
                    '-Dhttps.proxyHost=127.0.0.1','-Dhttps.proxyPort=1',
                    '-jar','forge-1.16.5-36.2.42.jar','nogui'],cwd=server,
                    stdin=subprocess.PIPE,stdout=stream,stderr=subprocess.STDOUT)
        try:
            deadline = time.monotonic()+240
            while b'Done (' not in log.read_bytes():
                if process.poll() is not None or time.monotonic()>deadline:
                    raise RuntimeError('Startup failed, inspect '+str(log))
                time.sleep(0.5)
            process.communicate(b'questweft receipts\nsave-all flush\nstop\n',timeout=120)
            assert process.returncode == 0
        finally:
            if process.poll() is None:
                process.kill()
                process.wait()
    logs = log.read_text().splitlines()
    assert not any('/ERROR]' in line or '/FATAL]' in line for line in logs), log
    linesummary = verify_world(server/'world')
    print(stage, linesummary)
    (evidence/(stage+'-world.txt')).write_text(linesummary+'\n')
    lines = [line for line in logs if any(word in line for word in
             ('Reloading ResourceManager','/ERROR]','/FATAL]','Loaded 1 chapter groups','Done (','open hand-in receipts','Saved the game','Stopping server',
              'prepared hand-in history','Starting minecraft server version','Starting Minecraft server on'))]
    (evidence/(stage+'.txt')).write_text('\n'.join(lines)+'\n')
    print(*lines,sep='\n')
    shutil.copytree(chapters,evidence/stage)
    assert 'version: 13' in (quests/'data.snbt').read_text()
    shutil.copy(quests/'data.snbt',evidence/(stage+'-data.snbt'))
    assert hashes(mods) == (evidence/'mods.sha256').read_text()
subprocess.run([sys.executable,'-B',Path(__file__).with_name('audit.py'),evidence],check=True)
