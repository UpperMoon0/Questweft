"""Use a generated core runClient command with the installed core in isolated folders."""
import json
from pathlib import Path
import shutil
import subprocess
import sys
import zipfile

profile, core, target = (Path(arg).resolve() for arg in sys.argv[1:])
target.mkdir()
source = target / 'src/main/java/dev/nstut/questweft'
source.mkdir(parents=True)
shutil.copy2(Path(__file__).with_name('RecoveryClient.java'), source)
command = json.loads((profile / 'runClient.json').read_text())
for suffix in ('build/classes/java/main', 'build/resources/main'):
    old = str(profile / suffix)
    new = str(target / suffix)
    if sum(old in arg for arg in command) != 2:
        raise ValueError('Unexpected runClient profile')
    command = [arg.replace(old, new) for arg in command]
classes = target / 'build/classes/java/main'
resources = target / 'build/resources/main'
with zipfile.ZipFile(core) as archive:
    for member in archive.namelist():
        archive.extract(member, classes if member.endswith('.class') else resources)
subprocess.run(['javac', '-proc:none', '-cp', command[command.index('-cp') + 1],
                '-d', classes, source / 'RecoveryClient.java'], check=True)
(target / 'runClient.json').write_text(json.dumps(command))
