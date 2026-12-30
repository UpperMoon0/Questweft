#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
mkdir -p .build/classes
cp=../../../forge-1.12.2/build/classes/java/main
for mod in AE2 Refined-Storage Mekanism Create; do
    module=../../../../Questweft-$mod/forge-1.12.2
    cp="$cp:$(sed -n 's/^Classpath: //p' "$module/build/reobfJar/log.txt" | paste -sd:)"
done
"$JAVA_HOME/bin/javac" -proc:none -cp "$cp" -d .build/classes PackBench.java
"$JAVA_HOME/bin/jar" cf .build/dev.jar -C .build/classes .
"$JAVA_HOME/bin/java" -Xmx512m -cp "$cp" net.md_5.specialsource.SpecialSource \
    --in-jar .build/dev.jar --out-jar .build/packbench.jar \
    --srg-in "$module/build/createMcpToSrg/output.tsrg" --live
