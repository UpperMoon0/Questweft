#!/usr/bin/env bash
# Build an isolated, non-distributable acceptance mod after the normal module build.
set -euo pipefail
cd "$(dirname "$0")"
case "$1" in
    hand-in|diagnostics|repairs) module=../../forge-1.12.2 ;;
    factory) module=../../../Questweft-Mekanism/forge-1.12.2 ;;
    create) module=../../../Questweft-Create/forge-1.12.2 ;;
    storage) module=../../../Questweft-Refined-Storage/forge-1.12.2 ;;
    *) exit 2 ;;
esac
out=$(mktemp -d)
cp=$(sed -n 's/^Classpath: //p' "$module/build/reobfJar/log.txt" | paste -sd:)
cp="$cp:../../forge-1.12.2/build/classes/java/main:$module/build/classes/java/main"
if [[ "$1" == storage ]]; then
    cp="$cp:$(sed -n 's/^Classpath: //p' ../../../Questweft-AE2/forge-1.12.2/build/reobfJar/log.txt | paste -sd:)"
fi
if [[ "$1" == repairs ]]; then
    cp="$cp:editor-run/mods/*"
fi
mkdir "$out/classes"
"$JAVA_HOME/bin/javac" -proc:none -cp "$cp" -d "$out/classes" $(find "$1" -name '*.java')
"$JAVA_HOME/bin/jar" cf "$out/dev.jar" -C "$out/classes" .
"$JAVA_HOME/bin/java" -Xmx512m -cp "$cp" net.md_5.specialsource.SpecialSource --in-jar "$out/dev.jar" \
    --out-jar "$1.jar" --srg-in "$module/build/createMcpToSrg/output.tsrg" --live
