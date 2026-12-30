"""Summarize measured wall time and CPU samples from profile.sh."""
import csv
from pathlib import Path
import statistics
import sys

rows=list(csv.DictReader(Path(sys.argv[1]).open()))
slow=[r for r in rows if int(r['game_ns'])>50_000_000]
for k in ('game_ns','marker_ns','cpu_ns','observer_wall_ns','observer_cpu_ns'):
    v=sorted(int(r[k])/1e6 for r in rows)
    print(k,'ms median',statistics.median(v),'p95',v[len(v)*95//100],'p99',v[len(v)*99//100],'max',max(v))
print('over50',len(slow))
for k in ('cpu_ns','observer_wall_ns','observer_cpu_ns'):
    print(k,'over50 among slow',sum(int(r[k])>50_000_000 for r in slow))
print('cpu below half marker among slow',sum(int(r['cpu_ns'])*2<int(r['marker_ns']) for r in slow))
for r in sorted(slow,key=lambda r:-int(r['game_ns']))[:6]:
    print(r['sample'], *(int(r[k])/1e6 for k in ('game_ns','marker_ns','cpu_ns','observer_wall_ns','observer_cpu_ns')))
