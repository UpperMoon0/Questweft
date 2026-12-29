#!/usr/bin/env bash
# Requires Java 21 and an EULA-accepted NeoForge 21.1.240 server with FTB dependencies.
set -eu
fixture=$(realpath "$(dirname "$0")")
server=$(realpath "${1:?provide the prepared server directory}")
core=$(realpath "${2:?provide the core JAR}")
dest=${3:?provide an unused output directory}
grep -q '^eula=true' "$server/eula.txt"
mkdir "$dest"
cd "$dest"
mkdir mods classes
ln -s "$server/libraries" libraries
cp "$server/eula.txt" .
cp "$server"/mods/{architectury,ftb-*}*.jar mods/
cp "$core" mods/test-core.jar
classpath=$(find -L libraries mods -name '*.jar' -print | paste -sd:)
javac -proc:none -cp "$classpath" -d classes "$fixture/HandInServer.java"
jar --update --file mods/test-core.jar -C classes .
touch disposable-hand-in-world
printf '%s\n' 'server-ip=127.0.0.1' 'server-port=25681' 'online-mode=false' 'enforce-secure-profile=false' \
    'view-distance=2' 'simulation-distance=2' 'level-type=minecraft:flat' 'generate-structures=false' \
    'level-seed=1048576' 'spawn-protection=0' 'allow-nether=false' > server.properties
shift 3
if [[ $# = 0 ]]; then set -- before removed credited xp; fi
for step in "$@"; do
    case "$step" in before|removed|credited|xp) ;; *) exit 2 ;; esac
    for phase in crash recover verify; do
        log=$step-$phase.log
        expected=0
        if [[ $phase = crash ]]; then expected=71; fi
        status=0
        timeout 180 java -Xmx1900m -XX:ActiveProcessorCount=2 -XX:TieredStopAtLevel=1 -DhandIn.step="$step" -DhandIn.phase="$phase" \
            @libraries/net/neoforged/neoforge/21.1.240/unix_args.txt --world "world-$step" nogui > "$log" 2>&1 || status=$?
        if [[ $status != "$expected" ]]; then tail -80 "$log"; exit 1; fi
        grep HAND_IN_ "$log"
        if [[ $phase = crash ]]; then grep -q "HAND_IN_HALT $step " "$log"
        else grep -q "HAND_IN_PASS $step $phase" "$log"; fi
    done
done
