#!/usr/bin/env bash
# The benchmark must be stopped. Use original retained trial directories and aggregate log.
set -euo pipefail
base=$(realpath "$1")
out=$(realpath -m "$2")
tools=$(dirname "$(realpath "$0")")
mkdir -p "$out" "$tools/.build"
export JAVA_TOOL_OPTIONS=-XX:ActiveProcessorCount=2
"$JAVA_HOME/bin/javac" -d "$tools/.build" "$tools/Correlate.java"
sed -E 's|^(Trial [0-2] in ).*/|\1|' "$base/measured.log" > "$out/measured.txt"
python3 "$tools/audit.py" "$out/measured.txt" > "$out/summary.csv"
python3 "$tools/disk.py" "$base" "$out/measured.txt" > "$out/teams.txt"
index=0
while read -r label n _ trial; do
    [[ $label = Trial && $trial =~ ^bench[0-2]\.[[:alnum:]]+$ ]] || continue
    ((index+=1))
    echo "Trial $index, teams=$n ($trial)"
    "$JAVA_HOME/bin/java" -Xmx400m -cp "$tools/.build" Correlate \
        "$base/$trial/bench.jfr" "$base/$trial/trial.log" "$tools/.build/ticks-$index.csv"
done < "$out/measured.txt" > "$out/jfr.txt"
test "$index" = 6
python3 "$tools/validate.py" "$tools/.build" "$out"
