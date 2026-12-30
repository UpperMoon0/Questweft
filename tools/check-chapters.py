#!/usr/bin/env python3
"""Check the workshop chapter fixtures across sibling checkouts, without launching a game."""

import json
import re

from catalog import MODULES, ROOT, TARGETS, catalog


def require(condition, message):
    if not condition:
        raise ValueError(message)


STOCK = {
    'Questweft': ('questweft:items', 'SUM', 'minecraft:bread', 64),
    'Questweft-Create': ('questweft_create:rpm', 'HIGHEST', 'create:millstone', 16),
    'Questweft-Mekanism': ('questweft_mekanism:machine_active', 'HIGHEST', '', 1),
    'Questweft-AE2': ('questweft_ae2:item_stock', 'SUM', 'minecraft:iron_ingot', 64),
    'Questweft-Refined-Storage': ('questweft_refined_storage:item_stock', 'SUM', 'minecraft:iron_ingot', 64),
}


def distinct(pairs):
    result = dict(pairs)
    require(len(result) == len(pairs), 'duplicate field')
    return result


def read(path):
    """Only the workshop subset of SNBT and JSON5, not a general FTB parser."""
    text = path.read_text(encoding='utf-8')
    if path.suffix == '.snbt':
        # The legacy format uses commas. Later FTB writers separate fields with newlines.
        text = re.sub(r'(?m)^( *)(\w+): ', r'\1"\2": ', text)
        text = re.sub(r'(?<=\d)[Ld](?=,?\n)', '', text)
        text = re.sub(r'(?<=[\d}"\]e])\n(?= *["{])', ',\n', text)
    return json.loads(text, object_pairs_hook=distinct)


def chapter(folder, target):
    if target == 'forge-1.12.2':
        legacy = folder / 'legacy'
        chapter_id, = read(legacy / 'index.snbt')['index']
        require(re.fullmatch('[0-9a-fA-F]{8}', chapter_id), 'invalid chapter index')
        directory = legacy / chapter_id
        require(read(directory / 'chapter.snbt')['title'], 'missing chapter title')
        quests = []
        for path in sorted(directory.glob('*.snbt')):
            if path.name != 'chapter.snbt':
                quests.append((path.stem, read(path)['tasks']))
        return chapter_id, quests

    fmt = 'json5' if target == 'neoforge-26.1.2' else 'snbt'
    path, = (folder / fmt).glob('*.' + fmt)
    data = read(path)
    require(path.stem == data['id'] == data['filename'], 'chapter filename and ID disagree')
    return data['id'], [(q['id'], q['tasks']) for q in data['quests']]


def check(module, target, labels, seen):
    chapter_id, quests = chapter(ROOT / module / 'examples', target)
    legacy = target == 'forge-1.12.2'
    digits = 8 if legacy else 16

    def unique(value):
        require(re.fullmatch(f'[0-9a-fA-F]{{{digits}}}', value), f'invalid ID {value}')
        number = int(value, 16)
        require(number and number not in seen, f'zero or duplicate ID {value}')
        seen.add(number)

    unique(chapter_id)
    require(len(quests) == (3 if module == 'Questweft' else 1), 'unexpected quest count')
    expected = {STOCK[module][0]}
    if module == 'Questweft':
        expected.update(['questweft:item_production', 'questweft:compound'])
    members = set()
    compound = None
    for quest_id, tasks in quests:
        unique(quest_id)
        task, = tasks
        identifier = task['uid' if legacy else 'id']
        unique(identifier)
        kind = task['type']
        require(kind in labels, f'unknown task {kind}')
        require(kind in expected, f'unexpected or repeated task {kind}')
        expected.remove(kind)
        for field, value in task.items():
            if field in {'count', 'batches', 'window', 'threshold', 'duration', 'grace', 'required'}:
                require(type(value) is int, f'{identifier} invalid integer {field}')
        if kind == 'questweft:compound':
            compound = task
            continue
        members.add(identifier)
        require(task['scope'] == 'LINKED', f'{identifier} must use team links')
        if kind == 'questweft:item_production':
            require(task['count'] == task['batches'] == 2 and task['window'] == 1200
                    and task['output'] == 'minecraft:iron_ingot', 'wrong smelting contract')
        else:
            require((kind, task['aggregation'], task['filter'], task['threshold']) == STOCK[module],
                    f'{identifier} wrong stock or machine objective')
            require(task['comparison'] == 'MINIMUM' and task['duration'] == 100
                    and task['grace'] == 0, f'{identifier} must hold for 100 ticks')
    if module == 'Questweft':
        require(compound and compound['required'] == len(members) == 2
                and sorted(compound['members'].split(',')) == sorted(members),
                'compound must refer to both other tasks')
    return len(quests)


def main():
    checked = 0
    for target in TARGETS:
        seen = set()
        for module in MODULES:
            labels = catalog(module, target)
            if labels is None:
                continue
            try:
                count = check(module, target, labels, seen)
            except (ValueError, KeyError, TypeError, OSError) as exc:
                raise SystemExit(f'{target} {module}: {exc}') from exc
            print(target, module, count, 'workshop quests')
            checked += 1
    require(checked == 22, f'expected 22 chapters, checked {checked}')


if __name__ == '__main__':
    main()
