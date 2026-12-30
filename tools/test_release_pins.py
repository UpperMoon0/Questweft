"""The candidate coordinate changes only the integration's dependency on Core."""
from pathlib import Path
import runpy
from tempfile import TemporaryDirectory
import unittest

check_pom = runpy.run_path(str(Path(__file__).with_name("check-release.py")))["check_pom"]
TARGET = "forge-1.20.1"
ARTIFACT = "questweft-ae2-" + TARGET
CANDIDATE = "0.0.1-candidate." + "a" * 40


class ReleasePins(unittest.TestCase):
    def check(self, dependency, pin, version="0.0.1"):
        with TemporaryDirectory() as directory:
            pom = Path(directory) / "mod.pom"
            pom.write_text(f"""<project>
              <groupId>dev.nstut.questweft</groupId><artifactId>{ARTIFACT}</artifactId>
              <version>{version}</version><licenses><license><name>MIT</name></license></licenses>
              <dependencies><dependency><groupId>dev.nstut.questweft</groupId>
                <artifactId>questweft-{TARGET}</artifactId><version>{dependency}</version>
              </dependency></dependencies>
            </project>""", encoding="utf8")
            check_pom(pom, ARTIFACT, TARGET, False, pin)

    def test_exact_pin(self):
        for version in ("0.0.1", CANDIDATE):
            self.check(version, version)

    def test_reject_wrong_dependency(self):
        for version in ("0.0.1", CANDIDATE[:-1] + "b", CANDIDATE + "_mapped_official_1.20.1"):
            with self.subTest(version=version), self.assertRaises(ValueError):
                self.check(version, CANDIDATE)
        with self.assertRaises(ValueError):
            self.check(CANDIDATE, "0.0.1")

    def test_reject_candidate_mod_version(self):
        with self.assertRaises(ValueError):
            self.check(CANDIDATE, CANDIDATE, CANDIDATE)


if __name__ == "__main__":
    unittest.main()
