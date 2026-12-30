"""Optional Linux observer for the disposable Forge server. No JVM attachment."""
import csv
from pathlib import Path
import sys
import time

if len(sys.argv) != 3:
    raise SystemExit('scheduler.py SERVER_PID RUN/overlap-1')
proc = Path('/proc') / str(int(sys.argv[1]))
world = Path(sys.argv[2]).resolve(strict=True)
if not (world / 'disposable-load').is_file() or (proc / 'cwd').resolve() != world:
    raise SystemExit('Expected the disposable test server PID and its working directory')
thread = None
while thread is None:
    for task in (proc / 'task').iterdir():
        try:
            if (task / 'comm').read_text().strip() == 'Server thread':
                thread = task
                break
        except FileNotFoundError:
            continue
    time.sleep(0.1)
with (world / 'scheduler.csv').open('x', newline='') as f:
    writer = csv.writer(f, lineterminator='\n')
    writer.writerow(('epoch_ms', 'executing_ns', 'runnable_wait_ns', 'timeslices'))
    while thread.exists():
        stamp = time.time_ns() // 1000000
        try:
            values = (thread / 'schedstat').read_text().split()
        except (FileNotFoundError, ProcessLookupError):
            break
        writer.writerow((stamp, *values))
        time.sleep(0.02)
