#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
root=$(mktemp -d "$PWD/diag-run.damage.XXXXXX")
echo "$root"
work="$root/seed"
mkdir -p "$work/mods" "$work/classes"
ln -s "$PWD/disposable/libraries" "$work/libraries"
cp disposable/{forge-*.jar,minecraft_server*.jar,eula.txt} "$work/"
module=${MODULE:-../../forge-1.12.2}
cp disposable/mods/{ftb-library-*,ftb-quests-*,item-filters-*}.jar "$module"/build/libs/questweft-forge-1.12.2-0.0.1.jar diagnostics.jar "$work/mods/"
touch "$work/disposable-diagnostics" "$work/repairs" "$work/damage-trial"
printf '%s\n' server-ip=127.0.0.1 server-port=25769 online-mode=false level-name=world level-type=FLAT level-seed=1122 view-distance=3 generate-structures=false difficulty=0 snooper-enabled=false > "$work/server.properties"
export JAVA_TOOL_OPTIONS="-XX:ActiveProcessorCount=2 -XX:TieredStopAtLevel=1"
cp=$(sed -n 's/^Classpath: //p' "$module/build/reobfJar/log.txt" | paste -sd:)
cp="$cp:$module/build/classes/java/main"
"$JAVA_HOME/bin/javac" -proc:none -cp "$cp" -d "$work/classes" damage/DamageServer.java
"$JAVA_HOME/bin/jar" cf "$work/dev.jar" -C "$work/classes" .
"$JAVA_HOME/bin/java" -Xmx512m -cp "$cp" net.md_5.specialsource.SpecialSource --in-jar "$work/dev.jar" --out-jar "$work/mods/damage.jar" --srg-in "$module/build/createMcpToSrg/output.tsrg" --live
cd "$work"
sha256sum mods/*.jar
phase() {
    timeout 90 "$JAVA_HOME/bin/java" -Xmx1g -Ddamage.phase="$1" -jar forge-*.jar nogui >"$1.log" 2>&1
    grep -E 'Prepared hand-in|Receipt index unavailable|Truncated receipt|Could not verify reward claim|DAMAGE_PASS' "$1.log"
    grep -q "DAMAGE_PASS $1 " "$1.log"
}
phase seed
files=(world/questweft/hand-ins/*.receipt)
test "${#files[@]}" = 1
receipt=${files[0]}
mv "${receipt%.receipt}.guard" original.guard
mv "$receipt" original.receipt
head -c 7 original.receipt >"$receipt"
phase broken
grep -q 'Receipt index unavailable' broken.log
grep -q 'Truncated receipt' broken.log
test ! -e "${receipt%.receipt}.guard"
cp original.receipt "$receipt"
cmp original.receipt "$receipt"
phase restored
test -s "${receipt%.receipt}.guard"
