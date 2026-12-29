#!/usr/bin/env bash
set -euo pipefail
here=$(cd "$(dirname "$0")" && pwd)
base=$(realpath "${1:?provide an installed server directory}")
dest=$(realpath -m "${2:?provide an unused directory}")
shift 2
grep -q '^eula=true' "$base/eula.txt"
mkdir "$dest"
cd "$dest"
mkdir classes
ln -s "$base/libraries" libraries
cp -r "$base/mods" "$base/eula.txt" .
sed 's/^server-port=.*/server-port=25701/' "$base/server.properties" > server.properties
grep -qx 'server-ip=127.0.0.1' server.properties
grep -qx 'online-mode=false' server.properties
grep -qx 'server-port=25701' server.properties
touch disposable-hand-in-world
core=mods/questweft-neoforge-26.1.2-0.0.1.jar
sha256sum mods/*.jar "$here/HandInServer.java" "$here/run.sh" > inputs.sha256
unzip -p mods/ftb-library-neoforge-*.jar 'META-INF/jarjar/json5-java-*.jar' > json5.jar
cp=$(find -L libraries mods -name '*.jar' ! -path '*/net/minecraft/server/*' | paste -sd:)
javac -proc:none -cp "json5.jar:$cp" -d classes "$here/HandInServer.java"
jar --update --file "$core" -C classes .
if [[ $# = 0 ]]; then set -- before removed credited xp claim split party; fi
number=0
if [[ -n ${CLIENT_PROFILE:-} ]]; then
    python3 "$here/client.py" "$CLIENT_PROFILE" >client.log 2>&1 &
    client=$!
    trap 'kill "$client" 2>/dev/null || true; wait "$client" || true' EXIT
fi
for step in "$@"; do
    phases=(crash recover verify)
    case "$step" in
        before|removed|credited|xp|claim|split) ;;
        party) phases=(crash move recover verify) ;;
        *) exit 2 ;;
    esac
    for phase in "${phases[@]}"; do
        log="$step-$phase.log"
        expected=0
        if [[ $phase == crash || $phase == move ]]; then expected=71; fi
        connection=-1
        if [[ $step != party && $phase != crash && -n ${client:-} ]]; then
            kill -0 "$client"
            connection=$number
            number=$((number + 1))
        fi
        status=0
        timeout 420 java -Xmx1900m -XX:ActiveProcessorCount=1 -XX:TieredStopAtLevel=1 \
            -DhandIn.connection="$connection" -DhandIn.step="$step" -DhandIn.phase="$phase" \
            @libraries/net/neoforged/neoforge/26.1.2.76/unix_args.txt --world "world-$step" nogui > "$log" 2>&1 || status=$?
        echo "HAND_IN_EXIT $step $phase $status"
        if [[ $status != "$expected" ]]; then tail -60 "$log"; exit 1; fi
        grep '^HAND_IN_' "$log"
        checkpoint=checkpoints/$step/$phase
        mkdir -p "$checkpoint"
        cp -r world-"$step"/{players,ftbquests,questweft} "$checkpoint/"
        if [[ $expected == 71 ]]; then grep -q "^HAND_IN_HALT $step " "$log"
        else grep -q "^HAND_IN_PASS $step $phase" "$log"; fi
    done
    mv config "config-$step"
done
