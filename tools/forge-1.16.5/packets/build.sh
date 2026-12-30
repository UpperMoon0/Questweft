#!/usr/bin/env bash
set -euo pipefail
fixture=$(realpath "$(dirname "$0")")
base=$(realpath "$fixture/../../..")
dest=$(realpath -m "${1:?new isolated copy}")
shift
mkdir "$dest"
cp -r "$base"/forge-1.16.5/{build.gradle,settings.gradle,src} "$dest/"
# Keep the copied project self-contained, including the shared release configuration.
if grep -Fq '../gradle/release.gradle' "$dest/build.gradle"; then
    mkdir "$dest/gradle"
    cp "$base/gradle/release.gradle" "$dest/gradle/"
    cp "$base/LICENSE" "$dest/"
    sed -i -e 's|\.\./gradle/release\.gradle|gradle/release.gradle|g' -e 's|\.\./LICENSE|LICENSE|g' "$dest/build.gradle"
fi
cp "$fixture"/Packet*.java "$dest/src/main/java/dev/nstut/questweft/"
mkdir "$dest/mapped"
cp "${MAPPED_MODS:-$base/forge-1.16.5/build/run-client/mods}"/*.jar "$dest/mapped/"
cat >> "$dest/build.gradle" <<'GRADLE'
dependencies { compileOnly fileTree(dir: 'mapped', include: ['*.jar']) }
tasks.matching { it.name == 'runClient' }.configureEach {
    doFirst {
        def run = runConfig.get()
        def gen = net.minecraftforge.gradle.common.util.runs.RunConfigGenerator
        def tokens = gen.configureTokensLazy(project, run, gen.mapModClassesToGradle(project, run),
                minecraftArtifacts, runtimeClasspathArtifacts)
        def argsCopy = gen.getArgsStream(run, tokens, false).toArray().toList()
        ['--accessToken','--username','--uuid'].each { opt ->
            int idx = argsCopy.indexOf(opt)
            if (idx >= 0) {
                argsCopy.remove(idx+1)
                argsCopy.remove(idx)
            }
        }
        def vars = [:]
        run.environment.each { k,v ->
            if (k in ['target','FORGE_GROUP','nativesDirectory','assetIndex','assetDirectory','MOD_CLASSES','MCP_MAPPINGS','MOD_DEV','FORGE_SPEC','MC_VERSION','MCP_VERSION','FORGE_VERSION'])
                vars[k] = run.replace(tokens,v)
        }
        def vm = []
        run.properties.each { k,v ->
            if (k ==~ /(forge.*|fml.*|java.library.path|mixin.*|legacyClassPath|log4j.*|file.encoding|org.lwjgl.*)/)
                vm.add("-D" + k + "=" + run.replace(tokens,v))
        }
        def launch = [args: argsCopy, env: vars, cp: project.sourceSets.main.runtimeClasspath.asPath,
                      main: mainClass.get(), vm: vm]
        project.file('client.json').text = groovy.json.JsonOutput.toJson(launch)
        throw new org.gradle.api.tasks.StopExecutionException()
    }
}
GRADLE
bash "$base/gradlew" -p "$dest" --max-workers=2 "$@" reobfJar runClient -x downloadAssets
test -s "$dest/client.json"
cp "$dest"/build/libs/questweft-forge-1.16.5-0.0.1.jar "$dest/disposable-only.jar"
