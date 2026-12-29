#!/usr/bin/env bash
# Install only into a stopped disposable copy, with the complete modpack already in mods/.
set -eu
fixture=$(realpath "$(dirname "$0")")
cd "${1:?supply the disposable server root}"
test -d world && test ! -e mods/weftload.jar || exit 1
grep -qx 'eula=true' eula.txt
grep -qx 'server-ip=127.0.0.1' server.properties
grep -qx 'online-mode=false' server.properties
build=$(mktemp -d)
mkdir -p "$build/META-INF"
classpath=$(find -L libraries mods -name '*.jar' -print | paste -sd:)
javac -proc:none -cp "$classpath" -d "$build" "$fixture/FactoryLoad.java"
cat > "$build/META-INF/neoforge.mods.toml" <<'TOML'
modLoader="javafml"
loaderVersion="[4,)"
license="MIT"
[[mods]]
modId="weftload"
version="0.0.1"
displayName="Disposable Questweft factory fixture"
TOML
jar --create --file mods/weftload.jar -C "$build" .
