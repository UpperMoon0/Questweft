"""Negative controls against the recorded ledgers."""
import shutil
import tempfile
import unittest
from pathlib import Path

from audit import audit, parse


class LedgerChecks(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.addCleanup(self.temp.cleanup)
        self.root = Path(self.temp.name) / 'fixture'
        shutil.copytree(Path(__file__).with_name('results'), self.root)
        self.disk = parse(self.root / 'seed.txt', 'seed')[0][0].disk
        audit(self.root, 'crash', self.disk)

    def corrupt(self, phase, column, value):
        path = self.root / ('crash-' + phase + '.txt')
        lines = path.read_text().splitlines()
        i = next(i for i, line in enumerate(lines) if line.startswith('RS26 '))
        row = lines[i].split()
        self.assertNotEqual(row[column], value)
        row[column] = value
        lines[i] = ' '.join(row)
        path.write_text('\n'.join(lines) + '\n')
        with self.assertRaises(ValueError):
            audit(self.root, 'crash', self.disk)

    def test_replacement_job(self):
        self.corrupt('resume', 5, '00000000-0000-4000-8000-000000000000')

    def test_replacement_disk(self):
        self.corrupt('resume', 4, '00000000-0000-4000-8000-000000000000')

    def test_lost_ingredient(self):
        self.corrupt('resume', 9, '0')

    def test_completed_before_commit(self):
        self.corrupt('resume', 13, '1')

    def test_rival_credit(self):
        self.corrupt('resume', 15, '1')

    def test_missing_delivery(self):
        self.corrupt('verify', 11, '80')

    def test_clean_exit_substituted(self):
        path = self.root / 'crash-exits.txt'
        path.write_text(path.read_text().replace('crash 71', 'crash 0'))
        with self.assertRaises(ValueError):
            audit(self.root, 'crash', self.disk)


if __name__ == '__main__':
    unittest.main()
