"""Isolated 1.16.5 build and three offline server boots. Run at repository root."""
from pathlib import Path
import sys
sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from flat import seed_world
import os, time
from seed import seed
import shutil
import subprocess

template, out = [Path(x).resolve() for x in sys.argv[1:]]
assert 'eula=true' in (template/'eula.txt').read_text().splitlines()
assert not out.is_relative_to(template)
java = Path(os.environ['JAVA8'])/'bin/java'
out.mkdir()
module = Path('forge-1.16.5')
if Path('gradle/release.gradle').exists():
    (out/'gradle').mkdir()
    shutil.copy('gradle/release.gradle',out/'gradle')
    shutil.copy('LICENSE',out)
build = out/'forge-1.16.5'
build.mkdir()
for name in ('build.gradle','settings.gradle'):
    shutil.copy(module/name,build)
shutil.copytree(module/'src',build/'src')
shutil.copy(Path(__file__).with_name('Probe.java'),build/'src/main/java/dev/nstut/questweft')
subprocess.run(['bash','gradlew','--max-workers=2','--offline','-p',build,
                '-Porg.gradle.java.installations.paths='+os.environ['JAVA8'],'test','reobfJar'],check=True)
for count in (10000,100000,0):
    server = out/str(count)
    server.mkdir()
    if count:
        seed(server/'world/questweft/hand-ins',count)
    else:
        directory = server/'world/questweft/hand-ins'
        directory.mkdir(parents=True)
        (directory/'00000000-0000-0000-0000-000000000001.receipt').write_bytes(b'\x00\x00\x00\x01\x00\x24abcd')
    (server/'libraries').symlink_to(template/'libraries',target_is_directory=True)
    for name in ('eula.txt','forge-1.16.5-36.2.42.jar','minecraft_server.1.16.5.jar'):
        shutil.copy(template/name,server)
    mods = server/'mods'
    mods.mkdir()
    for p in (template/'mods').glob('*.jar'):
        if p.name.startswith(('ftb-','architectury-','item-filters-')):
            shutil.copy(p,mods)
    shutil.copy(build/'build/libs/questweft-forge-1.16.5-0.0.1.jar',mods/'disposable.jar')
    seed_world(server / 'world')
    (server/'server.properties').write_text("""server-ip=127.0.0.1
server-port=25738
    online-mode=false
    view-distance=3
    level-type=default
    generate-structures=false
    spawn-protection=0
    level-seed=1048576
    """)
    chapters = server/'config/ftbquests/quests/chapters'
    chapters.mkdir(parents=True)
    shutil.copy(module/'examples/chapters/000000000072B000.snbt',chapters)
    (chapters/'000000000072B010.snbt').write_text("""{
        id: "000000000072B010"
        filename: "000000000072B010"
        quests: [{
            id: "000000000072B011"
            tasks: [{id: "000000000072B111", type: "questweft:fluid_production", scope: "LINKED", count: 200L}]
            rewards: [{id: "000000000072B112", type: "xp", xp: 5}]
        }]
    }""")
    log = out/(str(count)+'.log')
    start = time.monotonic()
    with log.open('wb') as stream:
        subprocess.run([java,'-Ddamaged='+str(count==0).lower(),
                        '-XX:ActiveProcessorCount=2','-XX:TieredStopAtLevel=1','-Xmx1050m',
                        '-Dhttps.proxyHost=127.0.0.1','-Dhttps.proxyPort=1',
                        '-jar','forge-1.16.5-36.2.42.jar','nogui'],cwd=server,timeout=320,
                       stdout=stream,stderr=subprocess.STDOUT,stdin=subprocess.DEVNULL,check=True)
    text = log.read_text()
    print('history',count,'boot through shutdown seconds',round(time.monotonic()-start,3))
    for line in text.splitlines():
        if any(word in line for word in ('prepared hand-in','RECEIPT_PAGE','RECEIPT_PROBE','Truncated receipt','Untrusted hand-in','Done (')):
            print(line)
    assert text.count('RECEIPT_PROBE')==1
    if count:
        import re, uuid
        ids = re.findall(r'DEBITED ([0-9a-f-]{36}) player=', text)
        assert ids == [str(uuid.UUID(int=i)) for i in range(10,201,10)], ids
        assert text.index('prepared hand-in') < text.index('Done (') < text.index('RECEIPT_PROBE')
    else:
        assert 'Truncated receipt' in text and 'Untrusted hand-in' in text and 'warning=true' in text
