#!/bin/bash
set -eu
fixture=$(realpath "$(dirname "$0")")
cd "${1:?new disposable server copy}"
grep -qx 'server-ip=127.0.0.1' server.properties
grep -qx 'online-mode=false' server.properties
grep -qx 'eula=true' eula.txt
test -d world
build=$(mktemp -d)
cp=$(find -L libraries/net/neoforged/minecraft-server-patched libraries mods -name '*.jar' -print | paste -sd:)
unzip -p mods/ftb-library-*.jar META-INF/jarjar/json5-java-3.0.0.jar > "$build/json.jar"
cp="$cp:$build/json.jar"
javac -proc:none -cp "$cp" -d "$build" "$fixture/../packet-load-26.1.2/PacketMeter.java" "$fixture/Factory.java"
jar --update --file mods/questweft-neoforge-26.1.2-0.0.1.jar -C "$build" dev
