#!/bin/bash
set -eu
here=$(cd "$(dirname "$0")" && pwd)
export WEFT_PACK="$(realpath "${1:?directory of adapter and upstream jars}")"
shift
cd "$here/../.."
work=$(mktemp -d)
echo "$work"
cp -r gradle gradlew gradle.properties settings.gradle "$work/"
module=neoforge-1.21.1
mkdir "$work/$module"
cp -r "$module/src" "$module/build.gradle" "$work/$module/"
cp "$here"/*.java "$work/$module/src/multiplayer/java/dev/nstut/questweft/"
echo 'dependencies { compileOnly fileTree(dir: System.getenv("WEFT_PACK"), include: ["*.jar"]) }' >> "$work/$module/build.gradle"
cd "$work"
./gradlew --max-workers=1 -PmultiplayerTest :neoforge-1.21.1:runClient :neoforge-1.21.1:runGameTestServer "$@"
