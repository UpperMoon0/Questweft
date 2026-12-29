#!/usr/bin/env bash
# Only operate on a fresh copy of the failed disposable shared fixture.
set -euo pipefail
fixture=$(realpath "$(dirname "$0")")
source_run=$(realpath "${1:?post-cancellation crash fixture}")
work=$(realpath -m "${2:?new directory}")
shift 2
test -f "$source_run/disposable-storage"
grep -q '^eula=true' "$source_run/eula.txt"
grep -q 'WEFT_IDLE availableLogs=7' "$source_run/resume.log"
grep -q 'Upstream orders absent' "$source_run/resume.log"
grep -q '^online-mode=false' "$source_run/server.properties"
grep -qx 'server-ip=127.0.0.1' "$source_run/server.properties"
mkdir "$work"
WEFT_RECOVERY=1 bash "$fixture/build.sh" "$work/build" "$@"
mkdir "$work/server"
cd "$work/server"
cp -r "$source_run"/{eula.txt,disposable-storage,config,forge-1.16.5-36.2.42.jar,minecraft_server.1.16.5.jar,world,mods} .
ln -s "$source_run/libraries" libraries
sed 's/^server-port=.*/server-port=25694/' "$source_run/server.properties" > server.properties
cp "$work/build/disposable-only.jar" mods/
sha256sum mods/*.jar world/region/r.3.3.mca > hashes.txt
timeout -k 20 240 "$JAVA8/bin/java" -Xmx2100m -XX:ActiveProcessorCount=2 -XX:TieredStopAtLevel=1 \
    -Dweft.storage=both -Dweft.keepTicket=true -Dweft.phase=resume -jar forge-1.16.5-36.2.42.jar nogui > recover.log 2>&1
grep -q 'WEFT_STORAGE finish' recover.log
grep -E 'WEFT_(STORAGE|RECOVERY|RETRY)' recover.log
