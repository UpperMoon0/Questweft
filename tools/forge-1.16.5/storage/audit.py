"""Recheck raw AE2 CPU identities, original inputs, obstructions and payouts."""
import json
from pathlib import Path
import re
import sys

def verify(root):
    for mode in ("both", "ae2", "rs"):
        for run in ("control", "clean", "crash"):
            name = f"{mode}-{run}"
            ledger = json.loads((root / (name + ".json")).read_text())
            ae, rs = mode != "rs", mode != "ae2"
            stages = {"before", "blocked", "finish"}
            if run != "control":
                stages.add("resume")
            assert set(ledger) == stages, name
            for stage, entry in ledger.items():
                assert entry["mode"] == mode and entry["rival"] == 0, name
                assert entry["aeUptime"] >= int(ae) and entry["rsUptime"] >= int(rs)
                if stage in ("before", "resume"):
                    assert (entry["aeBusy"], entry["rsBusy"]) == (ae, rs)
                    assert entry["aeCredit"] == entry["rsCredit"] == 0
                else:
                    assert not entry["aeBusy"] and not entry["rsBusy"]
                    assert (entry["aeCredit"], entry["rsCredit"]) == (ae, rs)
                    assert (entry["sticks"], entry["nuggets"]) == (64 * ae, 81 * rs)
                assert (entry["deliveredAE"], entry["deliveredRS"]) == (
                    (64 * ae, 81 * rs) if stage == "finish" else (0, 0))
            job = "RS only"
            if ae:
                lines = (root / (name + ".txt")).read_text().splitlines()
                assert [line.split()[0] for line in lines] == ["WEFT_CHECKPOINT", "WEFT_RECONNECT"]
                ids = []
                for line in lines:
                    assert 'inventory:[{cnt:8L,craft:0b,is:{id:"minecraft:oak_log"' in line
                    assert 'waitingFor:[]' in line and 'finalOutput:{cnt:64L' in line
                    ids.append(re.search(r'CraftID:"([^"]+)"', line)[1])
                assert ids[0] == ids[1]
                job = ids[0]
            print(name, job, "delivered", ledger["finish"]["sticks"], ledger["finish"]["nuggets"])

if __name__ == "__main__":
    if not __debug__:
        raise RuntimeError("Checks require enabled assertions")
    verify(Path(sys.argv[1]))
