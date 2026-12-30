"""Export and verify dedicated run ledgers and associated JFR windows."""
from pathlib import Path
import collections
import csv
import hashlib
import json
import math
import re
import shutil
import subprocess
import sys
import uuid

ORDER = ['one-1','overlap-1','off-1','overlap-2','off-2','one-2']
HERE = Path(__file__).parent.resolve()


def require(valid, message):
    if not valid:
        raise ValueError(message)


def digest(f):
    return hashlib.sha256(f.read_bytes()).hexdigest()


def export(raw, out):
    out.mkdir()
    jfr = HERE.parent/'factory-load-live/Samples.java'
    subprocess.run(['javac', '-proc:none', '-d', raw, jfr], check=True)
    manifest = {}
    for i, label in enumerate(ORDER):
        directory = raw/label
        text = (directory/'console.log').read_text(errors='replace')
        rows = [s[s.index('FACTORY_'):] for s in text.splitlines() if 'FACTORY_' in s]
        (out/(label+'.log')).write_text('\n'.join(rows)+'\n')
        shutil.copyfile(directory/'trace.csv', out/(label+'.csv'))
        for name in ['WeftA','WeftB']:
            player = uuid.UUID(bytes=hashlib.md5(('OfflinePlayer:'+name).encode()).digest(),version=3)
            shutil.copyfile(directory/'world/ftbquests'/(str(player)+'.json5'),out/(label+'-'+name+'.json5'))
        require('slain by' not in text and 'was killed' not in text,'Inconsistent player state')
        file = directory/'profile.jfr'
        manifest[label] = digest(file)
        samples = subprocess.check_output(['java','-Xmx256m','-XX:ActiveProcessorCount=1','-cp',raw,'Samples',file], text=True)
        start_end = read(out, label)
        start = start_end[0]['epoch_ms']
        end = start_end[-1]['epoch_ms'] + 1000
        relevant = [re.sub('0x[0-9a-fA-F]+','<class>',s) for s in samples.splitlines() if start <= int(s.split()[0]) < end]
        (out/(label+'.tsv')).write_text('\n'.join(relevant)+'\n')
    image = raw/'image'
    sha = hashlib.sha256()
    for f in sorted((image/'world').rglob('*')):
        if f.is_file():
            sha.update(f.relative_to(image/'world').as_posix().encode()+b'\0'+bytes.fromhex(digest(f)))
    (out/'inputs.json').write_text(json.dumps(dict(world=sha.hexdigest(),jfr=manifest,
        mods={p.name:digest(p) for p in sorted((image/'mods').glob('*.jar'))},
        scripts={p.name:digest(p) for p in [HERE/'Factory.java',HERE/'RepeatClient.java',HERE/'run.py',
                                           HERE.parent/'packet-load-26.1.2/PacketMeter.java']}),indent=2)+'\n')


def read(out, label):
    with (out/(label+'.csv')).open() as stream:
        return [{k:int(v) for k,v in row.items()} for row in csv.DictReader(stream)]


