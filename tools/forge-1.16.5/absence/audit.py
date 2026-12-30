"""Verify exported before/after Forge 1.16.5 storage-removal runs without launching Minecraft."""
import copy
import re
import sys
from pathlib import Path

CHAPTER = '000000000071A001'
TEAMS = {'7bbdb0b1-1967-335b-be5d-3c1a10fe3328': 'WeftA',
         '825aeb94-1e3d-361c-9365-6e51a5ac3ebb': 'WeftB'}
RS = 'questweft_refined_storage:'
PAIR = {'Refined-Storage.jar', 'questweft-refined-storage-forge-1.16.5-0.0.1.jar'}
CORE = 'disposable-only.jar'
SETTINGS = {
    'questweft:items': ('minecraft:bread', 10),
    'questweft_create:rpm': ('create:millstone', 32),
    'questweft_mekanism:machine_active': ('mekanism:basic_smelting_factory', 1),
    'questweft_ae2:controller': ('', 1),
    RS + 'disk_percent': ('refinedstorage:1k_storage_disk', 50),
    'questweft:infrastructure': ('minecraft:barrel', 1),
    'questweft_ae2:online': ('', 1),
    RS + 'online': ('', 1),
    RS + 'controller': ('', 1),
}


def snbt(path):
    # FTB 1605 writes these fixtures without commas. Keep raw scalar tokens,
    # including numeric suffixes and quotes, but compare compounds by key.
    tokens = re.findall(r'"(?:\\.|[^"\\])*"|[{}\[\]:]|[^\s{}\[\]:"]+', path.read_text())[::-1]

    def read():
        token = tokens.pop()
        if token == '{':
            result = {}
            while tokens[-1] != '}':
                key = tokens.pop()
                assert key not in result and tokens.pop() == ':', (path, key)
                result[key] = read()
            tokens.pop()
            return result
        if token == '[':
            rows = []
            while tokens[-1] != ']':
                rows.append(read())
            tokens.pop()
            return rows
        return token

    data = read()
    assert not tokens and isinstance(data, dict), path
    return data


def snapshot(folder):
    names = {CHAPTER, *TEAMS}
    assert {p.stem for p in folder.glob('*.snbt')} == names, folder
    return {name: snbt(folder / (name + '.snbt')) for name in names}


def check_initial(data):
    chapter = data[CHAPTER]
    assert chapter['id'] == f'"{CHAPTER}"' and len(chapter['quests']) == 9
    ids, metrics = {CHAPTER}, {}
    for quest in chapter['quests']:
        task, = quest['tasks']
        for obj in (quest, task):
            name = obj['id'].strip('"')
            assert re.fullmatch('[0-9A-F]{16}', name) and name not in ids, name
            ids.add(name)
        metric = task['type'].strip('"')
        target, amount = SETTINGS[metric]
        assert task == dict(id=task['id'], type=f'"{metric}"', scope='"LINKED"', aggregation='"SUM"',
                            dimension='""', radius='16', corners='""', filter=f'"{target}"',
                            threshold=f'{amount}L', duration='1200', grace='0', comparison='"MINIMUM"'), task
        metrics[task['id'].strip('"')] = metric
    assert set(metrics.values()) == set(SETTINGS)
    for uid, player in TEAMS.items():
        team = data[uid]
        assert team['name'] == f'"{player}"' and team['uuid'] == '"' + uid.replace('-', '') + '"'
        assert team['lock'] == 'false' and not team['claimed_rewards']
        if player == 'WeftA':
            assert team['can_edit'] == 'true' and not team['task_progress'] and not team['completed']
        else:
            assert team['can_edit'] == 'false' and team['task_progress'] == dict.fromkeys(metrics, '1200')
            assert ids <= team['completed'].keys() and ids <= team['started'].keys()
    return metrics


def mods(folder):
    jars = {}
    for line in (folder / 'mods.sha256').read_text().splitlines():
        digest, name = line.split('  ')
        assert name not in jars and name.endswith('.jar') and re.fullmatch('[0-9a-f]{64}', digest), line
        jars[name] = digest
    return jars


def check_phase(folder, initial, jars, metrics, before):
    absent = folder.name == 'absent'
    broken = before and folder.name != 'present'
    assert mods(folder) == {k: v for k, v in jars.items() if not absent or k not in PAIR}, folder
    expected = copy.deepcopy(initial)
    if broken:
        # The unpatched loader replaces exactly these three definitions permanently.
        for quest in expected[CHAPTER]['quests']:
            task, = quest['tasks']
            if task['type'].startswith('"' + RS):
                quest['tasks'] = [{'id': task['id'], 'type': '"custom"'}]
    for name, actual in snapshot(folder).items():
        assert actual == expected[name], (folder, name)
    events = (folder / 'events.txt').read_text().splitlines()
    loaded = str(not absent).lower()
    assert events[0] == f'mod={loaded} adapter={loaded}', folder
    save = events.index('saved')
    assert events[save + 1].endswith('Saved the game') and events[save + 2].endswith('Stopping server')
    assert sorted(events[save + 3:]) == sorted(f'rewritten {name}.snbt' for name in initial)
    records = []
    for uid, player in TEAMS.items():
        progress = 1200 if player == 'WeftB' else 0
        for code, metric in metrics.items():
            kind, maximum = 'MeasurementTask', 1200
            if metric.startswith(RS) and (broken or absent):
                metric = 'ftbquests:custom'
                kind, maximum = ('CustomTask', 1) if broken else ('StoredObjective', 1200)
                if not broken:
                    records.append(f'wire {code} inert editor-safe')
            records.append(f'{uid} {code} {metric} {kind} {progress}/{maximum} completed={str(bool(progress)).lower()}')
    assert sorted(events[1:save]) == sorted(records), (folder, set(events[1:save]) ^ set(records))
    result = '3 definitions lost (expected control)' if broken else 'all 9 definitions preserved'
    if absent and not before:
        result = '6 wire checks, ' + result
    print(folder.parent.name, folder.name, '18 live readings, 3 rewrites,', result)


def verify(before, after):
    initial = snapshot(before / 'initial')
    metrics = check_initial(initial)
    common = mods(before / 'initial')
    assert common['Refined-Storage.jar'] == 'c737b56b4290030faec69b097529953f6c7f08f37c3b6b2a1ba526134112704b'
    assert set(common) == PAIR | {CORE, 'AE2.jar', 'Create.jar', 'Mekanism.jar',
                                  'ftb-quests-forge-1605.3.7-build.199.jar',
                                  'ftb-library-forge-1605.3.5-build.724.jar',
                                  'ftb-teams-forge-1605.3.0-build.157.jar',
                                  'architectury-forge-1.32.68.jar', 'flywheel-486392-3459739.jar',
                                  'item-filters-309674-3376819.jar'} | {
        f'questweft-{adapter}-forge-1.16.5-0.0.1.jar' for adapter in ('ae2', 'create', 'mekanism')}
    for run in (before, after):
        assert snapshot(run / 'initial') == initial
        jars = mods(run / 'initial')
        assert jars == {**common, CORE: jars[CORE]}
        assert (jars[CORE] == common[CORE]) == (run == before)
        for phase in ('present', 'absent', 'restored'):
            check_phase(run / phase, initial, jars, metrics, run == before)
    print('PASS same initial save, only the probe build differs. All progress and completion records preserved.')


if __name__ == '__main__':
    if len(sys.argv) != 2 or not __debug__:
        raise SystemExit('Use python3 audit.py EXPORTED_PARENT without -O')
    root = Path(sys.argv[1])
    verify(root / 'before', root / 'after')
