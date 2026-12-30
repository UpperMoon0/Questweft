"""Use the repeat and integrated fixtures' tested hand-in definitions."""
import sys
from pathlib import Path
here=Path(__file__).resolve().parent
sys.path.insert(0,str(here.parent/'installed-1.21.1'))
from play import CHAPTER
version,folder=sys.argv[1:]
ext='json5' if version=='26.1.2' else 'snbt'
shared=(here.parent/('repeat-'+version)/('chapter.'+ext)).read_text()
shared=shared.replace('can_repeat: true','can_repeat: false').replace('no_toast','disabled')
personal=CHAPTER.replace('75100','75200').replace('personal_xp: 7','personal_xp: 5')
if ext=='snbt':
    personal=personal.replace(',\n','\n').replace('count: 3','count: 3L')
for i,data in [(1,shared),(2,personal)]:
    (Path(folder)/f'000000000075{i}001.{ext}').write_text(data)
