#!/bin/bash
set -eu
here=$(cd "$(dirname "$0")" && pwd)
cd "$here/../.."
work=$(mktemp -d)
echo "$work"
cp -r gradle gradlew gradle.properties settings.gradle "$work/"
module=neoforge-1.21.1
mkdir "$work/$module"
cp -r "$module/src" "$module/build.gradle" "$work/$module/"
cp "$here"/Loopback*.java "$work/$module/src/multiplayer/java/dev/nstut/questweft/"
src="$work/$module/src"
dest="$src/multiplayer/java/dev/nstut/questweft"
sed 's/created::add/task -> { created.add(task); LoopbackClient.submit(chapter, metric, task); }/' \
    "$src/editorTest/java/dev/nstut/questweft/EditorInteraction.java" > "$dest/EditorInteraction.java"
cp "$here"/EditorTargets.java "$dest/"
cd "$work"
./gradlew --max-workers=1 -PmultiplayerTest :neoforge-1.21.1:runClient :neoforge-1.21.1:runGameTestServer "$@"
