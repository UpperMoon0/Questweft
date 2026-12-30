#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
work=$(mktemp -d "$PWD/diag-run.teams.XXXXXX")
echo "$work"
mkdir "$work/mods" "$work/classes"
ln -s "$PWD/disposable/libraries" "$work/libraries"
cp disposable/{forge-*.jar,minecraft_server*.jar,eula.txt} "$work/"
module=${MODULE:-../../forge-1.12.2}
cp disposable/mods/{ftb-utilities-*,ftb-library-*,ftb-quests-*,item-filters-*}.jar "$module"/build/libs/questweft-forge-1.12.2-0.0.1.jar "$work/mods/"
touch "$work/repeat-trial"
printf '%s\n' server-ip=127.0.0.1 server-port=25775 online-mode=false level-name=world level-type=FLAT level-seed=1122 view-distance=3 generate-structures=false difficulty=0 snooper-enabled=false > "$work/server.properties"
export JAVA_TOOL_OPTIONS="-XX:ActiveProcessorCount=2 -XX:TieredStopAtLevel=1"
cp=$(sed -n 's/^Classpath: //p' "$module/build/reobfJar/log.txt" | paste -sd:)
cp="$cp:$module/build/classes/java/main:$(echo ~/.gradle/caches/forge_gradle/deobf_dependencies/curse/maven/ftb-utilities-237102/*/*.jar)"
"$JAVA_HOME/bin/javac" -proc:none -cp "$cp" -d "$work/classes" teams/TeamTrial.java
"$JAVA_HOME/bin/jar" cf "$work/dev.jar" -C "$work/classes" .
"$JAVA_HOME/bin/java" -Xmx512m -cp "$cp" net.md_5.specialsource.SpecialSource --in-jar "$work/dev.jar" --out-jar "$work/mods/teams.jar" --srg-in "$module/build/createMcpToSrg/output.tsrg" --live
cd "$work"
sha256sum mods/*.jar
for round in 1 2; do
    timeout 280 "$JAVA_HOME/bin/java" -Xmx1g -Dround="$round" -jar forge-*.jar nogui >"$round.log" 2>&1
    grep TEAM_ "$round.log"
    grep -q TEAM_PASS "$round.log"
done
