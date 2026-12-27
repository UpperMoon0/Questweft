#!/bin/sh
set -eu
jar=${1:?Supply a packaged core JAR}
test -f "$jar"
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
javac -proc:none -cp "$jar" -d "$tmp" "$(dirname "$0")/ContractReplay.java"
java -Xmx128m -cp "$tmp:$jar" dev.nstut.questweft.ContractReplay
