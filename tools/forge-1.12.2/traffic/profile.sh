#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/../../.."
tmp=$(mktemp -d)
python3 tools/forge-1.12.2/traffic/profile.py "$tmp" "$@"
export JAVA_TOOL_OPTIONS=-XX:ActiveProcessorCount=1
"$JAVA_HOME/bin/java" -version
src=forge-1.12.2/src/main/java/dev/nstut/questweft
sha256sum "$src"/{Window,WindowStore,Quantity}.java tools/{PersistenceLoad,FactoryLoad}.java
"$JAVA_HOME/bin/javac" -d "$tmp" "$src"/{Window,WindowStore,Quantity}.java tools/FactoryLoad.java "$tmp/PersistenceLoad.java"
"$JAVA_HOME/bin/java" -Xmx64m -cp "$tmp" dev.nstut.questweft.FactoryLoad
"$JAVA_HOME/bin/java" -XX:+UseSerialGC -Xmx512m -Dquestweft.ticks=72000 -cp "$tmp" dev.nstut.questweft.PersistenceLoad
