"""Artificial fixtures for the CSV analyzer only."""
import csv
import json
import tempfile
import unittest
from pathlib import Path

from factory_compare import FIELDS, MODES, compare, stats


class FactoryComparison(unittest.TestCase):
    def setUp(self):
        directory = tempfile.TemporaryDirectory()
        self.addCleanup(directory.cleanup)
        self.root = Path(directory.name)
        self.paths = [self.write(n, mode) for n in (1, 2) for mode in MODES]

    def write(self, repeat, mode, **changes):
        path = self.root / f"{repeat}-{mode}.csv"
        teams = MODES.index(mode)
        totals = [{}, {"a": 4}, {"a": 3, "b": 1}][teams]
        controls = dict.fromkeys(("world_sha256", "hardware", "jvm", "minecraft", "loader", "dependencies",
                                  "activity", "chunk_plan"), "test")
        controls["commits"] = dict.fromkeys(("core", "create", "mekanism", "ae2", "refined_storage"), "test")
        controls["hardware"] = changes.get("hardware", "test")
        metadata = dict(controls=controls, mode=mode, repeat=repeat, expected=totals,
                        credited=changes.get("credited", totals), overlapping_targets=1 if teams == 2 else 0)
        path.with_suffix(".json").write_text(json.dumps(metadata))
        with path.open("w", newline="") as stream:
            writer = csv.writer(stream)
            writer.writerow(FIELDS)
            for tick, phase in enumerate(("baseline", "warmup", "steady", "steady", "save", "reload", "cooldown")):
                active = int(phase not in ("baseline", "cooldown"))
                ns = (50 + teams if phase == "steady" else 500) * 1_000_000
                writer.writerow([tick + (changes.get("gap", 0) if tick == 3 else 0), phase, ns, 10, 500,
                                 2, 10, active * teams, active * teams, active * 2, changes.get("forced", 0),
                                 active, active + (changes.get("leak", 0) if phase == "cooldown" else 0),
                                 changes.get("output", 1) * active])
        return path

    def test_separate_phases_and_paired_differences(self):
        result = compare(self.paths)
        phases = result["runs"][0]["phases"]
        self.assertEqual(phases["save"]["median_ms"], 500)
        self.assertEqual(phases["steady"]["worst_ms"], 50)
        self.assertEqual(phases["steady"]["over_50_ms"], 0)
        self.assertEqual(phases["steady"]["packets"], 20)
        self.assertEqual(phases["cooldown"]["heap_after_gc_bytes"], [500])
        self.assertEqual(result["steady_difference_from_off"][2]["overlap"]["median_ms"], 2)

    def test_percentiles(self):
        result = stats([(i, i * 1_000_000) for i in range(1, 101)])
        self.assertEqual([result[k] for k in ("median_ms", "p95_ms", "p99_ms", "worst_tick")], [50.5, 95, 99, 100])

    def test_bad_evidence(self):
        for changes, error in [({"hardware": "other"}, "controls"), ({"gap": 1}, "missing or duplicate"),
                               ({"leak": 1}, "polling"), ({"forced": 1}, "area still active"),
                               ({"credited": {"a": 1, "b": 3}}, "team credit"), ({"output": 0}, "empty workload")]:
            with self.subTest(changes=changes):
                self.write(2, "overlap", **changes)
                with self.assertRaisesRegex(ValueError, error):
                    compare(self.paths)

    def test_incomplete_or_duplicate(self):
        for paths in (self.paths[:-1], self.paths[:3], self.paths + self.paths[:1]):
            with self.assertRaises(ValueError):
                compare(paths)


if __name__ == "__main__":
    unittest.main()
