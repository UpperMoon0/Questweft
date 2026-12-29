#!/usr/bin/env bash
set -euo pipefail
: "${SEED:?Set SEED to the stopped shared storage seed directory}"
seed=$(realpath "$SEED")
test -f "$seed/world/level.dat"
base=$PWD
grep -Fxq 'server-ip=127.0.0.1' server.properties
grep -Fxq 'online-mode=false' server.properties
grep -Fxq 'eula=true' eula.txt
export JAVA_TOOL_OPTIONS=-XX:ActiveProcessorCount=2
profile=()
if [[ "${PROFILE:-0}" == 1 ]]; then
    profile=(-Dweft.profile=true -XX:StartFlightRecording=settings=profile,filename=bench.jfr,dumponexit=true)
fi
sha256sum mods/*.jar forge-*.jar minecraft_server*.jar
# Include relative names and file contents, with a stable path order.
digest() (
    cd "$1"
    find config world -type f -print0 | LC_ALL=C sort -z | xargs -0 sha256sum | sha256sum | cut -d' ' -f1
)
original=$(digest "$seed")
echo "Seed SHA256 $original"
if [[ $# == 0 ]]; then set -- 2 0 1 1 0 2; fi
for teams; do
    case "$teams" in 0|1|2) ;; *) exit 2 ;; esac
    dir=$(mktemp -d "$base/bench$teams.XXXXXX")
    cp -a "$seed"/{config,world} "$dir/"
    test "$(digest "$dir")" = "$original"
    cp server.properties eula.txt "$dir/"
    ln -s "$base"/{libraries,mods,forge-1.12.2-14.23.5.2864.jar,minecraft_server.1.12.2.jar} "$dir/"
    echo "Trial $teams in $dir"
    (cd "$dir" && timeout 100 "$JAVA_HOME/bin/java" -XX:TieredStopAtLevel=1 -Xms512m -Xmx1300m \
        "${profile[@]}" -Dweft.bench="$teams" -jar forge-1.12.2-14.23.5.2864.jar nogui > trial.log 2>&1)
    grep 'PACKBENCH ' "$dir/trial.log"
    grep -q "PACKBENCH PASS teams=$teams" "$dir/trial.log"
done
