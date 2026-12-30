#!/usr/bin/env bash
# Use a fresh directory for each workload, never an existing server save.
set -euo pipefail
flat=$(realpath "$(dirname "$0")/../flat.py")
server=$(realpath "${1:?offline Forge server template with add-ons}")
core=$(realpath "${2:?disposable-only.jar built with build.sh}")
dest=$(realpath -m "${3:?new directory for results}")
storage=${4:?choose ae2, rs, or both}
case "$storage" in ae2|rs|both) ;; *) exit 2 ;; esac
shift 4
grep -q '^eula=true' "$server/eula.txt"
unzip -p "$core" dev/nstut/questweft/StorageOrders.class > /dev/null
mkdir "$dest"
if [[ $# = 0 ]]; then set -- control clean crash; fi
for mode in "$@"; do
    case "$mode" in control|clean|crash) ;; *) exit 2 ;; esac
    mkdir "$dest/$mode"
    cd "$dest/$mode"
    python3 -B "$flat" world
    ln -s "$server/libraries" libraries
    cp "$server"/{eula.txt,forge-1.16.5-36.2.42.jar,minecraft_server.1.16.5.jar} .
    cp -r "$server/mods" .
    cp "$core" mods/disposable-only.jar
    sha256sum mods/*.jar > hashes.txt
    touch disposable-storage
    printf '%s\n' 'server-ip=127.0.0.1' "server-port=${STORAGE_PORT:-25688}" 'online-mode=false' 'view-distance=3' \
        'level-type=default' 'generate-structures=false' 'level-seed=1048576' 'spawn-protection=0' \
        'allow-nether=false' 'enable-rcon=false' 'enable-query=false' > server.properties
    for phase in "$mode" resume; do
        status=0
        expected=0
        if [[ $phase = crash ]]; then expected=73; fi
        timeout -k 20 360 java -Xmx2100m -XX:ActiveProcessorCount=2 -XX:TieredStopAtLevel=1 \
            -Dweft.storage="$storage" -Dweft.phase="$phase" -jar forge-1.16.5-36.2.42.jar nogui > "$phase.log" 2>&1 || status=$?
        if [[ $status != "$expected" ]]; then tail -70 "$phase.log"; exit 1; fi
        grep -E "WEFT_(TICKET|UNLOADED) $phase" "$phase.log"
        grep WEFT_STORAGE "$phase.log"
        if [[ $mode = control ]]; then break; fi
    done
    python3 - "$mode" "$storage" <<'PY'
from pathlib import Path
import json, re, sys
mode, storage = sys.argv[1:]
ae, rs = storage != "rs", storage != "ae2"
samples = {}
for phase in ([mode] if mode == "control" else [mode, "resume"]):
    for key, line in re.findall(r'WEFT_STORAGE (\w+) (\{[^\n]+\})', Path(phase + ".log").read_text()):
        assert key not in samples, key
        samples[key] = json.loads(line)
        s = samples[key]
        assert s["mode"] == storage and s["rival"] == 0, s
        assert 0 <= s["deliveredAE"] <= s["sticks"] <= 64 * ae, s
        assert 0 <= s["deliveredRS"] <= s["nuggets"] <= 81 * rs, s
        assert 0 <= s["aeCredit"] <= (ae and not s["aeBusy"]), s
        assert 0 <= s["rsCredit"] <= (rs and not s["rsBusy"]), s
if "stalled" in samples:
    assert samples["stalled"]["aeBusy"] and "cancelled" in samples
if "cancelled" in samples:
    lost = samples["cancelled"]
    assert ae and mode != "control" and not lost["aeBusy"] and not lost["aeCredit"] and not lost["sticks"]
    assert Path("resume.log").read_text().count("WEFT_RETRY originalLogs=8 newInputs=0") == 1
assert set(samples) - {"cancelled", "stalled"} == ({"before", "blocked", "finish"} | ({"resume"} if mode != "control" else set()))
before = samples["before"]
assert (before["aeBusy"], before["rsBusy"]) == (ae, rs), before
for key in ("blocked", "finish"):
    s = samples[key]
    assert (s["aeCredit"], s["rsCredit"]) == (ae, rs), s
    assert (s["sticks"], s["nuggets"]) == (64 * ae, 81 * rs), s
    assert (s["deliveredAE"], s["deliveredRS"]) == ((0, 0) if key == "blocked" else (64 * ae, 81 * rs)), s
Path("ledger.json").write_text(json.dumps(samples, indent=2) + "\n")
PY
done
