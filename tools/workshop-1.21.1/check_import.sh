#!/usr/bin/env bash
set -euo pipefail
here=$(cd "$(dirname "$0")" && pwd)
version=$1
base=$(realpath "$2")
pack=$(realpath "$3")
trial=$(realpath -m "$4")
src="$here/../workshop-$version"
grep -q '^eula=true' "$base/eula.txt"
mkdir "$trial"
cd "$trial"
mkdir -p classes/META-INF mods config/ftbquests/quests/chapters
cp "$src"/provider/neoforge.mods.toml classes/META-INF/
cp "$src"/adapters/* config/ftbquests/quests/chapters/
cp "$pack"/*.jar mods/
cp "$base/eula.txt" .
ln -s "$base/libraries" libraries
printf '%s\n' 'online-mode=false' 'server-ip=127.0.0.1' 'server-port=25757' 'enforce-secure-profile=false' 'view-distance=2' 'simulation-distance=2' 'level-type=minecraft:flat' 'generate-structures=false' > server.properties
cp "$here/ImportCheck.java" .
case "$version" in
 1.21.1) loader=21.1.240; cp=$(find -L libraries mods -name "*.jar" | paste -sd:);;
 26.1.2) loader=26.1.2.76
    sed -i 's/ServerQuestFile.INSTANCE/ServerQuestFile.getInstance()/g;s/ResourceLocation/Identifier/g' ImportCheck.java
    unzip -p mods/ftb-library-neoforge-*.jar 'META-INF/jarjar/json5-java-*.jar' > json5.jar
    cp=json5.jar:$(find -L libraries mods -name "*.jar" ! -path "*/net/minecraft/server/*" | paste -sd:);;
 *) exit 2;;
esac
python3 - <<'PY'
from pathlib import Path
import re
s=next(Path('config/ftbquests/quests/chapters').glob('adapter_workshop.*')).read_text()
tasks=re.findall(r'"?id"?\s*:\s*"([A-F0-9]{16})"\s*,?\s*"?type"?\s*:\s*"([^"]+)"',s)
assert len(tasks)>0 and len(tasks)==len(re.findall(r'"?type"?\s*:',s))
Path('disposable-import.tsv').write_text(''.join(a+'\t'+b+'\n' for a,b in tasks))
PY
javac -proc:none -cp "$cp" -d classes ImportCheck.java
jar --create --file mods/test-import.jar -C classes .
sha256sum mods/*.jar > inputs.sha256
for step in import reopen; do
  timeout 420 java -XX:ActiveProcessorCount=1 -XX:TieredStopAtLevel=1 -Xmx2100m @libraries/net/neoforged/neoforge/$loader/unix_args.txt nogui > "$step.log" 2>&1
  grep '^IMPORT' "$step.log" > "$step.txt"
  grep '^IMPORT_PASS' "$step.txt"
done
cmp import.txt reopen.txt
