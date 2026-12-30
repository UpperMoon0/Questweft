#!/usr/bin/env bash
set -eu
seed=$(realpath "${1:?provide a frozen prepared server}")
work=${2:?provide fresh run directory}
case "${3:?provide workload}" in off) teams=0 ;; one) teams=1 ;; overlap) teams=2 ;; *) exit 2 ;; esac
test ! -e "$work"
cp -a "$seed" "$work"
cd "$work"
test ! -f mods/weftfixture.jar
grep -qx 'eula=true' eula.txt
grep -qx 'server-ip=127.0.0.1' server.properties
grep -qx 'online-mode=false' server.properties
touch disposable-load
timeout 480 java -Xms1024m -Xmx2600m -XX:ActiveProcessorCount=2 -XX:TieredStopAtLevel=1 \
    -XX:StartFlightRecording=filename=profile.jfr,settings=profile,dumponexit=true \
    -Dweft.teams="$teams" @libraries/net/neoforged/neoforge/21.1.240/unix_args.txt --port 25682 nogui > console.log 2>&1
grep -E '^WEFT_(TOTAL|LOAD_COMPLETE)' console.log
grep -q "^WEFT_LOAD_COMPLETE $teams" console.log
