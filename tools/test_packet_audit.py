"""Check both recorded fixtures, including deliberate counter and credit errors."""
from pathlib import Path
import re
import unittest

from packet_audit import audit, MODES


class PacketAudit(unittest.TestCase):
    @staticmethod
    def lines(version):
        return (Path(__file__).parent / ('packet-load-' + version) / 'results.txt').read_text().splitlines()

    def test_runs(self):
        for version, modes in MODES.items():
            with self.subTest(version=version):
                self.assertEqual(len(audit(version, self.lines(version))), len(modes))

    def test_reject_missing_or_repeated_samples(self):
        for version in MODES:
            lines = self.lines(version)
            row = next(s for s in lines if s.startswith('METER_ROW '))
            with self.assertRaises(ValueError):
                audit(version, lines + [row])
            with self.assertRaises(ValueError):
                audit(version, [s for s in lines if s != row])

    def test_reject_corrupt_counter(self):
        for version in MODES:
            lines = self.lines(version)
            for key in ['inbound', 'outbound', 'questweftInbound', 'questweftOutbound', 'ftbOutbound']:
                with self.subTest(version=version, counter=key):
                    replaced = [re.sub(key + r'=Count\[packets=\d+, bytes=\d+\]',
                                       key + '=Count[packets=0, bytes=0]', s) for s in lines]
                    with self.assertRaises(ValueError):
                        audit(version, replaced)

    def test_reject_credit_when_off(self):
        for version in MODES:
            lines = self.lines(version)
            index = next(i for i, s in enumerate(lines) if s.startswith('METER_ROW ') and ' off ' in s)
            lines[index] = lines[index].replace(' 0 Snapshot', ' 1 Snapshot')
            with self.assertRaises(ValueError):
                audit(version, lines)

    def test_require_streak_ledger(self):
        lines = self.lines('26.1.2')
        with self.assertRaises(ValueError):
            audit('26.1.2', [s for s in lines if not s.startswith('METER_PROGRESS ')])
        with self.assertRaises(ValueError):
            audit('26.1.2', [s.replace('grid=260', 'grid=259') for s in lines])
