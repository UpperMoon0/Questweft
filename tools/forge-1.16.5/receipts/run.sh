#!/usr/bin/env bash
# Never open an existing world. Each case uses its own config and save.
set -euo pipefail
fixture=$(realpath "$(dirname "$0")")
server=$(realpath "${1:?provide an EULA-accepted Forge 36.2.42 server}")
core=$(realpath "${2:?provide disposable-only.jar from build.sh}")
dest=${3:?provide a fresh temporary directory}
shift 3
grep -q '^eula=true' "$server/eula.txt"
unzip -p "$core" dev/nstut/questweft/HandInServer.class > /dev/null
mkdir "$dest"
cd "$dest"
mkdir mods
ln -s "$server/libraries" libraries
cp "$server"/{eula.txt,forge-1.16.5-36.2.42.jar,minecraft_server.1.16.5.jar} .
cp "$core" mods/disposable-only.jar
cp "$server"/mods/{architectury,ftb-library,ftb-quests,ftb-teams,item-filters}*.jar mods/
sha256sum mods/*.jar
touch disposable-hand-in-world
printf '%s\n' 'server-ip=127.0.0.1' 'server-port=25681' 'online-mode=false' 'view-distance=3' \
    'level-type=default' 'generate-structures=false' 'level-seed=1048576' 'spawn-protection=0' \
    'allow-nether=false' 'enable-rcon=false' 'enable-query=false' > server.properties
if [[ $# = 0 ]]; then set -- before removed credited xp claim split mismatch move provider; fi
for step in "$@"; do
    case "$step" in before|removed|credited|xp|claim|split|move|mismatch|provider|auto) ;; *) exit 2 ;; esac
    test ! -e "config-$step"
    python3 -B "$fixture/../flat.py" "world-$step"
    mkdir config
    echo 'versionCheck = false' > config/fml.toml
    for phase in crash recover verify; do
        log=$step-$phase.log
        expected=0
        if [[ $phase = crash ]]; then expected=71; fi
        status=0
        timeout -k 20 360 java -Xmx1100m -XX:ActiveProcessorCount=2 -XX:TieredStopAtLevel=1 \
            -DhandIn.step="$step" -DhandIn.phase="$phase" -jar forge-1.16.5-36.2.42.jar \
            --world "world-$step" nogui > "$log" 2>&1 || status=$?
        if [[ $status != "$expected" ]]; then tail -80 "$log"; exit 1; fi
        grep HAND_IN_ "$log"
        if [[ $phase = crash ]]; then grep -q "HAND_IN_HALT $step " "$log"
        else grep -q "HAND_IN_PASS $step $phase" "$log"; fi
        python3 "$fixture/audit.py" "world-$step" "$phase"
    done
    mv config "config-$step"
done
