#!/usr/bin/env bash
# Uses only fresh offline worlds. Run after any other JVM workloads finish.
set -euo pipefail
flat=$(realpath "$(dirname "$0")/../flat.py")
server=$(realpath "${1:?Forge template with all dependencies and adapters, no core}")
core=$(realpath "${2:?instrumented core created by build.sh}")
out=$(realpath -m "${3:?new directory}")
grep -q '^eula=true' "$server/eula.txt"
unzip -p "$core" dev/nstut/questweft/FactoryLoad.class > /dev/null
mkdir "$out"
mkdir "$out/seed"
cd "$out/seed"
python3 -B "$flat" world
cp "$server"/{eula.txt,forge-1.16.5-36.2.42.jar,minecraft_server.1.16.5.jar} .
ln -s "$server/libraries" libraries
cp -r "$server/mods" .
cp "$core" mods/disposable-only.jar
touch disposable-load
printf '%s\n' 'server-ip=127.0.0.1' 'server-port=25685' 'online-mode=false' 'view-distance=3' \
    'level-type=default' 'generate-structures=false' 'level-seed=1048576' 'spawn-protection=0' \
    'allow-nether=false' 'enable-rcon=false' 'enable-query=false' > server.properties
run() {
    timeout -k 20 240 java -Xmx2304m -XX:ActiveProcessorCount=2 -XX:TieredStopAtLevel=1 \
        -XX:StartFlightRecording=settings=profile,filename=profile.jfr,dumponexit=true \
        -Dweft.teams="$1" -jar forge-1.16.5-36.2.42.jar nogui >console.log 2>&1
    grep WEFT_ console.log
    test -s profile.jfr
}
run 3
grep -q WEFT_SEED_READY console.log
for name in off-1 one-1 overlap-1 overlap-2 one-2 off-2; do
    case "$name" in off*) count=0;; one*) count=1;; overlap*) count=2;; esac
    echo "$name"
    cp -a "$out/seed" "$out/$name"
    cd "$out/$name"
    mv profile.jfr seed.jfr
    run "$count"
    grep -q "WEFT_LOAD_COMPLETE $count" console.log
done
