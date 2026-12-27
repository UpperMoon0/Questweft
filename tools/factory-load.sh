#!/bin/sh
set -eu
cd "$(dirname "$0")/.."
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
for source in *forge-*/src/main/java/dev/nstut/questweft/Window.java; do
    cmp neoforge-1.21.1/src/main/java/dev/nstut/questweft/Window.java "$source"
done
javac -d "$tmp" neoforge-1.21.1/src/main/java/dev/nstut/questweft/Window.java tools/FactoryLoad.java
java -Xmx64m -cp "$tmp" dev.nstut.questweft.FactoryLoad
