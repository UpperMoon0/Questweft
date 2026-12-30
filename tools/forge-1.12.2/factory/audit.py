"""Audit only measured rows from the legacy disposable factory fixture."""
import argparse
import ast
import math
from pathlib import Path
import re
from statistics import median


def require(value, reason):
    if not value:
        raise ValueError(reason)


def records(lines):
    return [line.split('FACTORY ', 1)[1] for line in lines if 'FACTORY ' in line]


def restart(rows):
    expected = {
        'loaded': 't=0 pending=6 ingots=0 team=0 rival=0 lanes=[0, 0, 0] slot8=64xtile.dirt@0',
        'blocked': 't=250 pending=4 ingots=2 team=2 rival=0 lanes=[0, 50, 50] slot8=64xtile.dirt@0',
        'drained': 't=660 pending=0 ingots=6 team=6 rival=0 lanes=[0, 0, 0] slot8=2xitem.ingotIron@0',
    }
    required = []
    for mode in ['force', 'clean', 'baseline']:
        for stage in ['loaded', 'blocked']:
            required.append(mode + ' ' + stage + ' ' + expected[stage])
        if mode != 'baseline':
            required.append('resume loaded ' + expected['blocked'].replace('t=250', 't=0'))
            required.append('resume blocked ' + expected['blocked'])
            mode = 'resume'
        required.extend([mode + ' drained ' + expected['drained'], 'PASS ' + mode])
    observed = [row for row in rows if not row.startswith(('seed ', 'load', 'PASS load')) and 'saveNs=' not in row]
    require(observed == required, 'unexpected restart rows ' + repr(observed))
    print('Restart checks passed for forced, clean and uninterrupted runs.')


def create(rows):
    required = []
    for mode in ['force', 'clean', 'baseline']:
        required.extend([
            mode + ' loaded t=0 wool=2 string=0 team=0 rival=0 work=0 rpm=0.0 slot1=64xtile.dirt@0',
            mode + ' blocked t=15 wool=2 string=0 team=0 rival=0 work=0 rpm=16.0 slot1=64xtile.dirt@0',
            mode + ' active t=38 wool=1 string=2 team=1 rival=0 work=16 rpm=16.0 slot1=2xitem.string@0',
        ])
        if mode != 'baseline':
            required.append('resume loaded t=0 wool=1 string=2 team=1 rival=0 work=16 rpm=0.0 slot1=2xitem.string@0')
            mode = 'resume'
        required.extend([mode + ' drained t=155 wool=0 string=4 team=2 rival=0 work=0 rpm=16.0 slot1=4xitem.string@0',
                         'PASS ' + mode])
    observed = [row for row in rows if not row.startswith('seed ') and 'saveNs=' not in row]
    require(observed == required, 'unexpected mill rows ' + repr(observed))
    print('Mill checks passed for forced, clean and uninterrupted runs.')


def load(rows):
    count = [0, 0, 0]
    traces = set()
    rows = [row for row in rows if row.startswith(('load', 'PASS load'))]
    require(len(rows) == 30, 'expected six trials of five rows')
    print('teams,repeat,median_ms,p95_ms,p99_ms,max_ms,over50,heap_bytes,save_ms,idle_heap_bytes')
    for index in range(0, len(rows), 5):
        start, raw, result, save, idle = rows[index:index+5]
        mode = start.split()[0]
        n = int(mode[-1])
        count[n] += 1
        require(start == mode + ' loaded t=0 pending=6 ingots=0 team=0 rival=0 lanes=[0, 0, 0] slot8=64xtile.dirt@0', start)
        require(raw.startswith(mode + ' tickNs='), raw)
        values = ast.literal_eval(raw.split('=', 1)[1])
        require(tuple(values) not in traces, 'duplicate timing trace')
        traces.add(tuple(values))
        require(len(values) == 200 and all(isinstance(t, int) and t > 0 for t in values), raw)
        ms = sorted(t / 1000000 for t in values)
        match = re.fullmatch(mode + ' ingots=6 team=' + str(3 if n else 0) + ' rival=' + str(3 if n == 2 else 0)
                             + ' polls=' + str(n*2000) + ' active=' + str(n*8) + r' heapBytes=(\d+) connections=0', result)
        require(match, result)
        require(save.startswith(mode + ' saveNs='), save)
        require(idle.startswith('PASS ' + mode + ' idle=0 forced=0 loaded=false heapBytes='), idle)
        print(n, count[n], round(median(ms), 6), ms[math.ceil(.95*len(ms))-1], ms[math.ceil(.99*len(ms))-1],
              max(ms), sum(t > 50 for t in ms), match.group(1), int(save.split('=')[1])/1000000,
              int(idle.split('=')[-1]), sep=',')
    require(count == [2, 2, 2], 'missing repeat')


if __name__ == '__main__':
    parser = argparse.ArgumentParser()
    parser.add_argument('mode', choices=['load', 'restart', 'create'])
    parser.add_argument('trace', type=Path)
    args = parser.parse_args()
    {'load': load, 'restart': restart, 'create': create}[args.mode](records(args.trace.read_text().splitlines()))
