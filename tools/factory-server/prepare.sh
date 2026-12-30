#!/usr/bin/env bash
# Install only into an unstarted disposable copy, with the complete modpack already in mods/.
set -eu
fixture=$(realpath "$(dirname "$0")")
cd "${1:?supply the disposable server root}"
test ! -e world && test ! -e mods/weftfixture.jar || exit 1
grep -qx 'eula=true' eula.txt
grep -qx 'server-ip=127.0.0.1' server.properties
grep -qx 'online-mode=false' server.properties
build=$(mktemp -d)
mkdir -p "$build/META-INF"
classpath=$(find libraries mods -name '*.jar' -print | paste -sd:)
javac -proc:none -cp "$classpath" -d "$build" "$fixture/LiveFactory.java" "$fixture/StorageOrders.java"
cat > "$build/META-INF/neoforge.mods.toml" <<'TOML'
modLoader="javafml"
loaderVersion="[4,)"
license="MIT"
[[mods]]
modId="weftfixture"
version="0.0.1"
displayName="Disposable Questweft factory fixture"
TOML
jar --create --file mods/weftfixture.jar -C "$build" .
pack=world/datapacks/weftfixture
mkdir -p "$pack/data/questweft/function"
echo '{"pack":{"pack_format":48,"description":"Factory checkpoints"}}' > "$pack/pack.mcmeta"
for stage in before resume finish; do
    echo "weftfixture_$stage" > "$pack/data/questweft/function/$stage.mcfunction"
done
