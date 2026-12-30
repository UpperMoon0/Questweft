"""Isolated 1.16.5 build and two offline server boots. Run at repository root."""
from pathlib import Path
import sys
sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from flat import seed_world
import os
import shutil
import subprocess

template, out, *optional = [Path(x).resolve() for x in sys.argv[1:]]
assert len(optional) in (0,3), "optional arguments are example.jar kubejs.jar rhino.jar"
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
if optional:
    shutil.copy(Path(__file__).with_name('WorkshopBridge.java'),build/'src/main/java/dev/nstut/questweft')
    with (build/'src/main/resources/kubejs.plugins.txt').open('a') as plugins:
        plugins.write('\ndev.nstut.questweft.WorkshopBridge\n')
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
seed_world(server / 'world')
(server/'server.properties').write_text("""server-ip=127.0.0.1
server-port=25739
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
shutil.copy(Path(__file__).with_name('000000000072B030.snbt'),chapters)
if optional:
    for jar in optional:
        shutil.copy(jar,mods)
    scripts=server/'kubejs/server_scripts'
    scripts.mkdir(parents=True)
    root=Path(__file__).parent
    shutil.copy(root.parent/'policy/commits.js',scripts)
    shutil.copy(root/'machine.js',scripts)
    shutil.copy(root/'000000000072B020.snbt',chapters)
for stage in ('initial','restart'):
    log = out/(stage+'.log')
    with log.open('wb') as stream:
        subprocess.run([java,'-Dworkshop=true','-Dscripted='+str(bool(optional)).lower(),'-Drestart='+str(stage=='restart').lower(),
                        '-XX:ActiveProcessorCount=2','-XX:TieredStopAtLevel=1','-Xmx1150m',
                        '-Dhttps.proxyHost=127.0.0.1','-Dhttps.proxyPort=1',
                        '-jar','forge-1.16.5-36.2.42.jar','nogui'],cwd=server,timeout=420,
                       stdout=stream,stderr=subprocess.STDOUT,stdin=subprocess.DEVNULL,check=True)
    linked=[line for line in log.read_text().splitlines() if 'LINKED_BATCH ' in line]
    assert len(linked)==(4 if stage=='initial' else 1), linked
    print(*linked,sep='\n')
    lines = [line for line in log.read_text().splitlines() if 'WORKSHOP ' in line]
    assert len(lines) == (4 if stage=='initial' else 1), lines
    if optional:
        scripted=[line for line in log.read_text().splitlines() if 'SCRIPT_BATCH ' in line]
        assert len(scripted)==1, scripted
        print(*scripted)
    print(*lines,sep='\n')
    shutil.copytree(server/'world/ftbquests',out/stage)
    shutil.copy(chapters/'000000000072B000.snbt',out/stage)
