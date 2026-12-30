#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
work=$(mktemp -d "$PWD/diag-run.auto-rewards.XXXXXX")
echo "$work"
mkdir "$work/mods" "$work/classes"
ln -s "$PWD/disposable/libraries" "$work/libraries"
cp disposable/{forge-*.jar,minecraft_server*.jar,eula.txt} "$work/"
module=${MODULE:-../../forge-1.12.2}
cp disposable/mods/{ftb-library-*,ftb-quests-*,item-filters-*}.jar "$module"/build/libs/questweft-forge-1.12.2-0.0.1.jar "$work/mods/"
touch "$work/repeat-trial"
printf '%s\n' server-ip=127.0.0.1 server-port=${PORT:-25779} online-mode=false level-name=world level-type=FLAT level-seed=1122 view-distance=3 generate-structures=false difficulty=0 snooper-enabled=false > "$work/server.properties"
export JAVA_TOOL_OPTIONS="-XX:ActiveProcessorCount=2 -XX:TieredStopAtLevel=1"
cp=$(sed -n 's/^Classpath: //p' "$module/build/reobfJar/log.txt" | paste -sd:)
cp="$cp:$module/build/classes/java/main"
"$JAVA_HOME/bin/javac" -proc:none -cp "$cp" -d "$work/classes" auto-rewards/AutoTrial.java
"$JAVA_HOME/bin/jar" cf "$work/dev.jar" -C "$work/classes" .
"$JAVA_HOME/bin/java" -Xmx512m -cp "$cp" net.md_5.specialsource.SpecialSource --in-jar "$work/dev.jar" --out-jar "$work/mods/auto-rewards.jar" --srg-in "$module/build/createMcpToSrg/output.tsrg" --live
cd "$work"
sha256sum mods/*.jar
rounds="1 2"; if [[ ${CONTROL:-false} == true ]]; then rounds=1; fi
for round in $rounds;do
    timeout 300 "$JAVA_HOME/bin/java" -Xmx1g -Dcontrol=${CONTROL:-false} -Dround="$round" -jar forge-*.jar nogui >"$round.log" 2>&1
    grep PAYOUT_ "$round.log"
    grep -q PAYOUT_PASS "$round.log"
done
