#!/usr/bin/env bash
# Development mappings only. Build the Forge module and prepareRunGameTestServer first.
set -euo pipefail
cd "$(dirname "$0")/../../.."
src=tools/forge-1.20.1/workshop
base=forge-1.20.1/build
dest=$(mktemp -d "$base/workshop.XXXXXXXX")
cp="$base/libs/questweft-forge-1.20.1-0.0.1.jar:$(paste -sd: "$base/classpath/runGameTestServer_minecraftClasspath.txt")"
mkdir -p "$dest/META-INF" "$dest/assets/weftworkshop/lang"
echo '{"pack":{"pack_format":15,"description":"Workshop on Forge 1.20.1"}}' > "$dest/pack.mcmeta"
cp "$src/mods.toml" "$dest/META-INF/"
cp "$src/en_us.json" "$dest/assets/weftworkshop/lang/"
javac --release 17 -proc:none -cp "$cp" -d "$dest" "$src/Workshop.java"
jar cf "$dest.jar" -C "$dest" .
echo "$dest.jar"
