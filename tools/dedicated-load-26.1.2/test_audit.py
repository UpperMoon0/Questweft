import csv
import shutil
import tempfile
import unittest

from pathlib import Path
from audit import audit, HERE


class FactoryChecks(unittest.TestCase):
    def setUp(self):
        temp = tempfile.TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        self.label = 'one-1'
        self.out = Path(temp.name)
        for f in (HERE/'results').glob('one-1*'):
            shutil.copy(f, self.out)
        audit(self.out,self.label)

    def reject(self):
        with self.assertRaises(ValueError):
            audit(self.out,self.label)

    def change(self, tick, field, value):
        trace = self.out/'one-1.csv'
        with trace.open() as stream:
            rows = list(csv.DictReader(stream))
        rows[tick][field] = value
        with trace.open('w') as stream:
            writer = csv.DictWriter(stream, fieldnames=rows[0].keys())
            writer.writeheader()
            writer.writerows(rows)
        self.reject()

    def test_lost_order(self):
        self.change(329,'job0',0)

    def test_foreign_credit(self):
        self.change(329,'credit1',1)

    def test_missing_subscription(self):
        self.change(201,'current',15)

    def test_stale_poll(self):
        self.change(-1,'readings',1)

    def test_forced_after_unload(self):
        self.change(-1,'forced',1)

    def test_no_reload(self):
        self.change(350,'io_ns',0)

    def test_missing_packet_record(self):
        path = self.out/'one-1.log'
        path.write_text(path.read_text().replace('ftbOutbound','unknown'))
        self.reject()

    def test_wrong_persisted_team(self):
        shutil.copy(self.out/'one-1-WeftB.json5',self.out/'one-1-WeftA.json5')
        self.reject()


if __name__=='__main__':
    unittest.main()