def audit(out, label):
    teams = ['off','one','overlap'].index(label[:-2])
    index = ORDER.index(label)
    log = (out/(label+'.log')).read_text().splitlines()
    require(len(log)==4 and log[0]==f'FACTORY_READY {index}' and log[-1]==f'FACTORY_PASS {index} {teams}',label)
    traffic = collections.Counter()
    for i, line in enumerate(log[1:3]):
        require(line.startswith('FACTORY_PACKETS Weft'+'AB'[i]+' Snapshot['), line)
        groups = re.findall(r'(\w+)=Count\[packets=(\d+), bytes=(\d+)\]',line)
        require([k for k,_,_ in groups] == ['inbound','outbound','ftbInbound','ftbOutbound',
                                             'questweftInbound','questweftOutbound'], line)
        name = ['WeftA','WeftB'][i]
        source = (out/(label+'-'+name+'.json5')).read_text()
        player = uuid.UUID(bytes=hashlib.md5(('OfflinePlayer:'+name).encode()).digest(),version=3)
        require(f'uuid: "{player.hex}"' in source,'Wrong saved player')
        progress = source.split('task_progress: {',1)[1].split('}',1)[0]
        expected = {'51004':1,'51005':1,'51006':9,**{str(51100+j):320 for j in range(16)}} if i<teams else {}
        require({k:int(v) for k,v in re.findall(r'"(\d+)": (\d+)',progress)}==expected,'Wrong saved progress: '+label+' '+name)
        for name, packets, size in groups:
            require(int(size)>=int(packets) and bool(int(size))==bool(int(packets)),line)
            if name in ('inbound','outbound'):
                require(int(packets)>0,line)
            if name=='ftbOutbound':
                # Resource reload can send a control message even to a locked team.
                require(int(packets)>=16*13 if i<teams else int(packets)<16,line)
            traffic[name] += int(packets)
            traffic[name+'Bytes'] += int(size)
    rows = read(out,label)
    require([r['sample'] for r in rows] == [*range(380), *range(540,560)],'Wrong samples')
    for a,b in zip(rows,rows[1:]):
        require(a['tick']<b['tick'] and a['epoch_ms']<=b['epoch_ms'],'Out-of-order samples')
        for k in ('credit0','craft0','job0','credit1','craft1','job1'):
            require(b[k]>=a[k],'Lost credit')
    for r in rows:
        n = r['sample']
        require(r['ns']>0 and (r['io_ns']>0)==(n in (330,350)),str(n))
        live = 20<=n<380
        require(r['loaded']==r['forced']==int(live),str(r))
        if n<20 or n>=540:
            require(all(r[k]==0 for k in ['current','previous','readings','searches','bindings','owners']),str(r))
        if 60<=n<380:
            require(r['current']==16*teams and r['readings']==4*teams and r['searches']==teams and r['bindings']==teams and r['owners']==3*teams,str(r))
        for i in range(2):
            iron,nuggets,x,y,z = [r[k+str(i)] for k in ('iron','nuggets','credit','craft','job')]
            if n<380:
                require(0<=iron<=1 and 0<=nuggets<=81 and nuggets%9==0,str(r))
                require((x,y)==((iron,nuggets//9) if i<teams else (0,0)),str(r))
                require(z==0 or (z==1 and nuggets==81 and i<teams),str(r))
                if n>=329:
                    require((iron,nuggets)==(1,81),str(r))
            if n>=329:
                require((x,y,z)==((1,9,1) if i<teams else (0,0,0)),str(r))
    events = [(int(ms), int(ns), frame) for ms,ns,frame in
              (s.split('\t',2) for s in (out/(label+'.tsv')).read_text().splitlines() if s)]
    steady = [r for r in rows if 100<=r['sample']<380 and not r['io_ns']]
    order = sorted(r['ns'] for r in steady)
    profiles = []
    for r in steady+[rows[330],rows[350]]:
        if r['ns'] < order[-1] and r['ns']<=50_000_000 and not r['io_ns']:
            continue
        begin = r['epoch_ms']
        matches = [(ns,f) for stamp,ns,f in events if stamp<begin+r['ns']/1e6+1 and stamp+ns/1e6>=begin]
        profiles.append(dict(sample=r['sample'],gc_ns=[ns for ns,f in matches if f=='GC'],
                             frames=collections.Counter(f.split(' > ')[0] for _,f in matches if f!='GC').most_common(4)))
    return dict(teams=teams,steady=len(order),over50=sum(t>50_000_000 for t in order),
                ms=[round(order[math.ceil(len(order)*p/100)-1]/1e6,3) for p in (50,95,99,100)],
                heap_mib=[round(rows[i]['heap']/1048576,2) for i in (19,-1)],
                io_ms=[round(rows[i]['io_ns']/1e6,3) for i in (330,350)],traffic=traffic,profiles=profiles)


if __name__=='__main__':
    out = Path(sys.argv[1])
    if len(sys.argv)==3:
        export(Path(sys.argv[2]),out)
    text = json.dumps({label:audit(out,label) for label in ORDER},indent=2)+'\n'
    if len(sys.argv)==3:
        (out/'summary.json').write_text(text)
    require((out/'summary.json').read_text()==text,'Summary mismatch')
    print('Six runs, 2400 samples and twelve connections checked')
