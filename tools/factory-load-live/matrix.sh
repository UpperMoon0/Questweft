#!/usr/bin/env bash
# A prepared, stopped local server and an unused output directory are required.
set -eu
fixture=$(realpath "$(dirname "$0")")
server=$(realpath "${1:?provide the stopped 1.21.1 factory pack root}")
controls=$(realpath "${2:?provide the run controls JSON}")
root=${3:?provide an unused directory outside the server}
mkdir "$root"
root=$(realpath "$root")
mkdir -p "$root/seed/mods"
cp -a "$server"/{config,defaultconfigs,world,server.properties,eula.txt} "$root/seed/"
find "$server/mods" -name '*.jar' ! -name weftfixture.jar -exec cp -p {} "$root/seed/mods/" \;
if [[ -e "$root/seed/world/datapacks/weftfixture" ]]; then
    mv "$root/seed/world/datapacks/weftfixture" "$root/fixture-excluded"
fi
ln -s "$server/libraries" "$root/seed/libraries"
bash "$fixture/prepare.sh" "$root/seed"
for mode in one overlap off; do
    bash "$fixture/launch.sh" "$root/seed" "$root/$mode-1" "$mode"
done
for mode in overlap off one; do
    bash "$fixture/launch.sh" "$root/seed" "$root/$mode-2" "$mode"
done
python3 "$fixture/collect.py" "$root" "$root/results" "$controls"
