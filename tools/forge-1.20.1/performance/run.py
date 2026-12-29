"""Instrument the repository's reference workload without changing production sources."""
from pathlib import Path
import subprocess
import tempfile

root = Path(__file__).resolve().parents[3]
jar = root / 'forge-1.20.1/build/libs/questweft-forge-1.20.1-0.0.1.jar'
source = (root / 'tools/PersistenceLoad.java').read_text()
for anchor, replacement in [
    ('long cpuStart =', 'Probe.start(); long cpuStart ='),
    ('if (tick % 300 == 299) {', 'Probe.end(tick, times[tick], cpu[tick]); if (tick % 300 == 299) { Probe.start();'),
    ('snapshots++;', 'Probe.save(tick); snapshots++;'),
    ('int slowest =', 'Probe.report(events, snapshots); int slowest ='),
]:
    if source.count(anchor) != 1:
        raise RuntimeError('Check new reference source near ' + anchor)
    source = source.replace(anchor, replacement)
with tempfile.TemporaryDirectory() as tmp:
    copy = Path(tmp) / 'PersistenceLoad.java'
    copy.write_text(source)
    subprocess.run(['javac', '-proc:none', '-cp', jar, '-d', tmp, copy, Path(__file__).with_name('Probe.java')], check=True)
    subprocess.run(['java', '-XX:ActiveProcessorCount=2', '-Xmx512m', '-Dquestweft.ticks=72000',
                    '-cp', f'{tmp}:{jar}', 'dev.nstut.questweft.PersistenceLoad'], check=True)
