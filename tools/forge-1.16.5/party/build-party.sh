#!/usr/bin/env bash
# Reuse the standard loopback builder in an isolated tree with this pair of probes.
set -euo pipefail
here=$(realpath "$(dirname "$0")")
base=$(realpath "$here/../../..")
work=$(realpath -m "${1:?new directory}")
shift
mkdir "$work"
staged="$work/repo/tools/forge-1.16.5"
mkdir -p "$staged/party"
for item in gradlew gradle LICENSE forge-1.16.5; do
    ln -s "$base/$item" "$work/repo/$item"
done
ln -s "$base/tools/forge-1.16.5/stage.sh" "$staged/stage.sh"
cp "$here"/Loopback*.java "$staged/party/"
cp "$here/../loopback/build.sh" "$staged/party/build.sh"
bash "$staged/party/build.sh" "$work/forge-1.16.5" "$@"
