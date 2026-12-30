#!/usr/bin/env bash
set -euo pipefail
base=$(realpath "$1")
cd "$(dirname "$0")/.."
core=$(realpath "${MODULE:-../../forge-1.12.2}"/build/libs/questweft-forge-1.12.2-0.0.1.jar)
export JAVA_TOOL_OPTIONS="-XX:ActiveProcessorCount=2 -XX:TieredStopAtLevel=1"
for size in 10000 100000; do
    (
        cd "$base/$size"
        test -f benchmark && test ! -f startup.log
        test "$(ls -U world/questweft/hand-ins | wc -l)" -eq $((size * 2))
        cp "$core" mods/
        sha256sum mods/questweft-forge*.jar
        timeout 300 "$JAVA_HOME/bin/java" -Xmx1g -Dprobe="${PROBE:-false}" -jar forge-*.jar nogui >startup.log 2>&1
        grep -E 'Prepared hand-in|BENCH_' startup.log
        grep -Eq 'Prepared hand-in index in [0-9]+ ns, 0 blocking receipts' startup.log
        grep -q 'BENCH_PASS' startup.log
    )
done
