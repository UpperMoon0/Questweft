"""Audit the packet fixtures' unedited METER_ records and print summed windows."""
import collections
from pathlib import Path
import re
import sys

FIELDS = 'inbound outbound ftbInbound ftbOutbound questweftInbound questweftOutbound'.split()
MODES = {'1.21.1': 'one overlap off overlap off one hover hover'.split(),
         '26.1.2': 'off tracked hover hover tracked off'.split()}


def require(ok, error):
    if not ok:
        raise ValueError(error)


def audit(version, lines):
    modes = MODES[version]
    players = ['WeftA', 'WeftB'] if version == '1.21.1' else ['WeftA']
    expected = [(str(i), mode, name) for i, mode in enumerate(modes) for name in players]
    seen = []
    totals = collections.defaultdict(collections.Counter)
    output = set()
    pattern = r'Snapshot\[' + ', '.join(k + r'=Count\[packets=(\d+), bytes=(\d+)\]' for k in FIELDS) + r'\]'
    require(lines.count('METER_PASS') == 1 and lines.count('METER_READY') == 1, 'Incomplete run')
    require([s for s in lines if s.startswith('METER_START ')] ==
            [f'METER_START {i} {m}' for i, m in enumerate(modes)], 'Wrong trial starts')
    if version == '26.1.2':
        progress = [f'METER_PROGRESS {i} {m} grid={v} furnace={v}'
                    for i, m in enumerate(modes) for v in [0 if m == 'off' else 260]]
        require([s for s in lines if s.startswith('METER_PROGRESS ')] == progress, 'Wrong sustained totals')
    for line in lines:
        if not line.startswith('METER_ROW '):
            continue
        header, _, snap = line.partition(' Snapshot')
        _, trial, mode, name, *raw = header.split()
        seen.append((trial, mode, name))
        numbers = list(map(int, raw))
        n = len(players)
        require(len(numbers) == 2*n and min(numbers[:n]) > 0, line)
        output.add(tuple(numbers[:n]))
        active = mode != 'off' and name == 'WeftA'
        require(numbers[n:] == (numbers[:n] if active else [0]*n), 'Wrong credit ' + header)
        match = re.fullmatch(pattern, 'Snapshot' + snap)
        require(match, 'Unexpected packet record ' + line)
        counts = list(map(int, match.groups()))
        for index, key in enumerate(FIELDS):
            packets, size = counts[2*index:2*index+2]
            require(size >= packets and bool(size) == bool(packets), key)
            if index < 2:
                require(packets > 0, 'Missing traffic ' + key)
            if index >= 4:
                require(bool(packets) == (mode == 'hover'), 'Check hover ' + header)
            totals[(trial, mode)][key] += packets
            totals[(trial, mode)][key + 'Bytes'] += size
        for j in range(4):
            require(counts[j] >= counts[j+4] + counts[j+8], 'Category exceeds total')
        if mode == 'off':
            require(counts[6] == 0, 'Unexpected FTB payload with tracking disabled')
        elif active:
            require(counts[6] > 0, 'Missing FTB progress ' + header)
    require(seen == expected, 'Wrong order or incomplete set of readings')
    require(output == ({(1, 4)} if version == '1.21.1' else {(1,)}), 'Unexpected machine throughput')
    return totals


if __name__ == '__main__':
    data = audit(sys.argv[1], Path(sys.argv[2]).read_text().splitlines())
    print('trial,mode,' + ','.join(k + 'Packets,' + k + 'Bytes' for k in FIELDS))
    for (trial, mode), row in data.items():
        print(','.join([trial, mode] + [str(row[k+s]) for k in FIELDS for s in ('', 'Bytes')]))
