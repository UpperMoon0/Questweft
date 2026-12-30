#!/usr/bin/env bash
# Run from a Forge 2864 fixture prepared as described in the evidence.
set -euo pipefail
cd "$(dirname "$0")/.."
module=${MODULE:-../../forge-1.12.2}
work=$(mktemp -d "$PWD/diag-run.workshop.XXXXXX")
echo "$work"
cp=$(sed -n 's/^Classpath: //p' "$module/build/reobfJar/log.txt" | paste -sd:)
cp="$cp:$module/build/classes/java/main"
mkdir "$work/classes" "$work/mods"
javac -proc:none -cp "$cp" -d "$work/classes" workshop/*.java
cp -r workshop/extension/assets "$work/classes/"
jar cf "$work/dev.jar" -C "$work/classes" .
java -Xmx512m -cp "$cp" net.md_5.specialsource.SpecialSource --in-jar "$work/dev.jar" \
  --out-jar "$work/mods/workshop.jar" --srg-in "$module/build/createMcpToSrg/output.tsrg" --live
ln -s "$PWD/disposable/libraries" "$work/libraries"
cp disposable/{forge-*.jar,minecraft_server*.jar,eula.txt} "$work/"
cp disposable/mods/{ftb-library-*,ftb-quests-*,item-filters-*}.jar "$module"/build/libs/questweft-forge-1.12.2-0.0.1.jar "$work/mods/"
cp -r workshop/core/config "$work/"
cp workshop/extension/*.snbt "$work/config/ftbquests/normal/chapters/00771000/"
if [[ -n ${KUBE:-} ]]; then
  cp "$KUBE" "$work/mods/"
  mkdir "$work/kubejs"
  cp workshop/bakery.js "$work/kubejs/"
fi
cd "$work"
touch disposable-bakery
printf '%s\n' server-ip=127.0.0.1 server-port=25590 online-mode=false level-name=world level-type=FLAT level-seed=1122 view-distance=3 generate-structures=false snooper-enabled=false > server.properties
for phase in play reload; do
  timeout 280 java -XX:TieredStopAtLevel=1 -Xmx1g -jar forge-*.jar nogui > "$phase.log" 2>&1 || { tail -45 "$phase.log"; exit 1; }
  grep "BAKERY PASS $phase" "$phase.log"
  if [[ -n ${KUBE:-} ]]; then grep "BAKERY SCRIPT PASS" "$phase.log"; fi
done
