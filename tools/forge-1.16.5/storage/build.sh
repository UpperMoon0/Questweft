#!/usr/bin/env bash
# Assemble a disposable instrumented core without touching normal builds.
set -euo pipefail
fixture=$(realpath "$(dirname "$0")")
base=$(realpath "$fixture/../../..")
dest=${1:?new build directory}
shift
mkdir "$dest"
cp -r "$base"/forge-1.16.5/{build.gradle,settings.gradle,src} "$dest/"
cp "$fixture/StorageOrders.java" "$dest/src/main/java/dev/nstut/questweft/"
if [[ ${WEFT_RECOVERY:-0} == 1 ]]; then
    patch -d "$dest/src/main/java/dev/nstut/questweft" -p0 < "$fixture/recovery.diff"
fi
cat >> "$dest/build.gradle" <<'GRADLE'

repositories {
    maven { url = 'https://api.modrinth.com/maven'; content { includeGroup 'maven.modrinth' } }
    maven { url = 'https://modmaven.dev'; content { includeGroup 'appeng' } }
}
dependencies {
    compileOnly fg.deobf('appeng:appliedenergistics2:8.4.7') { transitive = false }
    compileOnly fg.deobf('maven.modrinth:refined-storage:ubJGKwUA') { transitive = false }
}
GRADLE
bash "$base/gradlew" -p "$dest" --max-workers=2 "$@" reobfJar
cp "$dest"/build/libs/questweft-forge-1.16.5-0.0.1.jar "$dest/disposable-only.jar"
sha256sum "$dest/disposable-only.jar"
