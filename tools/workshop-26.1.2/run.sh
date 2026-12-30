#!/usr/bin/env bash
set -euo pipefail
here=$(cd "$(dirname "$0")" && pwd)
base=$(realpath "$1")
jarfile=$(realpath "$2")
out=$(realpath -m "$3")
grep -q '^eula=true' "$base/eula.txt"
mkdir "$out"
cd "$out"
mkdir -p mods config/ftbquests/quests/chapters classes/META-INF classes/assets/weftworkshop/lang
ln -s "$base/libraries" libraries
cp "$base/eula.txt" .
cp "$base"/mods/ftb-*.jar "$jarfile" mods/
cp "$here"/chapters/* config/ftbquests/quests/chapters/
touch disposable-workshop
printf '%s\n' 'online-mode=false' 'server-ip=127.0.0.1' 'server-port=25743' 'enforce-secure-profile=false' 'view-distance=2' 'simulation-distance=2' 'level-type=minecraft:flat' 'generate-structures=false' 'level-seed=11852' > server.properties
unzip -p mods/ftb-library-neoforge-*.jar "META-INF/jarjar/json5-java-*.jar" > json5.jar
cp=json5.jar:$(find -L libraries mods -name "*.jar" ! -path "*/net/minecraft/server/*" | paste -sd:)
cp "$here"/provider/neoforge.mods.toml classes/META-INF/
cp "$here"/provider/en_us.json classes/assets/weftworkshop/lang/
if [[ -n ${OLD_PROVIDER:-} ]]; then
    mkdir -p classes/example
    unzip -p "$OLD_PROVIDER" example/Workshop.class > classes/example/Workshop.class
    sha256sum classes/example/Workshop.class > provider.sha256
else
    javac -proc:none -cp "$cp" -d classes "$here/provider/Workshop.java"
fi
javac -proc:none -cp "$cp" -d classes "$here/Check.java"
jar --create --file mods/test-workshop.jar -C classes .
sha256sum mods/*.jar > inputs.sha256
for check in false true; do
    if [[ $check == true ]]; then
        mkdir -p kubejs/server_scripts
        cp "$here/workshop.js" "$here/test-transfer.js" kubejs/server_scripts/
        cp "$4" "$5" mods/
        sha256sum "$4" "$5" >> inputs.sha256
    fi
    log=check-$check.log
    timeout 360 java -XX:ActiveProcessorCount=1 -XX:TieredStopAtLevel=1 -Xmx1700m -Dworkshop.check="$check" @libraries/net/neoforged/neoforge/26.1.2.76/unix_args.txt nogui >"$log" 2>&1
    grep -E '^WORKSHOP|WORKSHOP_KUBE' "$log"
    grep -q "^WORKSHOP_PASS restart=$check" "$log"
done
grep -q 'WORKSHOP_KUBE ticks=40 mB=250' check-true.log
grep -q '^WORKSHOP_TRANSFER source=2 target=2 owner=2 rival=0 callbacks=2' check-true.log
grep -q '^WORKSHOP_CALLBACK 5 owner=2 rival=0' check-true.log
test "$(grep -c '^WORKSHOP_CALLBACK ' check-true.log)" = 6
! grep -q 'Exception caught during firing event' check-true.log
