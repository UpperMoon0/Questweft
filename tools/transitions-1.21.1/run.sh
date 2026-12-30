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
printf '%s\n' 'server-ip=127.0.0.1' 'server-port=25735' 'online-mode=false' 'view-distance=2' 'simulation-distance=2' 'level-type=minecraft:flat' 'level-seed=20261229' 'max-tick-time=-1' >server.properties
mkdir -p config/ftbquests/quests/chapters
q=config/ftbquests/quests
case "$version" in
1.21.1)
  loader=21.1.240
  cp "$base"/mods/architectury-*.jar mods/
  cp "$here/Transition.java" .
  chunks=2101.1.25;;
26.1.2)
  loader=26.1.2.76
  unzip -p mods/ftb-library-neoforge-*.jar 'META-INF/jarjar/json5-java-*.jar' > json5.jar
  cp "$here/../repeat-26.1.2/data.json5" "$q/data.json5"
  chunks=26.1.2.11
  sed -e 's/member.getGameProfile());/new net.minecraft.server.players.NameAndId(member.getGameProfile()));/' \
      -e 's/ServerQuestFile.INSTANCE/ServerQuestFile.getInstance()/' -e 's/getGameProfile().getName()/getGameProfile().name()/' \
      -e 's/b.getGameProfile());/new net.minecraft.server.players.NameAndId(b.getGameProfile()));/' \
      -e 's@check(server.getPlayerList().load(p).isPresent(),"Missing player");@p.load(net.minecraft.world.level.storage.TagValueInput.create(net.minecraft.util.ProblemReporter.DISCARDING,server.registryAccess(),HandIns.playerSnapshot(server,p)));@' "$here/Transition.java" > Transition.java;;
*) exit 2;;
esac
cp "$HOME"/.gradle/caches/modules-2/files-2.1/dev.ftb.mods/ftb-chunks-neoforge/"$chunks"/*/ftb-chunks-neoforge-*.jar mods/
python3 -B "$here/chapters.py" "$version" "$q/chapters"
sha256sum mods/* Transition.java "$q"/chapters/* > inputs.sha256
if [[ -e "$q/data.json5" ]]; then sha256sum "$q/data.json5" >> inputs.sha256; fi
classpath=$(find -L libraries mods -name '*.jar' ! -path '*/net/minecraft/server/*' | paste -sd:)
if [[ $version == 1.21.1 ]]; then classpath=$(find -L libraries mods -name "*.jar" | paste -sd:); fi
javac -J-XX:ActiveProcessorCount=1 -J-XX:TieredStopAtLevel=1 -proc:none -cp "json5.jar:$classpath" -d classes *.java
jar --update --file mods/core.jar -C classes .
for i in 0 1 2 3; do
  timeout 320 java -Xmx1750m -XX:TieredStopAtLevel=1 -XX:ActiveProcessorCount=1 -Dparty.step=$i \
    @"libraries/net/neoforged/neoforge/$loader/unix_args.txt" nogui > "$i.log" 2>&1 || { tail -25 "$i.log"; exit 1; }
  grep "^TRANSITION_" "$i.log"
  grep -q "^TRANSITION_PASS step=$i" "$i.log"
  mkdir "save$i"
  cp -r world/{questweft,ftbquests,ftbteams} "save$i"
  if [[ -d world/players ]]; then cp -r world/players "save$i"; else cp -r world/playerdata "save$i"; fi
done
python3 -B "$here/audit.py" "$PWD"
