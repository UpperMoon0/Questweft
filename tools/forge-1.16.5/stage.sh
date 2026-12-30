#!/usr/bin/env bash
# Copy only the project being tested. Never modify the release project or a fixture's parent.
set -euo pipefail
base=$(realpath "$(dirname "$0")/../..")
dest=${1:?new fixture directory}
mkdir "$dest"
cp -r "$base"/forge-1.16.5/{build.gradle,settings.gradle,src} "$dest/"
mkdir "$dest/gradle"
cp "$base/gradle/release.gradle" "$dest/gradle/"
cp "$base/LICENSE" "$dest/"
sed -i -e 's|\.\./gradle/release\.gradle|gradle/release.gradle|g' \
       -e 's|\.\./LICENSE|LICENSE|g' "$dest/build.gradle"
