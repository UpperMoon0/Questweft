#!/bin/bash
set -eu
here=$(cd "$(dirname "$0")" && pwd)
base=$(realpath "$1")
core=$(realpath "$2")
version=$3
mkdir "$4"
cd "$4"
grep -qx eula=true "$base/eula.txt"
cp "$base/eula.txt" .
ln -s "$base/libraries" libraries
mkdir mods classes
cp "$base"/mods/ftb-*.jar mods/
cp "$core" mods/core.jar
printf '%s\n' 'server-ip=127.0.0.1' 'server-port=25736' 'online-mode=false' 'view-distance=2' 'simulation-distance=2' 'level-type=minecraft:flat' 'level-seed=20261229' 'max-tick-time=-1' >server.properties
mkdir -p config/ftbquests/quests/chapters
q=config/ftbquests/quests
case "$version" in
1.21.1)
  loader=21.1.240
  cp "$base"/mods/architectury-*.jar mods/
  cp "$here/Recovery.java" .
  sed 's/no_toast/disabled/; s/can_repeat: true/can_repeat: false/' "$here/../repeat-1.21.1/chapter.snbt" > "$q/chapters/0000000000751001.snbt"
  region=world/region;;
26.1.2)
  loader=26.1.2.76
  cp "$here/../repeat-26.1.2/data.json5" "$q/data.json5"
  sed 's/no_toast/disabled/; s/can_repeat: true/can_repeat: false/' "$here/../repeat-26.1.2/chapter.json5" > "$q/chapters/0000000000751001.json5"
  sed 's/ServerQuestFile.INSTANCE/ServerQuestFile.getInstance()/' "$here/Recovery.java" > Recovery.java
  region=world/dimensions/minecraft/overworld/region;;
*) exit 2;;
esac
sha256sum mods/* Recovery.java "$q"/chapters/* > inputs.sha256
if [[ -e "$q/data.json5" ]]; then sha256sum "$q/data.json5" >> inputs.sha256; fi
classpath=$(find -L libraries mods -name '*.jar' ! -path '*/net/minecraft/server/*' | paste -sd:)
if [[ $version == 1.21.1 ]]; then classpath=$(find -L libraries mods -name "*.jar" | paste -sd:); fi
javac -J-XX:ActiveProcessorCount=1 -J-XX:TieredStopAtLevel=1 -proc:none -cp "$classpath" -d classes *.java
jar --update --file mods/core.jar -C classes .
for i in 0 1 2 3; do
  status=0
  timeout 320 java -Xmx1750m -XX:TieredStopAtLevel=1 -XX:ActiveProcessorCount=1 -Dprovider.step=$i \
    @"libraries/net/neoforged/neoforge/$loader/unix_args.txt" nogui > "$i.log" 2>&1 || status=$?
  echo "STEP $i exit $status"
  if [[ $i == 0 ]]; then
    [[ $status == 71 ]] && grep -q '^PROVIDER_HALT step=0' "$i.log" || { tail -25 "$i.log"; exit 1; }
  else
    [[ $status == 0 ]] && grep -q "^PROVIDER_PASS step=$i" "$i.log" || { tail -25 "$i.log"; exit 1; }
  fi
  grep -E "^PROVIDER_|Recorded .* as (SETTLED|VOID)|open hand-in receipts" "$i.log"
  mkdir "save$i"
  cp -r world/{questweft,ftbquests} "$region/r.0.0.mca" provider.log "save$i"
done
python3 -B "$here/audit.py" "$PWD"
