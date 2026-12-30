#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
root=$(mktemp -d "$PWD/diag-run.receipts.XXXXXX")
echo "$root"
work="$root/seed"
mkdir -p "$work/mods" "$work/classes"
ln -s "$PWD/disposable/libraries" "$work/libraries"
cp disposable/{forge-*.jar,minecraft_server*.jar,eula.txt} "$work/"
module=${MODULE:-../../forge-1.12.2}
cp disposable/mods/{ftb-library-*,ftb-quests-*,item-filters-*}.jar "$module"/build/libs/questweft-forge-1.12.2-0.0.1.jar diagnostics.jar "$work/mods/"
touch "$work/disposable-diagnostics" "$work/repairs" "$work/repeat"
printf '%s\n' server-ip=127.0.0.1 server-port=25765 online-mode=false level-name=world level-type=FLAT level-seed=1122 view-distance=3 generate-structures=false difficulty=0 snooper-enabled=false > "$work/server.properties"
export JAVA_TOOL_OPTIONS="-XX:ActiveProcessorCount=2 -XX:TieredStopAtLevel=1"
bash receipts/compile.sh "$work"
cd "$work"
sha256sum mods/*.jar
timeout 100 "$JAVA_HOME/bin/java" -Xmx1g -Dround=1 -jar forge-*.jar nogui >seed.log 2>&1
grep REPEAT_ seed.log
grep -q REPEAT_PASS seed.log
