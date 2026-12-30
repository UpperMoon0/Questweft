"""Disposable offline FTB Teams and FTB Chunks test for Forge 1.16.5."""
from pathlib import Path
import os
import shutil
import subprocess
import sys

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from flat import seed_world, verify_world

if not __debug__:
    raise SystemExit('Assertions required')
template,out,chunks = [Path(x).resolve() for x in sys.argv[1:]]
assert chunks.name=='ftb-chunks-forge-1605.3.4-build.220.jar'
assert 'eula=true' in (template/'eula.txt').read_text().splitlines()
assert not out.is_relative_to(template)
java = Path(os.environ['JAVA8'])/'bin/java'
out.mkdir()
module = Path('forge-1.16.5')
(out/'gradle').mkdir()
shutil.copy('gradle/release.gradle',out/'gradle')
shutil.copy('LICENSE',out)
build = out/'forge-1.16.5'
build.mkdir()
for name in ('build.gradle','settings.gradle'):
    shutil.copy(module/name,build)
shutil.copytree(module/'src',build/'src')
shutil.copy(Path(__file__).with_name('PartyCheck.java'),build/'src/main/java/dev/nstut/questweft')
subprocess.run(['flock','/tmp/q16grad.lock','bash','gradlew','--max-workers=2','--offline','-p',build,
                '-Porg.gradle.java.installations.paths='+os.environ['JAVA8'],'test','reobfJar'],check=True)
server = out/'server'
server.mkdir()
seed_world(server/"world")
(server/'libraries').symlink_to(template/'libraries',target_is_directory=True)
for name in ('eula.txt','forge-1.16.5-36.2.42.jar','minecraft_server.1.16.5.jar'):
    shutil.copy(template/name,server)
mods = server/'mods'
mods.mkdir()
for p in (template/'mods').glob('*.jar'):
    if p.name.startswith(('ftb-','architectury-','item-filters-')):
        shutil.copy(p,mods)
shutil.copy(chunks,mods)
shutil.copy(build/'build/libs/questweft-forge-1.16.5-0.0.1.jar',mods/'disposable.jar')
(server/'server.properties').write_text("""server-ip=127.0.0.1
server-port=25759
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
(chapters/'000000000072B200.snbt').write_text("""{
    id: "000000000072B200"
    filename: "000000000072B200"
    quests: [{
        id: "000000000072B201"
        tasks: [{
            id: "000000000072B211"
            type: "questweft:items"
            filter: "minecraft:bread"
            scope: "LINKED"
            aggregation: "SUM"
            threshold: 100L
        }]
    }]
}""")
log=out/'server.log'
with log.open('wb') as stream:
    subprocess.run(['flock','/tmp/q16load.lock','timeout','240s',java,'-DpartyCheck=true',
                    '-XX:ActiveProcessorCount=2','-XX:TieredStopAtLevel=1','-Xmx1600m',
                    '-Dhttps.proxyHost=127.0.0.1','-Dhttps.proxyPort=1',
                    '-jar','forge-1.16.5-36.2.42.jar','nogui'],cwd=server,
                   stdout=stream,stderr=subprocess.STDOUT,stdin=subprocess.DEVNULL,check=True)
print(verify_world(server/'world'))
lines = [line for line in log.read_text().splitlines() if 'PARTY_CHECK ' in line]
print(*lines,sep='\n')
assert len(lines)==6 and 'Encountered an unexpected exception' not in log.read_text(),lines
