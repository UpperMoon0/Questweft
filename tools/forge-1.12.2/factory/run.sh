#!/usr/bin/env bash
# Run from a prepared, disposable server directory. Retain all runs and logs.
set -euo pipefail
base=$PWD
test -f "$base/forge-1.12.2-14.23.5.2864.jar"
grep -q '^eula=true' eula.txt
grep -q '^online-mode=false' server.properties
grep -q '^server-ip=127.0.0.1' server.properties
export JAVA_TOOL_OPTIONS=-XX:ActiveProcessorCount=2
new_copy() {
    dest=$(mktemp -d "$base/$1.XXXXXX")
    cp eula.txt server.properties "$dest"
    ln -s "$base"/{libraries,mods,forge-1.12.2-14.23.5.2864.jar,minecraft_server.1.12.2.jar} "$dest/"
    if [[ -n "${2:-}" ]]; then cp -a "$2"/{config,world} "$dest/"; fi
    echo "$dest"
}
run() (
    cd "$1"
    echo "Starting $2 in $PWD"
    result=0
    timeout 130 "$JAVA_HOME/bin/java" -Xms512m -Xmx1300m -Dweft.factory="$2" -jar forge-1.12.2-14.23.5.2864.jar nogui > "$2.log" 2>&1 || result=$?
    grep 'FACTORY ' "$2.log" || { tail -40 "$2.log"; exit 1; }
    if [[ "$2" = force ]]; then test "$result" = 72; else test "$result" = 0; fi
    case "$2" in
        seed|clean|force) grep -q "FACTORY $2 saveNs=" "$2.log" ;;
        *) grep -q "FACTORY PASS $2" "$2.log" ;;
    esac
)
if [[ -z "${SEED:-}" ]]; then SEED=$(new_copy seed); run "$SEED" seed; fi
for mode in "${@:-baseline clean force}"; do
    for workload in $mode; do
        trial=$(new_copy "$workload" "$SEED")
        run "$trial" "$workload"
        if [[ "$workload" = clean || "$workload" = force ]]; then run "$trial" resume; fi
    done
done
