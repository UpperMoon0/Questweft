#!/usr/bin/env bash
set -euo pipefail
work=$(realpath "$1")
cd "$(dirname "$0")/.."
module=${MODULE:-../../forge-1.12.2}
mkdir -p "$work/classes" "$work/mods"
cp=$(sed -n 's/^Classpath: //p' "$module/build/reobfJar/log.txt" | paste -sd:)
cp="$cp:$module/build/classes/java/main"
"$JAVA_HOME/bin/javac" -proc:none -cp "$cp" -d "$work/classes" traffic/repeat/RepeatServer.java receipts/ReceiptBench.java
"$JAVA_HOME/bin/jar" cf "$work/dev.jar" -C "$work/classes" .
"$JAVA_HOME/bin/java" -Xmx512m -cp "$cp" net.md_5.specialsource.SpecialSource --in-jar "$work/dev.jar" --out-jar "$work/mods/repeat.jar" --srg-in "$module/build/createMcpToSrg/output.tsrg" --live
