from pathlib import Path
import gzip, json, shutil, sys
seed, target = map(Path,sys.argv[1:])
assert 'REPEAT_PASS phase=1' in (seed/'seed.log').read_text()
for folder in ['world','config']:
    shutil.copytree(seed/folder,target/folder)
(target/'ops.json').write_text(json.dumps([dict(uuid="7bbdb0b1-1967-335b-be5d-3c1a10fe3328", name="WeftA", level=2, bypassesPlayerLimit=False)]))
member = target/'world/data/ftb_lib/players/weftb.dat'
tag = gzip.decompress(member.read_bytes())
assert tag.count(b'rival') == 1
member.write_bytes(gzip.compress(tag.replace(b'rival',b'alpha')))
