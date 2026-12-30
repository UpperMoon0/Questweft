#!/usr/bin/env bash
# Run only on a fresh, disposable Forge 47.4.21 installation, with all mods installed.
set -euo pipefail
cd "${1:?provide a fresh disposable server root}"
test "${2:-}" = --accept-eula
test ! -e world && test ! -e server.properties && test ! -e eula.txt || exit 1
test -f mods/weftfixture.jar
test -f libraries/net/minecraftforge/forge/1.20.1-47.4.21/unix_args.txt
printf 'eula=true\n' > eula.txt
cat > server.properties <<'END'
server-ip=127.0.0.1
server-port=25675
online-mode=false
enforce-secure-profile=false
enable-rcon=false
enable-query=false
level-name=world
level-type=minecraft:flat
level-seed=751321
view-distance=3
simulation-distance=3
spawn-protection=0
END
touch disposable-restart
pack=world/datapacks/weftfixture
mkdir -p "$pack/data/questweft/functions"
echo '{"pack":{"pack_format":15,"description":"Factory checkpoints"}}' > "$pack/pack.mcmeta"
for stage in before resume finish; do
    echo "weftfixture_$stage" > "$pack/data/questweft/functions/$stage.mcfunction"
done
printf 'list\nstop\n' | timeout 600 java -XX:ActiveProcessorCount=2 -XX:TieredStopAtLevel=1 -Xmx3G \
  @libraries/net/minecraftforge/forge/1.20.1-47.4.21/unix_args.txt nogui > seed.log 2>&1
test -f world/level.dat
grep 'Done (' seed.log
