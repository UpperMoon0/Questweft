#!/bin/bash
set -eu
cd "$(dirname "$0")"
root=$(mktemp -d)
echo "$root"
src=../../neoforge-26.1.2
cp -r "$src"/{gradle,gradlew,gradle.properties,settings.gradle,build.gradle} "$root"
mkdir "$root/src"
cp -r "$src/src/main" "$root/src/"
cp Load.java "$root/src/main/java/dev/nstut/questweft/"
cat profile.gradle >> "$root/build.gradle"
cd "$root"
./gradlew --max-workers=1 runGameTestServer runClient "$@"
