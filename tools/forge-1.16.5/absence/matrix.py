"""Audit the 1605 isolated adapters from the same real save at each boot."""
from pathlib import Path
import shutil
import sys
from audit import CHAPTER, TEAMS, check_initial, mods, snapshot

if len(sys.argv) not in (2,3) or not __debug__:
    raise SystemExit("python3 -B matrix.py [RUN] EVIDENCE")
out = Path(sys.argv[-1])
if len(sys.argv) == 3:
    out.mkdir()
initial = Path(__file__).resolve().parents[3] / 'docs/evidence/1.16.5/absence/after/initial'
metrics = check_initial(snapshot(initial))
groups = {'create': {'Create.jar','flywheel-486392-3459739.jar'}, 'mekanism': {'Mekanism.jar'},
          'ae2': {'AE2.jar'}, 'refined_storage': {'Refined-Storage.jar'}}
for name, entries in groups.items():
    entries.add('questweft-' + name.replace('_','-') + '-forge-1.16.5-0.0.1.jar')
full = None
for phase in ('present','core',*groups,'restored'):
    folder = out / phase
    if len(sys.argv) == 3:
        shutil.copytree(Path(sys.argv[1]) / phase, folder)
    for p in initial.glob('*.snbt'):
        assert (folder/p.name).read_bytes() == p.read_bytes(), (phase,p)
    if full is None:
        full = mods(folder)
        assert len(full) == 15 and set.union(*groups.values()) <= full.keys()
    allowed = set(groups) if phase in ('present','restored') else {phase}
    excluded = {j for key in groups if key not in allowed for j in groups[key]}
    assert mods(folder) == {k:v for k,v in full.items() if k not in excluded}
    log = (folder/'events.txt').read_text().splitlines()
    rs = str('refined_storage' in allowed).lower()
    assert log[0] == f'mod={rs} adapter={rs}'
    expected = []
    for uid, player in TEAMS.items():
        for task, metric in metrics.items():
            namespace = metric.split(':')[0]
            live = namespace == 'questweft' or namespace[10:] in allowed
            if not live:
                expected.append(f'wire {task} inert editor-safe')
            kind = metric + ' MeasurementTask' if live else 'ftbquests:custom StoredObjective'
            value = '1200/1200 completed=true' if player == 'WeftB' else '0/1200 completed=false'
            expected.append(f'{uid} {task} {kind} {value}')
    cut = log.index('saved')
    assert sorted(log[1:cut]) == sorted(expected), phase
    assert log[cut+1].endswith('Saved the game') and log[cut+2].endswith('Stopping server')
    assert sorted(log[cut+3:]) == sorted('rewritten ' + p.name for p in initial.glob('*.snbt'))
    print(phase, 'PASS', (len(expected)-18)//2, 'inert, nine definitions and two ledgers unchanged')
