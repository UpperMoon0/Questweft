#!/usr/bin/env bash
set -euo pipefail
root=$(realpath "$1")
cd "$(dirname "$0")/.."
n=$(grep 'tickNs=' "$root/server.log" | cut -d= -f2 | python3 -c 'import sys,json;print(len(json.load(sys.stdin)))')
sed -E "s/game\[195\]/game[game.length - 5]/g;s/game\[189\]/game[game.length * 95 \/ 100]/g;s/game\[197\]/game[game.length * 99 \/ 100]/g;s/game\[199\]/game[game.length - 1]/g;s/\\b200\\b/$n/g" packbench/Correlate.java > "$root/Correlate.java"
javac -d "$root" "$root/Correlate.java"
java -Xmx600m -cp "$root" Correlate "$root/bench.jfr" "$root/server.log" "$root/ticks.csv"
