"""Install a candidate over copies of matching stopped dedicated profiles."""
from pathlib import Path
import shutil
import sys
from matrix import stage

source,pack,target=map(Path,sys.argv[1:4])
target.mkdir()
for name in sys.argv[4:]:
    previous=source/name
    work=target/name
    work.mkdir()
    shutil.copytree(previous/'world',work/'world')
    shutil.copyfile(previous/'eula.txt',work/'eula.txt')
    (work/'libraries').symlink_to((previous/'libraries').resolve())
    (work/'mods.sha256').write_text(stage(pack,work/'mods',name))
