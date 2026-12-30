"""Compare the seven bundled 1.12.2 examples to two live FTB client snapshots."""
from pathlib import Path
import re
import sys


def fields(text):
    """These task definitions contain only flat quoted strings and integers."""
    return dict(re.findall(r'(\w+):\s*("[^"]*"|-?\d+[bLS]?)', text))


def session(log):
    text = Path(log).read_text()
    assert 'Loaded 5 chapters, 7 quests, 7 tasks and 0 rewards' in text, log
    assert 'Stopping server' in text and 'WeftA joined the game' in text, log
    assert 'PANTRY_READY WeftA 7bbdb0b1-1967-335b-be5d-3c1a10fe3328 chapters=5' in text, log
    records = {}
    pattern = r'PANTRY_SYNC .*? ([0-9a-fA-F]{8}) ([\w:]+) (\{.*\})'
    for uid, kind, nbt in re.findall(pattern, text):
        assert uid not in records, uid
        records[uid] = (kind, fields(nbt))
    native = re.findall(r'PANTRY_NATIVE (\w+) ', text)
    assert sorted(native) == sorted(records), native
    assert len(records) == 7 and 'PANTRY_CAPTURED 7' in text, log
    return records


def verify(first_path, second_path, chapters):
    assert Path(first_path).read_bytes() != Path(second_path).read_bytes(), "Supply distinct session logs"
    records = session(first_path)
    assert records == session(second_path), 'Task state differed between sessions'
    sources = sorted(Path(chapters).glob('61??????/61??????.snbt'))
    verify_sources(records, sources)


def verify_sources(records, sources):
    assert len(sources) == 7, sources
    for source in sources:
        expected = fields(source.read_text().split('tasks:')[1])
        uid = expected.pop('uid').strip('"')
        kind, synced = records.pop(uid)
        assert expected.pop('type') == '"' + kind + '"', uid
        for name, value in expected.items():
            assert synced.get(name) == value, (uid, name, value, synced)
        print(uid, kind, len(expected), 'configured fields matched on both connections')
    assert not records, records


if __name__ == '__main__':
    verify(*sys.argv[1:])
