"""Mutate the example in memory so failed checks never touch a player's files."""
from pathlib import Path
import runpy
import unittest
from unittest.mock import patch

tools = runpy.run_path(str(Path(__file__).with_name('check-chapters.py')))


class ChapterContracts(unittest.TestCase):
    def test_duplicate_key(self):
        with self.assertRaises(ValueError):
            tools['distinct']([('count', 1), ('count', 2)])

    def test_reject_changed_terms(self):
        target = 'forge-1.20.1'
        labels = tools['catalog']('Questweft', target)
        cases = [(0, 'threshold', 63), (0, 'aggregation', 'LOWEST'), (0, 'filter', 'minecraft:coal'),
                 (0, 'scope', 'SINGLE'), (0, 'duration', 0), (0, 'grace', False),
                 (0, 'type', 'questweft:fluid'), (0, 'id', '6110000000000012'),
                 (1, 'window', 0), (1, 'count', 2.0), (1, 'batches', 0),
                 (1, 'output', 'minecraft:stone'), (2, 'members', '6110000000000011'),
                 (2, 'required', 1)]
        for index, field, value in cases:
            fixture = tools['chapter'](tools['ROOT'] / 'Questweft/examples', target)
            fixture[1][index][1][0][field] = value
            with self.subTest(field=field), patch.dict(tools['check'].__globals__, chapter=lambda *_: fixture):
                with self.assertRaises(ValueError):
                    tools['check']('Questweft', target, labels, set())


if __name__ == '__main__':
    unittest.main()
