"""Run the long comparison in a private copy of the existing two-client fixture."""
from pathlib import Path
import shutil, subprocess, tempfile, sys
base = Path(__file__).resolve().parents[2]
pack = str(Path(sys.argv[1]).resolve(strict=True))
root = Path(tempfile.mkdtemp())
print(root, flush=True)
for name in ('gradle', 'gradlew', 'gradle.properties', 'settings.gradle', 'neoforge-1.21.1'):
    (root/name).symlink_to(base/name)
work = root/'tools/packet-load-1.21.1'
shutil.copytree(base/'tools/packet-load-1.21.1', work)
subprocess.run(['patch', 'Loopback.java', str(Path(__file__).resolve().with_name('connected.patch'))], cwd=work, check=True)
if '--transport' in sys.argv:
    subprocess.run(['patch', 'Loopback.java', str(Path(__file__).resolve().with_name('transport.patch'))], cwd=work, check=True)
with (root/'prepare.log').open('w') as log:
    subprocess.run(['bash','prepare.sh',pack,'--offline','-Dorg.gradle.jvmargs=-Xmx1300m'],cwd=work,stdout=log,stderr=subprocess.STDOUT,check=True)
project=(root/'prepare.log').read_text().splitlines()[0]
subprocess.run([sys.executable,'run.py',project,pack],cwd=work,check=True)
