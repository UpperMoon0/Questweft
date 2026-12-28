#!/bin/sh
set -eu
cd "$(dirname "$0")/.."
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
for source in *forge-*/src/main/java/dev/nstut/questweft/Window.java; do
    cmp neoforge-1.21.1/src/main/java/dev/nstut/questweft/Window.java "$source"
    cmp neoforge-1.21.1/src/main/java/dev/nstut/questweft/Quantity.java "$(dirname "$source")/Quantity.java"
    cmp neoforge-1.21.1/src/main/java/dev/nstut/questweft/WindowStore.java "$(dirname "$source")/WindowStore.java"
done
javac -d "$tmp" neoforge-1.21.1/src/main/java/dev/nstut/questweft/Window.java neoforge-1.21.1/src/main/java/dev/nstut/questweft/WindowStore.java neoforge-1.21.1/src/main/java/dev/nstut/questweft/Quantity.java tools/FactoryLoad.java tools/PersistenceLoad.java
java -Xmx64m -cp "$tmp" dev.nstut.questweft.FactoryLoad
java "-Xmx${QUESTWEFT_HEAP:-64m}" -Dquestweft.ticks="${1:-3600}" -cp "$tmp" dev.nstut.questweft.PersistenceLoad
