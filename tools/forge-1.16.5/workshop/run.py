"""Isolated 1.16.5 build and two offline server boots. Run at repository root."""
from pathlib import Path
import os
import shutil
import subprocess
import sys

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
shutil.copy(Path(__file__).with_name('Workshop.java'),build/'src/main/java/dev/nstut/questweft')
subprocess.run(['bash','gradlew','--max-workers=2','--offline','-p',build,
                '-Porg.gradle.java.installations.paths='+os.environ['JAVA8'],'test','reobfJar'],check=True)
server = out/'server'
server.mkdir()
(server/'libraries').symlink_to(template/'libraries',target_is_directory=True)
for name in ('eula.txt','forge-1.16.5-36.2.42.jar','minecraft_server.1.16.5.jar'):
    shutil.copy(template/name,server)
mods = server/'mods'
mods.mkdir()
for p in (template/'mods').glob('*.jar'):
    if p.name.startswith(('ftb-','architectury-','item-filters-')):
        shutil.copy(p,mods)
shutil.copy(build/'build/libs/questweft-forge-1.16.5-0.0.1.jar',mods/'disposable.jar')
(server/'server.properties').write_text("""server-ip=127.0.0.1
server-port=25739
online-mode=false
view-distance=3
level-type=flat
generate-structures=false
spawn-protection=0
level-seed=1048576
""")
chapters = server/'config/ftbquests/quests/chapters'
chapters.mkdir(parents=True)
shutil.copy(module/'examples/chapters/000000000072B000.snbt',chapters)
for stage in ('initial','restart'):
    log = out/(stage+'.log')
    with log.open('wb') as stream:
        subprocess.run([java,'-Dworkshop=true','-Drestart='+str(stage=='restart').lower(),
                        '-XX:ActiveProcessorCount=2','-XX:TieredStopAtLevel=1','-Xmx1600m',
                        '-Dhttps.proxyHost=127.0.0.1','-Dhttps.proxyPort=1',
                        '-jar','forge-1.16.5-36.2.42.jar','nogui'],cwd=server,timeout=240,
                       stdout=stream,stderr=subprocess.STDOUT,stdin=subprocess.DEVNULL,check=True)
    lines = [line for line in log.read_text().splitlines() if 'WORKSHOP ' in line]
    assert len(lines) == (4 if stage=='initial' else 1), lines
    print(*lines,sep='\n')
    shutil.copytree(server/'world/ftbquests',out/stage)
    shutil.copy(chapters/'000000000072B000.snbt',out/stage)
