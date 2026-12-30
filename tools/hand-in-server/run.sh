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
if [[ ${4:-} = events && $# = 4 ]]; then
    source_file=RewardEvents.java
else
    source_file=HandInServer.java
fi
javac -proc:none -cp "$classpath" -d classes "$fixture/$source_file"
jar --update --file mods/test-core.jar -C classes .
touch disposable-hand-in-world
printf '%s\n' 'server-ip=127.0.0.1' 'server-port=25681' 'online-mode=false' 'enforce-secure-profile=false' \
    'view-distance=2' 'simulation-distance=2' 'level-type=minecraft:flat' 'generate-structures=false' \
    'level-seed=1048576' 'spawn-protection=0' 'allow-nether=false' > server.properties
shift 3
if [[ $# = 0 ]]; then set -- before removed credited xp; fi
for step in "$@"; do
    case "$step" in events) test "$source_file" = RewardEvents.java ;; before|removed|credited|xp|claim|split|party) ;; *) exit 2 ;; esac
    # FTB Quest definitions are global to the server config. Isolate each case.
    test ! -e "config-$step"
    phases=(crash recover verify)
    if [[ $step = events ]]; then phases=(live); fi
    if [[ $step = party ]]; then phases=(crash move recover verify); fi
    for phase in "${phases[@]}"; do
        log=$step-$phase.log
        expected=0
        if [[ $phase = crash || $phase = move ]]; then expected=71; fi
        status=0
        timeout 360 java -Xmx1900m -XX:ActiveProcessorCount=1 -XX:TieredStopAtLevel=1 -DhandIn.step="$step" -DhandIn.phase="$phase" \
            @libraries/net/neoforged/neoforge/21.1.240/unix_args.txt --world "world-$step" nogui > "$log" 2>&1 || status=$?
        if [[ $status != "$expected" ]]; then tail -80 "$log"; exit 1; fi
        grep HAND_IN_ "$log"
        if [[ $step = claim || $step = split ]]; then python3 "$fixture/audit.py" "world-$step" "$phase"; fi
        if [[ $phase = crash || $phase = move ]]; then grep -q "HAND_IN_HALT $step " "$log"
        else grep -q "HAND_IN_PASS $step $phase" "$log"; fi
    done
    mv config "config-$step"
done
