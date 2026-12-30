#!/usr/bin/env bash
# Use a fresh directory for each workload, never an existing server save.
set -euo pipefail
flat=$(realpath "$(dirname "$0")/../flat.py")
server=$(realpath "${1:?offline Forge server template with add-ons}")
core=$(realpath "${2:?disposable-only.jar built with ../factory/build.sh}")
dest=$(realpath -m "${3:?new directory for results}")
shift 3
grep -q '^eula=true' "$server/eula.txt"
unzip -p "$core" dev/nstut/questweft/LiveFactory.class > /dev/null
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
    touch disposable-restart
    printf '%s\n' 'server-ip=127.0.0.1' 'server-port=25687' 'online-mode=false' 'view-distance=3' \
        'level-type=default' 'generate-structures=false' 'level-seed=1048576' 'spawn-protection=0' \
        'allow-nether=false' 'enable-rcon=false' 'enable-query=false' > server.properties
    for phase in "$mode" resume; do
        status=0
        expected=0
        if [[ $phase = crash ]]; then expected=72; fi
        timeout -k 20 360 java -Xmx2100m -XX:ActiveProcessorCount=2 -XX:TieredStopAtLevel=1 \
            -Dweft.restart="$phase" -jar forge-1.16.5-36.2.42.jar nogui > "$phase.log" 2>&1 || status=$?
        if [[ $status != "$expected" ]]; then tail -70 "$phase.log"; exit 1; fi
        grep "WEFT_UNLOADED $phase" "$phase.log"
        grep WEFT_RESTART "$phase.log"
        if [[ $mode = control ]]; then break; fi
    done
    python3 - "$mode" <<'PY'
from pathlib import Path
import json, re, sys
mode = sys.argv[1]
samples = {}
for phase in ([mode] if mode == "control" else [mode, "resume"]):
    for key, line in re.findall(r'WEFT_RESTART (\w+) (\{[^\n]+\})', Path(phase + ".log").read_text()):
        assert key not in samples, key
        samples[key] = json.loads(line)
        s = samples[key]
        assert s["gravel"] == s["millCredit"] == 4 - s["stone"], s
        assert s["iron"] == s["factoryCredit"] == 4 - s["ore"], s
        assert s["team"] == s["committed"] == 8 - s["pending"] and not s["rival"], s
assert 0 < samples["before"]["committed"] < 8 and samples["finish"]["committed"] == 8
if mode != "control":
    for key in samples["before"].keys() - {"uptime", "tick"}:
        assert samples["before"][key] == samples["resume"][key], samples
Path("ledger.json").write_text(json.dumps(samples, indent=2) + "\n")
PY
done
