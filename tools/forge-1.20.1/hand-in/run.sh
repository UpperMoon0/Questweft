#!/usr/bin/env bash
set -euo pipefail
fixture=$(realpath "$(dirname "$0")")
cd "$fixture/../../../forge-1.20.1"
if [[ $# = 0 ]]; then echo "Usage: bash run.sh UNUSED_DIRECTORY [CASE ...]" >&2; exit 2; fi
if [[ $1 = /* ]]; then out=$1; else out="$PWD/$1"; fi
shift
if [[ ${HAND_IN_EULA:-} != true ]]; then
    echo 'Set HAND_IN_EULA=true only after accepting the Minecraft EULA.' >&2
    exit 2
fi
mkdir "$out"
if [[ $# = 0 ]]; then set -- before removed credited xp split claim party events repeat; fi
for step in "$@"; do
    case "$step" in
        events) phases=(live) ;;
        bonus|load10000|load100000) phases=(first) ;;
        repeat|reduced|item|mixed) phases=(first second verify) ;;
        party|transfer) phases=(crash move recover verify) ;;
        before|removed|credited|xp|claim|split) phases=(crash recover verify) ;;
        *) exit 2 ;;
    esac
    dir="$out/$step"
    mkdir "$dir"
    touch "$dir/disposable-hand-in-world"
    echo 'eula=true' > "$dir/eula.txt"
    printf '%s\n' 'server-ip=127.0.0.1' 'server-port=25681' 'online-mode=false' 'enforce-secure-profile=false' \
        'view-distance=2' 'simulation-distance=2' 'level-type=minecraft:flat' 'generate-structures=false' \
        'level-seed=1048576' 'spawn-protection=0' 'allow-nether=false' > "$dir/server.properties"
    if [[ $step == load* ]]; then
        python3 "$fixture/receipt_seed.py" "$dir" "$step"
    fi
    for phase in "${phases[@]}"; do
        log="$dir/$phase.log"
        status=0
        expected=0
        if [[ -f "$out/launch.json" ]]; then
            if [[ $phase = crash || $phase = move ]]; then expected=71; fi
            timeout 480 python3 "$fixture/restart.py" "$dir" "$phase" > "$log" 2>&1 || status=$?
        else
            # The Gradle task checks the first child exit code itself.
            timeout 480 bash ../gradlew --console=plain --max-workers=2 -I "$fixture/server.init.gradle" \
                -PhandInTest -PhandInDir="$dir" -PhandInStep="$step" -PhandInPhase="$phase" \
                -x downloadAssets runServer > "$log" 2>&1 || status=$?
        fi
        if [[ $status != "$expected" ]]; then
            tail -80 "$log"
            exit 1
        fi
        grep HAND_IN_ "$log"
        if [[ $phase = crash || $phase = move ]]; then grep -q "HAND_IN_HALT $step " "$log"
        else grep -q "HAND_IN_PASS $step $phase" "$log"; fi
        python3 "$fixture/audit.py" "$dir/world-$step" "$phase"
    done
done
