#!/usr/bin/env bash
# Run writer first. Pass its stopped disposable directory to reader and missing.
set -euo pipefail
cd "$(dirname "$0")/.."
mode=${1:?writer, reader or missing}
work=$(mktemp -d "$PWD/diag-run.$mode.XXXXXX")
echo "$work"
mkdir "$work/mods"
ln -s "$PWD/disposable/libraries" "$work/libraries"
cp disposable/{forge-*.jar,minecraft_server*.jar,eula.txt} "$work/"
cp disposable/mods/{ftb-library-*,ftb-quests-*,item-filters-*}.jar \
   ../../forge-1.12.2/build/libs/questweft-forge-1.12.2-0.0.1.jar diagnostics.jar "$work/mods/"
touch "$work/disposable-diagnostics" "$work/authoring" "$work/$mode"
cp disposable/mods/{Ce6I4WUE,KPid9MeX,OFVYKsAk,applied-*,melonlib-*,mysticallib-*}.jar "$work/mods/"
for project in Create Mekanism AE2; do
    cp ../../../Questweft-"$project"/forge-1.12.2/build/libs/*-0.0.1.jar "$work/mods/"
done
name=WeftA
args=()
if [[ $mode != missing ]]; then
    cp disposable/mods/KDvYkUg3.jar ../../../Questweft-Refined-Storage/forge-1.12.2/build/libs/*-0.0.1.jar "$work/mods/"
fi
case "$mode" in
    writer) ;;
    missing|reader)
        test -f "$2/writer"
        grep -q 'AUTHOR_EXIT packets=5 quests=5' "$2/server.log"
        cp -a "$2/config" "$work/"
        if [[ $mode == reader ]]; then
            cp -a "$2/world" "$work/"
            cp repairs.jar "$work/mods/"
            touch "$work/repairs"
            name=WeftB
        else
            # Only take a configuration copy. A world with deleted mod blocks needs Forge remapping.
            args=(-PmissingRS)
            mkdir -p missing-run/mods
            for mod in editor-run/mods/*.jar; do
                case "$mod" in *KDvYkUg3*|*Refined-Storage*) continue;; esac
                cp "$mod" missing-run/mods/
            done
        fi ;;
    *) exit 2 ;;
esac
printf '%s\n' server-ip=127.0.0.1 server-port=25594 online-mode=false level-name=world \
    level-type=FLAT level-seed=1122 view-distance=3 generate-structures=false difficulty=0 \
    snooper-enabled=false > "$work/server.properties"
(cd "$work" && exec timeout 300 "$JAVA_HOME/bin/java" -XX:ActiveProcessorCount=2 -Xmx1g \
    -jar forge-*.jar nogui >server.log 2>&1) &
pid=$!
trap 'touch "$work/finish"' EXIT
for ((i=0; i<85; i++)); do
    if grep -qs AUTHOR_READY "$work/server.log"; then break; fi
    if ! kill -0 "$pid" 2>/dev/null; then tail -25 "$work/server.log"; exit 1; fi
    sleep 1
done
grep AUTHOR_READY "$work/server.log"
(cd ../../forge-1.12.2 && timeout 235 bash gradlew --offline --no-daemon --max-workers=1 -PfullEditor \
    -PeditorTest -PdiagnosticRoot="$work" -Pobserver="$name" "${args[@]}" runClient -x downloadAssets >"$work/client.log" 2>&1)
grep "AUTHOR_SUCCESS $mode" "$work/client.log"
touch "$work/finish"
wait "$pid"
grep -E 'AUTHOR_EXIT|DIAG_IDLE_OK' "$work/server.log"
