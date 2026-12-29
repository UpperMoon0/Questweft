#!/bin/bash
set -euo pipefail
here=$(realpath "$(dirname "$0")")
base=$(realpath "$here/../../..")
dest=$(realpath -m "${1:?new temporary directory}")
shift
mkdir "$dest"
cp -r "$base"/forge-1.16.5/{build.gradle,settings.gradle,src} "$dest/"
cp "$here/SaveProbe.java" "$dest/src/main/java/dev/nstut/questweft/"
bash "$base/gradlew" -p "$dest" --max-workers=2 "$@" test reobfJar
