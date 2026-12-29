#!/usr/bin/env bash
# Start with the isolated Forge install described in the hand-in instructions.
set -euo pipefail
cd "$(dirname "$0")/.."
root=$PWD
work=$(mktemp -d "$root/diag-run.XXXXXX")
echo "$work"
mkdir "$work/mods"
ln -s "$root/disposable/libraries" "$work/libraries"
cp disposable/{forge-*.jar,minecraft_server*.jar,eula.txt} "$work/"
cp disposable/mods/{ftb-library-*,ftb-quests-*,item-filters-*}.jar \
   ../../forge-1.12.2/build/libs/questweft-forge-1.12.2-0.0.1.jar diagnostics.jar "$work/mods/"
touch "$work/disposable-diagnostics" "$work/repairs"
cp editor-run/editor-fixture/{0..4}.nbt "$work/"
cp repairs.jar disposable/mods/{Ce6I4WUE,KDvYkUg3,KPid9MeX,OFVYKsAk,applied-*,melonlib-*,mysticallib-*}.jar "$work/mods/"
for project in Create Mekanism AE2 Refined-Storage; do
    cp ../../../Questweft-"$project"/forge-1.12.2/build/libs/*-0.0.1.jar "$work/mods/"
done
printf '%s\n' server-ip=127.0.0.1 server-port=25585 online-mode=false level-name=world \
    level-type=FLAT level-seed=1122 view-distance=3 generate-structures=false difficulty=0 \
    snooper-enabled=false > "$work/server.properties"

start_server() {
    (cd "$work" && exec timeout 310 "$JAVA_HOME/bin/java" -XX:ActiveProcessorCount=2 -Xmx1g \
        -jar forge-*.jar nogui >"$1.log" 2>&1) &
    pid=$!
    for ((i=0; i<75; i++)); do
        if grep -qs DIAG_READY "$work/$1.log"; then return; fi
        sleep 1
    done
    tail "$work/$1.log"
    exit 1
}

client() {
    (cd ../../forge-1.12.2 && timeout 210 bash gradlew --offline --no-daemon --max-workers=1 -PfullEditor -PeditorTest -PdiagnosticRoot="$work" -Pobserver="$1" runClient -x downloadAssets >"$work/$2.log" 2>&1)
    grep 'DIAG_OK' "$work/$2.log"
}

trap 'touch "$work/finish"' EXIT
start_server first
client WeftA owner
grep -q 'DIAG_OK repair-13' "$work/owner.log"
test -f "$work/paid"
touch "$work/finish"
wait "$pid"
grep DIAG_IDLE_OK "$work/first.log"
