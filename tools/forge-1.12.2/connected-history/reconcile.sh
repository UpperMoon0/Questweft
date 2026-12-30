#!/usr/bin/env bash
set -euo pipefail
cd "$1"
test -f history && test -f stop && test ! -e operator.log
grep -q 'Stopping server' server.log
grep -q 'HISTORY_PASS owner' WeftA.log
grep -q 'HISTORY_PASS rival' WeftB.log
export JAVA_TOOL_OPTIONS="-XX:ActiveProcessorCount=1 -XX:TieredStopAtLevel=1"
# Synthetic, deliberately unpaid row 20 was the first page cursor.
cursor=71120000-0000-4000-8000-000000000014
(
    for n in $(seq 1 570); do
        if grep -q 'Prepared hand-in index' operator.log && grep -q 'Done (' operator.log; then
            echo 'questweft receipts'
            echo "questweft receipts $cursor void"
            echo "questweft receipts $cursor"
            sleep 2
            break
        fi
        sleep 1
    done
    echo stop
) | timeout 600 "$JAVA_HOME/bin/java" -Xmx1g -jar forge-*.jar nogui > operator.log 2>&1
grep -E 'Prepared hand-in|open hand-in receipts|Next page|Recorded|No open receipt' operator.log
grep -q '44 blocking receipts' operator.log
grep -q '44 open hand-in receipts' operator.log
! grep -q "Recorded $cursor as VOID" operator.log
grep -q "No open receipt" operator.log
