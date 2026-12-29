#!/usr/bin/env bash
# Assemble a disposable instrumented core without touching normal builds.
set -euo pipefail
fixture=$(realpath "$(dirname "$0")")
base=$(realpath "$fixture/../../..")
dest=${1:?new build directory}
shift
mkdir "$dest"
cp -r "$base"/forge-1.16.5/{build.gradle,settings.gradle,src} "$dest/"
cp "$fixture/FactoryLoad.java" "$dest/src/main/java/dev/nstut/questweft/"
if [[ -f "$fixture/../restarts/LiveFactory.java" ]]; then
    cp "$fixture/../restarts/LiveFactory.java" "$dest/src/main/java/dev/nstut/questweft/"
fi
cat >> "$dest/build.gradle" <<'GRADLE'

repositories {
    maven { url = 'https://modmaven.dev'; content { includeGroup 'mekanism' } }
}
dependencies {
    compileOnly fg.deobf('curse.maven:create-328085:3536025') { transitive = false }
    compileOnly fg.deobf('curse.maven:flywheel-486392:3459739') { transitive = false }
    compileOnly fg.deobf('mekanism:Mekanism:1.16.5-10.1.2.457') { transitive = false }
}
GRADLE
bash "$base/gradlew" -p "$dest" --max-workers=2 "$@" reobfJar
cp "$dest"/build/libs/questweft-forge-1.16.5-0.0.1.jar "$dest/disposable-only.jar"
sha256sum "$dest/disposable-only.jar"
