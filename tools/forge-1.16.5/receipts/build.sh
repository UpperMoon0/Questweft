#!/usr/bin/env bash
# Build a separate, non-distributable reobfuscated core with the crash fixture.
set -euo pipefail
fixture=$(realpath "$(dirname "$0")")
base=$(realpath "$fixture/../../..")
dest=${1:?provide a fresh temporary directory}
shift
mkdir "$dest"
cp -r "$base"/forge-1.16.5/{build.gradle,settings.gradle,src} "$dest/"
cp "$fixture/HandInServer.java" "$dest/src/main/java/dev/nstut/questweft/"
bash "$base/gradlew" -p "$dest" --max-workers=2 "$@" reobfJar
cp "$dest"/build/libs/questweft-forge-1.16.5-0.0.1.jar "$dest/disposable-only.jar"
sha256sum "$dest/disposable-only.jar"
