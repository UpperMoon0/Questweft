"""Check that the audit rejects common trace and save regressions."""
import csv
from pathlib import Path
import shutil
import tempfile
import unittest

from audit import audit, HEAD


class EvidenceChecks(unittest.TestCase):
    def setUp(self):
        directory = tempfile.TemporaryDirectory()
        self.addCleanup(directory.cleanup)
        self.root = Path(directory.name)
        for path in Path(__file__).with_name('results').glob('one-1*'):
            shutil.copyfile(path, self.root / path.name)
        audit(self.root, 'one-1')

    def reject(self, index, field, value):
        path = self.root / 'one-1.csv'
        with path.open() as stream:
            rows = list(csv.DictReader(stream))
        next(row for row in rows if int(row['index']) == index)[field] = value
        with path.open('w') as stream:
            writer = csv.DictWriter(stream, HEAD)
            writer.writeheader()
            writer.writerows(rows)
        with self.assertRaises(ValueError):
            audit(self.root, 'one-1')

    def test_cross_team_credit(self):
        self.reject(220, 'credit_b', 1)

    def test_uncounted_output(self):
        self.reject(218, 'output_a', 0)

    def test_retained_cache(self):
        self.reject(273, 'readings', 1)

    def test_dropped_subscription(self):
        self.reject(60, 'subscriptions', 15)

    def test_missing_save(self):
        self.reject(230, 'save_ns', 0)

    def test_progress_mismatch(self):
        self.reject(141, 'grid_a', 0)

    def test_wrong_saved_credit(self):
        path = self.root / 'one-1-team1.json5'
        path.write_text(path.read_text().replace('"51004": 1,', '"51004": 2,'))
        with self.assertRaises(ValueError):
            audit(self.root, 'one-1')


if __name__ == '__main__':
    unittest.main()
