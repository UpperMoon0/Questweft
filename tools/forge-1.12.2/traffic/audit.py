"""Validate and summarize Minecraft 1.12.2 frame metadata from count.py."""
from collections import Counter
from pathlib import Path
import sys

records = [line.split() for line in Path(sys.argv[1]).read_text().splitlines()]
tasks = ('core stock', 'Create RPM', 'Mekanism active', 'AE2 stock', 'RS disks', 'RS online', 'Mekanism matrix')
for conn in ('1', '2'):
    times = [int(r[1]) for r in records if r[0] == conn]
    print('connection', conn, 'span_ms', max(times) - min(times))
    for direction in ('up', 'down'):
        rows = [r for r in records if r[0] == conn and r[2] == direction]
        for channel in ['all'] + sorted({r[6] for r in rows}):
            sample = [r for r in rows if channel == 'all' or r[6] == channel]
            print(direction, channel, 'frames', len(sample), 'framed_bytes', sum(int(r[3]) for r in sample),
                  'decoded_bytes', sum(int(r[4]) for r in sample))

paired = "--pair" in sys.argv
for stream in ("1", "2") if paired else ("1",):
    requests = Counter()
    responses = Counter()
    for conn, t, direction, frame, decoded, kind, channel, task in records:
        if channel != 'questweft':
            continue
        if conn != stream:
            assert paired
            continue
        if direction == 'up':
            assert (frame, decoded, kind) == ('26', '24', '9')
            requests[task] += 1
        else:
            assert (frame, decoded, kind) == ('49', '47', '24')
            responses[task] += 1
            assert responses[task] <= requests[task]
    assert len(requests) == len(tasks)
    if not paired:
        assert requests == responses
    for i, label in enumerate(tasks):
        key = f'{0x654003+i:08x}'
        assert responses[key] >= 2
        if paired:
            print('connection', stream, key, label, 'requests', requests[key], 'responses', responses[key],
                  'framed_bytes', 26 * requests[key] + 49 * responses[key])
        else:
            print(key, label, 'pairs', requests[key], 'framed_bytes', requests[key] * 75)
