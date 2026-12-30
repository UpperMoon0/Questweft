"""Start one offline recovery client using a temporary development profile."""
import json
import os
from pathlib import Path
import shutil
import sys

base = Path(sys.argv[1]).resolve(strict=True)
root = Path.cwd()
source = base / 'src/main/java/dev/nstut/questweft/RecoveryClient.java'
if source.read_bytes() != Path(__file__).with_name(source.name).read_bytes():
    raise RuntimeError('Rebuild the development profile with the current RecoveryClient')
args = json.loads((base / 'runClient.json').read_text())
vm = next(arg.replace('RunProgramArgs.txt', 'RunVmArgs.txt') for arg in args if 'RunProgramArgs.txt' in arg)
if vm not in args:
    args.insert(1, vm)
args[1:1] = ['-Dweft.control=' + str(root), '-XX:ActiveProcessorCount=1',
             '-XX:TieredStopAtLevel=1', '-Xmx1750m']
args += ['--username', 'WeftA', '--width', '640', '--height', '360']
directory = root / 'client'
directory.mkdir()
(directory / 'mods').mkdir()
for jar in (root / 'mods').glob('*refined*.jar'):
    shutil.copy2(jar, directory / 'mods')
(directory / 'config').mkdir()
(directory / 'config/fml.toml').write_text('earlyWindowControl = false\n')
(directory / 'options.txt').write_text('onboardAccessibility:false\nrenderDistance:3\nsimulationDistance:5\nmaxFps:12\nguiScale:2\n')
os.chdir(directory)
os.environ.update(LP_NUM_THREADS='1', ALSOFT_DRIVERS='null')
os.execv(args[0], args)
