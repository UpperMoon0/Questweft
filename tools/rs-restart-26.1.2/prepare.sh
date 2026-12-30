#!/bin/bash
set -eu
here=$(realpath "$(dirname "$0")")
src=$(realpath "$1")
root=$(mktemp -d)
echo "$root"
cd "$root"
test ! -e "$src/world"
grep -qx 'eula=true' "$src/eula.txt"
grep -qx 'server-ip=127.0.0.1' "$src/server.properties"
grep -qx 'online-mode=false' "$src/server.properties"
ln -s "$src/libraries" libraries
cp -r "$src/mods" "$src/eula.txt" .
sed -e 's/^server-port=.*/server-port=25702/' -e '/^pause-when-empty-seconds=/d' "$src/server.properties" > server.properties
echo 'pause-when-empty-seconds=-1' >> server.properties
mkdir -p build/META-INF
classpath=$(find -L libraries mods -name '*.jar' ! -path '*/net/minecraft/server/*' -print | paste -sd:)
unzip -p mods/ftb-library*.jar META-INF/jarjar/json5-java-3.0.0.jar > json5.jar
javac -proc:none -cp "$classpath:json5.jar" -d build "$here/Restart.java"
cat > build/META-INF/neoforge.mods.toml <<'TOML'
modLoader="javafml"
loaderVersion="[4,)"
license="MIT"
[[mods]]
modId="weftrestart"
version="0.0.1"
displayName="Disposable RS restart fixture"
TOML
jar --create --file mods/weftrestart.jar -C build .
