"""Controller-only tests. No Minecraft process or live gameplay evidence."""
import json
from pathlib import Path
import tempfile
import unittest
from unittest.mock import patch

from run import ARGS, main
from test_factory_restart import CHILD


class ForgeController(unittest.TestCase):
    def setUp(self):
        tmp = tempfile.TemporaryDirectory()
        self.addCleanup(tmp.cleanup)
        self.root = Path(tmp.name)
        self.seed = self.root / "seed"
        self.out = self.root / "results"
        for name in ("world/level.dat", ARGS, "mods/weftfixture.jar"):
            path = self.seed / name
            path.parent.mkdir(parents=True)
            path.touch()
        (self.seed / "eula.txt").write_text("eula=true\n")
        (self.seed / "server.properties").write_text(
            "server-ip=127.0.0.1\nserver-port=25675\nonline-mode=false\n"
            "enable-query=false\nenable-rcon=false\nlevel-name=world\n")
        self.child = self.root / "stub"
        self.child.write_text(CHILD)
        self.child.chmod(0o700)

    def invoke(self, mode="off"):
        with patch("sys.argv", ["run.py", str(self.seed), str(self.out), "--storage", mode]), \
                patch("run.JVM", [str(self.child)]), patch.dict("os.environ", JAVA_TOOL_OPTIONS=""):
            main()

    def test_copies_and_exits(self):
        self.invoke()
        report = json.loads((self.out / "results.json").read_text())
        self.assertEqual([s["exit"] for entries in report["runs"].values() for s in entries],
                         [0, 0, 0, -9, 0])
        self.assertFalse((self.seed / "world/started").exists())
        self.assertFalse((self.seed / "disposable-restart").exists())

    def test_requires_loopback(self):
        with (self.seed / "server.properties").open("a") as settings:
            settings.write("server-ip=0.0.0.0\n")
        with self.assertRaisesRegex(ValueError, "server-ip"):
            self.invoke()

    def test_missing_order_rejected(self):
        with self.assertRaisesRegex(ValueError, "missing requested storage"):
            self.invoke("both")


if __name__ == "__main__":
    unittest.main()
