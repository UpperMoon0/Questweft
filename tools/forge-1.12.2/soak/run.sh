#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
T=$PWD
export PATH="$T/xvfb/usr/bin:$PATH"
command -v Xvfb >/dev/null
base=${BASE:?set BASE to installed combined server}
core=${CORE:?set CORE to core module}
work=$(mktemp -d "$T/diag-run.soak.XXXXXX")
echo "$work"
cp -a "$base"/{mods,server.properties,eula.txt,forge-*.jar,minecraft_server*.jar} "$work/"
ln -s "$T/disposable/libraries" "$work/libraries"
cp -a "${SEED:?set SEED to stopped storage world}"/{config,world} "$work/"
sed -i 's/^server-port=.*/server-port=25786/' "$work/server.properties"
cp "$core"/build/libs/*-0.0.1.jar "$work/mods/"
python3 soak/prepare.py "$work"
cp="$core/build/classes/java/main"
for mod in AE2 Refined-Storage Mekanism Create; do
    module="$INSTALLED/Questweft-$mod/forge-1.12.2"
    cp="$cp:$(sed -n 's/^Classpath: //p' "$module/build/reobfJar/log.txt" | paste -sd:)"
done
mkdir "$work/classes"
sed 's/serverSideOnly = true/serverSideOnly = true, acceptableRemoteVersions = "*"/' storage/StorageFixture.java > "$work/StorageFixture.java"
cp storage/AEOrder.java "$work/"
mkdir "$work/storageclasses"
javac -proc:none -cp "$cp" -d "$work/storageclasses" "$work"/{StorageFixture,AEOrder}.java
jar cf "$work/storage-dev.jar" -C "$work/storageclasses" .
java -Xmx512m -cp "$cp" net.md_5.specialsource.SpecialSource --in-jar "$work/storage-dev.jar" --out-jar "$work/mods/storage.jar" --srg-in "$core/build/createMcpToSrg/output.tsrg" --live
javac -proc:none -cp "$cp" -d "$work/classes" "$work/PackBench.java"
jar cf "$work/dev.jar" -C "$work/classes" .
java -Xmx512m -cp "$cp" net.md_5.specialsource.SpecialSource --in-jar "$work/dev.jar" --out-jar "$work/mods/packbench.jar" --srg-in "$core/build/createMcpToSrg/output.tsrg" --live
export JAVA_TOOL_OPTIONS="-XX:ActiveProcessorCount=1 -XX:TieredStopAtLevel=1"
export LIBGL_ALWAYS_SOFTWARE=1 ALSOFT_DRIVERS=null LP_NUM_THREADS=1
grep -Fxq 'server-ip=127.0.0.1' "$work/server.properties"
grep -Fxq 'online-mode=false' "$work/server.properties"
grep -Fxq 'eula=true' "$work/eula.txt"
touch "$work/disposable-diagnostics"
app="$work/WeftA"
mkdir -p "$app/forge-1.12.2/build" "$app/tools/forge-1.12.2/editor-run"
cp -a ../../{LICENSE,gradle.properties,gradle} "$app/"
cp -a "$core"/{src,gradle,gradlew,gradle.properties,build.gradle,settings.gradle} "$app/forge-1.12.2/"
cp -a ../../forge-1.12.2/build/{fg_cache,downloadMCMeta} "$app/forge-1.12.2/build/"
cp -a editor "$app/tools/forge-1.12.2/"
run="$app/tools/forge-1.12.2/editor-run"
cp -a editor-run/{config,mods,options.txt} "$run/"
for mod in Create Mekanism AE2 Refined-Storage; do
    lib="${INSTALLED:?set INSTALLED to parent of four built adapter checkouts}/Questweft-$mod/forge-1.12.2/build"
    cp "$lib"/libs/*-0.0.1.jar "$work/mods/"
    jar cf "$run/mods/editor-$mod.jar" -C "$lib/classes/java/main" . -C "$lib/resources/main" .
done
cp ~/.gradle/caches/forge_gradle/deobf_dependencies/curse/maven/ftb-utilities-237102/*/*.jar "$run/mods/"
sed -i 's/enabled=true/enabled=false/' "$run/config/splash.properties"
sed -i 's/^maxFps:.*/maxFps:15/;s/^renderDistance:.*/renderDistance:3/;s/^mipmapLevels:.*/mipmapLevels:0/' "$run/options.txt"
client="$app/forge-1.12.2/src/editorTest/java/dev/nstut/questweft/DiagnosticClient.java"
sed -i 's/25585/25786/; /if (++ticks > 1300)/,$d' "$client"
cat >> "$client" <<'JAVA'
        if (new File(root,"disconnect").exists() || new File(root,"abort").exists()) {
            root=null;
            mc.shutdown();
        } else if (mc.player!=null && ++ticks%600==0) {
            ClientQuestFile file=ClientQuestFile.INSTANCE;
            System.out.println("SOAK_CLIENT "+mc.player.getName()+" ticks="+ticks+" progress="+file.self.getTaskData(file.getTask(0x761003)).progress);
        }
    }
}
JAVA
cp -a "$app" "$work/WeftB"
Xvfb :121 -screen 0 1280x800x24 -nolisten tcp > "$work/displayA.log" 2>&1 & xa=$!
Xvfb :122 -screen 0 1280x800x24 -nolisten tcp > "$work/displayB.log" 2>&1 & xb=$!
trap 'touch "$work/abort"; kill "$xa" "$xb" 2>/dev/null || true' EXIT
profile=()
if [[ ${PROFILE:-0} == 1 ]]; then
    profile=(-Dweft.profile=true -XX:StartFlightRecording=settings=profile,filename=bench.jfr,dumponexit=true)
fi
(cd "$work" && exec timeout 1600 java -XX:ActiveProcessorCount=2 -Xmx1400m "${profile[@]}" -Dsamples="${SAMPLES:-7200}" -Dweft.bench=2 -jar forge-*.jar nogui > server.log 2>&1) & pid=$!
client() {
    cd "$work/$1/forge-1.12.2"
    DISPLAY="$2" timeout 1620 bash gradlew --offline --no-daemon --max-workers=1 -PfullEditor -PeditorTest -PdiagnosticRoot="$work" -Pobserver="$1" runClient -x downloadAssets -x downloadMCMeta > "$work/$1.log" 2>&1
}
client WeftA :121 & a=$!
sleep 10
client WeftB :122 & b=$!
wait "$pid"
test -e "$work/complete"
wait "$a"
wait "$b"
grep -E 'SOAK|PACKBENCH PASS' "$work/server.log"
