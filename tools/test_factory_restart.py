"""Controller tests use an offline Python child with a tiny stdin protocol."""
import copy
import json
import socket
import tempfile
import unittest
from pathlib import Path

from factory_restart import MODES, capture_storage, run, verify
from unittest.mock import patch

CHILD = '''#!/usr/bin/env python3
import json, socket, sys
from pathlib import Path
settings = dict(line.split("=", 1) for line in Path("server.properties").read_text().splitlines() if "=" in line)
assert settings["server-ip"] == "127.0.0.1" and settings["online-mode"] == "false"
assert settings["enable-rcon"] == settings["enable-query"] == "false"
listener = socket.socket()
listener.setsockopt(socket.SOL_SOCKET, socket.SO_REUSEADDR, 1)
listener.bind(("127.0.0.1", int(settings["server-port"])))
listener.listen()
print('Done! For help, type "help"', flush=True)
client, _ = listener.accept()
client.close()
for line in sys.stdin:
    command = line.strip()
    if command == "stop":
        break
    if command.startswith("say "):
        print(command[4:], flush=True)
        continue
    phase = command.split(":")[1]
    marker = Path("world/started")
    if phase == "before":
        marker.touch(exist_ok=False)
    else:
        assert marker.exists()
    total = 5 if phase == "finish" else 2
    cancelled = int(Path.cwd().name == "forced" and phase == "resume")
    data = dict(committed=total, pending=5-total-cancelled, team=total, task=total, rival=0,
                uptime=total, cancelled=cancelled)
    print("QUESTWEFT_RESTART", phase, json.dumps(data), flush=True)
'''


class ControllerTest(unittest.TestCase):
    def setUp(self):
        tmp = tempfile.TemporaryDirectory()
        self.addCleanup(tmp.cleanup)
        base = Path(tmp.name)
        self.source = base / "server"
        self.target = base / "trial"
        for name in ("world/level.dat", "libraries/net/neoforged/neoforge/21.1.240/unix_args.txt"):
            path = self.source / name
            path.parent.mkdir(parents=True)
            path.touch()
        (self.source / "server.properties").write_text("online-mode=true\nserver-ip=0.0.0.0")
        self.child = base / "child"
        self.child.write_text(CHILD)
        self.child.chmod(0o700)
        with socket.socket() as listener:
            listener.bind(("127.0.0.1", 0))
            self.port = listener.getsockname()[1]

    def invoke(self, smoke=False):
        run(self.source, self.target, smoke, self.port, 5, str(self.child))
        report = json.loads((self.target / "results.json").read_text())
        self.assertEqual([segment["exit"] for mode in MODES for segment in report["runs"][mode]],
                         [0, 0, 0, -9, 0])
        self.assertFalse((self.source / "world/started").exists())
        self.assertFalse((self.source / "eula.txt").exists())
        self.assertTrue((self.source / "server.properties").read_text().startswith("online-mode=true"))
        return {mode: {k: v for s in segments for k, v in s["snapshots"].items()}
                for mode, segments in report["runs"].items()}

    @patch.dict("os.environ", JAVA_TOOL_OPTIONS="-Dweft.storage=both")
    def test_storage_checkpoints(self):
        log = self.source / "console.log"
        sample = dict(mode="both", aeBusy=True, rsBusy=True, sticks=0, nuggets=0,
                      aeCredit=0, rsCredit=0, rival=0, aeUptime=5, rsUptime=4)
        log.write_text("QUESTWEFT_STORAGE resume " + json.dumps(sample))
        rows = {"resume": {}}
        capture_storage(log, rows)
        self.assertEqual(rows["resume"]["storage"], sample)
        for key, value in (("aeCredit", 1), ("rsCredit", 1), ("rival", 1), ("sticks", 65),
                           ("nuggets", 82), ("mode", "ae2")):
            log.write_text("QUESTWEFT_STORAGE resume " + json.dumps({**sample, key: value}))
            with self.assertRaises(ValueError):
                capture_storage(log, {"resume": {}})
        log.write_text("")
        with self.assertRaises(ValueError):
            capture_storage(log, {"finish": {}})

    @patch.dict("os.environ", JAVA_TOOL_OPTIONS="-Dweft.storage=ae2 -Dweft.destination=barrel")
    def test_two_exporters(self):
        log = self.source / "console.log"
        sample = dict(mode="ae2", aeBusy=False, rsBusy=False, sticks=64, nuggets=0, aeCredit=1,
                      rsCredit=0, rival=0, aeUptime=4, rsUptime=3, sharedBarrel=True,
                      full=False, aeDelivered=64, rsDelivered=1)
        log.write_text("QUESTWEFT_STORAGE finish " + json.dumps(sample))
        capture_storage(log, {"finish": {}})
        for key, value in (("rsCredit", 1), ("aeDelivered", 65), ("rsDelivered", 0),
                           ("full", True), ("sharedBarrel", False)):
            log.write_text("QUESTWEFT_STORAGE finish " + json.dumps({**sample, key: value}))
            with self.assertRaises(ValueError):
                capture_storage(log, {"finish": {}})

    def test_smoke(self):
        self.assertTrue(all(not values for values in self.invoke(True).values()))

    def test_telemetry(self):
        records = self.invoke()
        for phase, field in (("before", "pending"), ("resume", "cancelled"), ("resume", "rival"),
                             ("finish", "task"), ("finish", "team"), ("finish", "pending")):
            with self.subTest(phase=phase, field=field):
                bad = copy.deepcopy(records)
                bad["forced"][phase][field] += 1
                with self.assertRaises(ValueError):
                    verify(bad)

    def test_preserve(self):
        self.target.mkdir()
        with self.assertRaises(FileExistsError):
            self.invoke()
        self.target = self.source / "nested"
        with self.assertRaises(ValueError):
            self.invoke()

    def test_early_exit(self):
        self.child.write_text("#!/bin/sh\nexit 23\n")
        with self.assertRaisesRegex(RuntimeError, "exited 23"):
            self.invoke()


if __name__ == "__main__":
    unittest.main()
