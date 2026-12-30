#!/bin/bash
set -euo pipefail
here=$(cd "$(dirname "$0")" && pwd)
base=$(realpath "$1")
core=$(realpath "$2")
version=$3
python3 -B "$here/audit.py" "$base"
grep -qx eula=true "$base/eula.txt"
grep -qx server-ip=127.0.0.1 "$base/server.properties"
grep -qx online-mode=false "$base/server.properties"
mkdir "$4"
cd "$4"
cp "$base"/{eula.txt,server.properties,Recovery.java} .
ln -s "$(realpath "$base/libraries")" libraries
mkdir mods classes backup
cp "$base"/mods/ftb-*.jar mods/
cp "$core" mods/core.jar
case "$version" in
1.21.1)
  loader=21.1.240
  cp "$base"/mods/architectury-*.jar mods/
  cp "$here/Rollback.java" .
  region=world/region
  classpath=$(find -L libraries mods -name '*.jar' | paste -sd:);;
26.1.2)
  loader=26.1.2.76
  sed 's/ServerQuestFile.INSTANCE/ServerQuestFile.getInstance()/' "$here/Rollback.java" > Rollback.java
  region=world/dimensions/minecraft/overworld/region
  classpath=$(find -L libraries mods -name '*.jar' ! -path '*/net/minecraft/server/*' | paste -sd:);;
*) exit 2;;
esac
sha256sum mods/* Recovery.java Rollback.java > inputs.sha256
javac -J-XX:ActiveProcessorCount=1 -J-XX:TieredStopAtLevel=1 -proc:none -cp "$classpath" -d classes *.java
jar --update --file mods/core.jar -C classes .
# Offline source and complete cold backup stay untouched. Rename each branch out of the way.
manifest() {
  (cd "$1" && find config world provider.log -type f -print0 | sort -z | xargs -0 sha256sum)
}
manifest "$base" > backup.sha256
cp -a "$base"/{config,world,provider.log} backup/
manifest backup | diff -u backup.sha256 -
for step in diverge restore; do
  cp -a backup/{config,world,provider.log} .
  manifest . | diff -u backup.sha256 -
  echo "BEFORE $step complete cold copy matched $(wc -l <backup.sha256) files"
  timeout 360 java -Xmx1750m -XX:TieredStopAtLevel=1 -XX:ActiveProcessorCount=1 "-Drollback.action=$step" \
    @"libraries/net/neoforged/neoforge/$loader/unix_args.txt" nogui > "$step.log" 2>&1 || { tail -22 "$step.log"; exit 1; }
  grep "^ROLLBACK_PASS $step " "$step.log"
  mkdir "$step"
  cp -a world/{questweft,ftbquests} "$region/r.0.0.mca" "$step/"
  mv config world provider.log "$step/"
done
manifest "$base" | diff -u backup.sha256 -
manifest backup | diff -u backup.sha256 -
python3 -B "$here/rollback_audit.py" "$PWD"
