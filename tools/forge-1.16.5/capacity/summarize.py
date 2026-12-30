"""Compare measured Forge server ticks, optionally with Linux scheduler observations."""
from bisect import bisect_left, bisect_right
from collections import Counter
from math import ceil
from pathlib import Path
import sys

sys.path.insert(0, str(Path(__file__).resolve().parents[1] / 'packets'))
from audit import audit, rows


def percentile(values, q):
    return sorted(values)[ceil(len(values) * q / 100) - 1]


def describe(label, values):
    print(label, ' '.join(f'{percentile(values, q):.3f}' for q in (50, 95, 99, 100)))


def report(path):
    _, totals = audit(path, soak=True)
    print(path.parent.name)
    records = rows(path / 'samples.csv')
    trace = rows(path / 'trace.csv')
    profile = rows(path / 'profile.csv') if (path / 'profile.csv').is_file() or (path/'profile.csv.gz').is_file() else []
    steady = [i for i,s in enumerate(records) if s['phase'] == 'steady']
    assert len(steady) == (11980 if len(records) == 12060 else 3594)
    wall = [int(s['elapsed_ns']) / 1e6 for s in records]
    slow = [i for i in steady if wall[i] > 50]
    print('percentiles p50 p95 p99 max')
    describe('steady_wall_ms', [wall[i] for i in steady])
    print('over_50_ms', len(slow))
    for p in ('save', 'reload'):
        phase = [i for i,s in enumerate(records) if s['phase'] == p]
        print(p, 'sample:call_ms/tick_ms', ' '.join(
            f"{i+1}:{int(trace[i]['io_ns']) / 1e6:.3f}/{wall[i]:.3f}" for i in phase))
    print('heap_bytes active idle', *(s['heap_after_gc_bytes'] for s in records if s['heap_after_gc_bytes']))
    print('retained_steady', sorted(set(int(records[i]['retained']) for i in steady)))
    print('packets in out', *(sum(a[k] for a in totals['players'].values()) for k in ('in', 'out')))
    print('custom', sorted(totals['custom'].items()))
    print('gravel iron', *totals['output'])
    if not profile:
        return
    cpu = [int(row['cpu_ns']) / 1e6 for row in profile]
    gc = [int(row['gc_ms']) for row in profile]
    alloc = [int(row['allocated_bytes']) for row in profile]
    describe('steady_cpu_ms', [cpu[i] for i in steady])
    describe('steady_allocated_bytes', [alloc[i] for i in steady])
    print('steady_gc_ticks gc_ms', sum(gc[i] > 0 for i in steady), sum(gc[i] for i in steady))
    print('over_50_ms categories', sorted(Counter(
        ('gc' if gc[i] else 'no_gc', 'cpu_gt_50' if cpu[i] > 50 else 'cpu_le_50')
        for i in slow).items()))
    schedule = rows(path / 'scheduler.csv') if (path / 'scheduler.csv').is_file() or (path/'scheduler.csv.gz').is_file() else []
    if schedule:
        stamps = [int(s['epoch_ms']) for s in schedule]
        waits = [int(s['runnable_wait_ns']) for s in schedule]
        assert stamps == sorted(stamps) and waits == sorted(waits)
        a, b = [int(trace[i]['epoch_ms']) for i in (steady[0],steady[-1])]
        if stamps[0] > a:
            print('partial scheduler coverage, starts at', stamps[0])
            a = stamps[0]
        assert a < b <= stamps[-1]
        j, k = bisect_left(stamps, a), bisect_left(stamps, b)
        print('first_to_last_steady_start ms elapsed runnable_wait',
              stamps[k] - stamps[j], (waits[k] - waits[j]) / 1e6)
    print('sample phase wall_ms cpu_ms allocated_bytes gc_ms scheduler_nearby_ms')
    for i in sorted(steady, key=lambda i: -wall[i])[:10] + [
            i for i, s in enumerate(records) if s['phase'] in ('save', 'reload')]:
        nearby = '-'
        if schedule:
            epoch = int(trace[i]['epoch_ms'])
            left, right = bisect_right(stamps, epoch) - 1, bisect_left(stamps, epoch + wall[i] + 1)
            if 0 <= left < right < len(stamps):
                nearby = f'{(waits[right] - waits[left]) / 1e6:.3f}'
        print(i+1, records[i]['phase'], f'{wall[i]:.3f}', f'{cpu[i]:.3f}', alloc[i], gc[i], nearby)


if __name__ == '__main__':
    if not __debug__ or len(sys.argv) < 2:
        raise SystemExit('python3 -B summarize.py SOAK_EVIDENCE [PROFILED_EVIDENCE]')
    for root in sys.argv[1:]:
        report(Path(root) / 'overlap-1')
