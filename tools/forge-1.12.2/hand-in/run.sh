#!/usr/bin/env bash
# Usage: JAVA_HOME=/path/to/jdk8 bash hand-in/run.sh [removed before credited claim split party provider damaged orphan cancel]
set -euo pipefail
cd "$(dirname "$0")/.."
root=$PWD
mkdir -p hand-run
if (( $# == 0 )); then set -- removed before credited claim split party provider; fi
for step in "$@"; do
    work=$(mktemp -d "$root/hand-run/$step.XXXXXX")
    echo "$work"
    mkdir "$work/mods"
    ln -s "$root/disposable/libraries" "$work/libraries"
    cp disposable/{forge-*.jar,minecraft_server*.jar,eula.txt} "$work/"
    cp disposable/mods/{ftb-library-*,ftb-quests-*,item-filters-*}.jar \
        ../../forge-1.12.2/build/libs/questweft-forge-1.12.2-0.0.1.jar hand-in.jar "$work/mods/"
    touch "$work/disposable-hand-in-world"
    printf '%s\n' server-ip=127.0.0.1 server-port=25587 online-mode=false level-name=world \
        level-type=FLAT level-seed=1122 view-distance=3 generate-structures=false snooper-enabled=false > "$work/server.properties"
    (
        cd "$work"
        for phase in crash recover verify; do
            expected=0
            [[ $phase != crash ]] || expected=71
            code=0
            timeout 140 "$JAVA_HOME/bin/java" -XX:TieredStopAtLevel=1 -XX:ActiveProcessorCount=2 -Xmx1g \
                -DhandIn.step="$step" -DhandIn.phase="$phase" -jar forge-*.jar nogui > "$phase.log" 2>&1 || code=$?
            if [[ $code != "$expected" ]] || ! grep -E "HAND_IN_(HALT $step |PASS $step $phase)" "$phase.log"; then
                tail -60 "$phase.log"
                exit 1
            fi
            python3 "$root/hand-in/audit.py" "$step" "$phase" | tee "$phase.audit"
            if [[ "$phase" == crash && ( "$step" == damaged || "$step" == orphan ) ]]; then
                python3 "$root/hand-in/damage.py" "$step"
            fi
        done
    )
done
