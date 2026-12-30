import re,sys
from pathlib import Path
d=Path(sys.argv[1])
xp=items=initial=0
for name in ('WeftA','WeftB'):
    text=(d/(name+'.log')).read_text()
    for line in text.splitlines():
        if 'RACE ' in line or 'HISTORY_PASS' in line or 'HISTORY_CHAT' in line:
            print(line.strip())
    result,=re.findall(r'HISTORY_PASS '+name+r' bread=(\d+) xp=(\d+) progress=0',text)
    items+=int(result[0])
    xp+=int(result[1])
    initial+=int(re.search(r'RACE initial '+name+r' xp=(\d+)',text)[1])
assert (initial,xp,items)==(7,14,7)
receipts=list((d/'world/questweft/hand-ins').glob('*.receipt'))
assert len(receipts)==4 and all(b'SETTLED' in f.read_bytes() for f in receipts)
print("PASS 4 settled receipts, combined bread 7, XP 14")
