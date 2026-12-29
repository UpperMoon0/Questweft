#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
export JAVA_TOOL_OPTIONS="-XX:ActiveProcessorCount=1 -XX:TieredStopAtLevel=1"
export LIBGL_ALWAYS_SOFTWARE=1 ALSOFT_DRIVERS=null LP_NUM_THREADS=1
work=$(mktemp -d "$PWD/diag-run.pair.XXXXXX")
echo "$work"
mkdir -p "$work/WeftA/forge-1.12.2" "$work/WeftA/tools/forge-1.12.2/editor-run"
cp ../../{gradle.properties,LICENSE} "$work/WeftA/"
(cd ../.. && git archive 981adb6 forge-1.12.2/src forge-1.12.2/gradle forge-1.12.2/gradlew forge-1.12.2/gradle.properties forge-1.12.2/settings.gradle forge-1.12.2/build.gradle) | tar -x -C "$work/WeftA"
mkdir -p "$work/WeftA/forge-1.12.2/build"
cp -a ../../forge-1.12.2/build/{fg_cache,downloadMCMeta} "$work/WeftA/forge-1.12.2/build/"
cp -a editor "$work/WeftA/tools/forge-1.12.2/"
cp -a editor-run/{config,mods,options.txt} "$work/WeftA/tools/forge-1.12.2/editor-run/"
sed -i 's/enabled=true/enabled=false/' "$work/WeftA/tools/forge-1.12.2/editor-run/config/splash.properties"
echo "tasks.withType(JavaExec).configureEach { maxHeapSize = '1500m' }" >> "$work/WeftA/forge-1.12.2/build.gradle"
python3 traffic/pair.py "$work"
cp -a "$work/WeftA" "$work/WeftB"
out="$work/build"
mkdir -p "$out/classes"
module=../../forge-1.12.2
cp=$(sed -n 's/^Classpath: //p' "$module/build/reobfJar/log.txt" | paste -sd:)
cp="$cp:$module/build/classes/java/main:editor-run/mods/*"
"$JAVA_HOME/bin/javac" -proc:none -cp "$cp" -d "$out/classes" "$work/RepairServer.java"
"$JAVA_HOME/bin/jar" cf "$out/dev.jar" -C "$out/classes" .
"$JAVA_HOME/bin/java" -Xmx512m -cp "$cp" net.md_5.specialsource.SpecialSource --in-jar "$out/dev.jar" --out-jar "$work/repairs.jar" --srg-in "$module/build/createMcpToSrg/output.tsrg" --live
unset REOPEN_FROM
sed -n '/^mkdir "\$work\/mods"/,/^start_server() {/{ /^start_server() {/!p; }' repairs/run.sh | sed 's/cp repairs.jar/cp "$work\/repairs.jar"/;s/server-port=25585/server-port=25586/' > "$work/setup.sh"
root=$PWD
source "$work/setup.sh"
if [[ -n "${BASELINE:-}" ]]; then cp "$BASELINE"/mods/quest*.jar "$work/mods/"; fi
Xvfb :112 -screen 0 1280x800x24 -nolisten tcp > "$work/displayA.log" 2>&1 & xa=$!
Xvfb :113 -screen 0 1280x800x24 -nolisten tcp > "$work/displayB.log" 2>&1 & xb=$!
trap 'touch "$work/finish"; kill "$xa" "$xb" "${relay:-}" 2>/dev/null || true' EXIT
(cd "$work" && exec timeout 300 "$JAVA_HOME/bin/java" -XX:ActiveProcessorCount=2 -Xmx1g -jar forge-*.jar nogui >first.log 2>&1) & server=$!
python3 traffic/count.py pair > "$work/frames.txt" & relay=$!
client() {
    cd "$work/$1/forge-1.12.2"
    DISPLAY="$2" timeout 260 bash gradlew --offline --no-daemon --max-workers=1 -PfullEditor -PeditorTest -PdiagnosticRoot="$work" -Pobserver="$1" runClient -x downloadAssets -x downloadMCMeta > "$work/$1.log" 2>&1
}
client WeftA :112 & owner=$!
sleep 6
client WeftB :113 & rival=$!
wait "$owner"
wait "$rival"
wait "$relay"
touch "$work/finish"
wait "$server"
grep -E 'PAIR_|DIAG_IDLE' "$work/first.log"
