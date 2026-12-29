#!/bin/bash
set -eu
here=$(cd "$(dirname "$0")" && pwd)
root=$(cd "$here/../../.." && pwd)
cd "$root/forge-1.16.5"
mkdir -p build
destination=$(mktemp -d "$PWD/build/diagnostics.XXXXXXXX")
echo "DIAG_PROFILE=$destination"
mkdir -p "$destination"/{src/editorTest/java/dev/nstut/questweft,build/run-client/mods}
cp build.gradle settings.gradle "$destination/"
cp -r src/main "$destination/src/"
cp "$here/LiveDiagnostics.java" "$destination/src/editorTest/java/dev/nstut/questweft/"
cp "${QUESTWEFT_DIAG_MODS:-build/run-client/mods}"/*.jar "$destination/build/run-client/mods/"
# OfflinePlayer:Dev, the default userdev login. Never use a paid account.
uuid=$(python3 -c 'import hashlib,uuid;print(uuid.UUID(bytes=hashlib.md5(b"OfflinePlayer:Dev").digest(),version=3))')
sed -i "s/client {}/client { args '--uuid', '$uuid'; jvmArgs '-XX:ActiveProcessorCount=2', '-XX:TieredStopAtLevel=1', '-Xmx2304m' }/" "$destination/build.gradle"
printf '%s\n' 'renderDistance:3' 'guiScale:2' 'pauseOnLostFocus:false' 'maxFps:45' > "$destination/build/run-client/options.txt"
bash ../gradlew -p "$destination" --max-workers=2 -PeditorTest runClient "$@"
