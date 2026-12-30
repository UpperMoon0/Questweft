"""Compare each explicit task scalar and parent ID against FTB Quests' native saves."""
import re
import sys
from pathlib import Path


def read(path):
    # Limited to the pantry examples (one task per quest, flat task fields).
    text = path.read_text()
    ids = re.findall(r'"?\bid"?\s*:\s*"([0-9A-Fa-f]{16})"', text)
    tasks = re.findall(r'"?\btasks"?\s*:\s*\[\s*\{([^{}]*)\}\s*,?\s*\]', text)
    assert ids[0] == path.stem and len(ids) == 1 + 2 * len(tasks), path
    result = {}
    for quest, task, body in zip(ids[1::2], ids[2::2], tasks):
        fields = dict(re.findall(r'"?(\w+)"?\s*:\s*("[^"]*"|-?\d+|true|false)', body))
        assert fields['id'] == '"' + task + '"' and (quest, task) not in result
        result[quest, task] = fields
    return result


def compare(root, saved, fmt):
    sources = sorted(root.glob(f'Questweft*/examples/{fmt}/*.{fmt}'))
    assert len(sources) == (2 if fmt == 'json5' else 5)
    assert {p.name for p in sources} == {p.name for p in saved.glob('*.' + fmt)}
    for source in sources:
        expected, actual = read(source), read(saved / source.name)
        assert actual.keys() == expected.keys() and expected, source
        for key, fields in expected.items():
            diff = fields.items() - actual[key].items()
            assert not diff, (source, key, diff)
            print(source.stem, *key, fields['type'], len(fields), 'fields matched')


if __name__ == '__main__':
    compare(Path(sys.argv[1]), Path(sys.argv[2]), sys.argv[3])
