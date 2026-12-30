#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
work=$(realpath "$1")
test -f "$work/ops.json"
test ! -f "$work/history"
test "$(ls -U "$work/world/questweft/hand-ins" | wc -l)" = 200000
module=${MODULE:-../../forge-1.12.2}
mkdir "$work/mods"
ln -s "$PWD/disposable/libraries" "$work/libraries"
cp disposable/{forge-*.jar,minecraft_server*.jar,eula.txt} "$work/"
cp disposable/mods/{ftb-library-*,ftb-quests-*,item-filters-*}.jar "$module"/build/libs/questweft-forge-1.12.2-0.0.1.jar "$work/mods/"
printf '%s\n' server-ip=127.0.0.1 server-port=25772 online-mode=false level-name=world level-type=FLAT level-seed=1122 view-distance=3 generate-structures=false difficulty=0 snooper-enabled=false > "$work/server.properties"
touch "$work/history"
export JAVA_TOOL_OPTIONS="${BUILD_OPTIONS:-} -XX:ActiveProcessorCount=1 -XX:TieredStopAtLevel=1 -Xmx1500m"
export LIBGL_ALWAYS_SOFTWARE=1 ALSOFT_DRIVERS=null LP_NUM_THREADS=1
for name in WeftA WeftB; do
    project="$work/$name/forge-1.12.2"
    run="$work/$name/tools/forge-1.12.2/editor-run"
    mkdir -p "$project"/{src/editorTest/java,build} "$run"/{mods,config}
    cp ../../{LICENSE,gradle.properties} "$work/$name/"
    mkdir -p "$work/$name/gradle"
    cp ../../gradle/release.gradle "$work/$name/gradle/"
    cp -a ../../forge-1.12.2/{gradle,gradlew,gradle.properties,build.gradle,settings.gradle} "$project/"
    cp -a "$module/src/main" "$project/src/"
    cp connected-history/HistoryClient.java "$project/src/editorTest/java/"
    cp -a ../../forge-1.12.2/build/{fg_cache,downloadMCMeta} "$project/build/"
    cp editor-run/options.txt "$run/"
    sed 's/enabled=true/enabled=false/' editor-run/config/splash.properties > "$run/config/splash.properties"
done
xvfb/usr/bin/Xvfb :172 -screen 0 960x640x24 -nolisten tcp > "$work/display.log" 2>&1 & display=$!
trap 'touch "$work/stop"; kill "$display" 2>/dev/null || true' EXIT
client() {
    cd "$work/$1/forge-1.12.2"
    DISPLAY=:172 timeout 810 bash gradlew --offline --no-daemon --max-workers=1 -PfullEditor -PeditorTest -PdiagnosticRoot="$work" -Pobserver="$1" runClient -x downloadAssets -x downloadMCMeta > "$work/$1.log" 2>&1
}
client WeftA & a=$!
sleep 8
client WeftB & b=$!
cd "$work"
until test -f WeftA.ready && test -f WeftB.ready; do
    kill -0 "$a"; kill -0 "$b"
    sleep 1
done
echo HISTORY_READY_CLIENTS
(while ! test -f stop; do sleep 1; done; echo stop) | timeout 500 "$JAVA_HOME/bin/java" -Xmx1g -jar forge-*.jar nogui > server.log 2>&1 & server=$!
until grep -q 'Done (' server.log; do kill -0 "$server"; sleep 0.1; done
touch connect
wait "$a"
wait "$b"
touch stop
wait "$server"
grep 'HISTORY_PASS' WeftA.log
grep 'HISTORY_PASS' WeftB.log
