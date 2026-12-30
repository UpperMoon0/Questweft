"""Check the trace auditor with synthetic data. No game assertions here."""
import unittest
from unittest.mock import patch

from soak import audit_traffic


class Traffic(unittest.TestCase):
    def setUp(self):
        self.rows = {}
        count = 0
        for tick in range(264, 6000):
            queued = int(tick % 30 == 0 and tick < 5820)
            count += queued
            self.rows[tick] = f"WEFT_TRAFFIC {tick} {count} {queued} {queued} {64-queued} {81-queued}"

    @patch("builtins.print")
    def test_complete(self, output):
        audit_traffic(self.rows.values())
        self.assertEqual(output.call_count, 6)

    def test_short_trace(self):
        del self.rows[777]
        with self.assertRaisesRegex(ValueError, "Missing tick"):
            audit_traffic(self.rows.values())

    def test_duplicate_item(self):
        self.rows[330] = "WEFT_TRAFFIC 330 3 1 1 64 80"
        with self.assertRaisesRegex(ValueError, "Loss"):
            audit_traffic(self.rows.values())

    def test_idle_reload(self):
        self.rows[330] = "WEFT_TRAFFIC 330 3 0 1 64 80"
        with self.assertRaisesRegex(ValueError, "No queued"):
            audit_traffic(self.rows.values())

    def test_stalled_network(self):
        for t in range(330, 481):
            issued = t // 30 - 8
            self.rows[t] = f"WEFT_TRAFFIC {t} {issued} {issued-2} {issued-2} {66-issued} {83-issued}"
        with self.assertRaisesRegex(ValueError, "stalled"):
            audit_traffic(self.rows.values())


if __name__ == "__main__":
    unittest.main()
