"""Prepare an isolated integrated-world installation. Run the resulting client in a private Xvfb."""
import hashlib
import os
from pathlib import Path
import shutil
import sys

if not __debug__ or len(sys.argv)!=6:
    raise SystemExit('python3 -B integrated.py STOPPED_SERVER OFFLINE_INSTALL CLIENT_JSON RELEASES NEW_GAME')
src,home,cfg,releases,game=(Path(p).resolve() for p in sys.argv[1:])
assert not game.is_relative_to(src) and 'eula=true' in (src/'eula.txt').read_text().splitlines()
assert 'online-mode=false' in (src/'server.properties').read_text()
assert (src/'world/level.dat').exists()
assert not list((src/'world/playerdata').glob('*.dat'))
game.mkdir()
for name in ('config','defaultconfigs'):
    shutil.copytree(src/name,game/name)
shutil.copytree(src/'world',game/'saves/world')
def manifest(folder):
    return {p.name:hashlib.sha256(p.read_bytes()).hexdigest() for p in sorted(folder.glob('*.jar'))}
(game/'mods').mkdir()
replacement=manifest(releases)
assert len(replacement)==5 and set(replacement)=={p.name for p in (src/'mods').glob('questweft-*.jar')}
for p in (src/'mods').glob('*.jar'):
    shutil.copy(releases/p.name if p.name in replacement else p,game/'mods')
mods=manifest(src/'mods')
mods.update(replacement)
assert len(mods)==15 and mods==manifest(game/'mods')
(game/'mods.sha256').write_text(''.join(digest+'  '+name+'\n' for name,digest in mods.items()))
(game/'options.txt').write_text('renderDistance:3\nmaxFps:25\nenableVsync:false\nguiScale:2\n')
launcher=Path(__file__).resolve().with_name('client.py')
os.execv(sys.executable,[sys.executable,'-B',str(launcher),str(home),str(game),str(cfg),'WeftA','local'])
