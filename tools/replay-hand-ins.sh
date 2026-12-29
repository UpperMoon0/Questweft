#!/bin/sh
# Run with no arguments for 1.21.1 sources, or supply the packaged 1.21.1 JAR.
set -eu
base=$(cd "$(dirname "$0")/.." && pwd)
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
if [ "$#" = 0 ]; then
    javac -proc:none -d "$tmp" "$base"/neoforge-1.21.1/src/main/java/dev/nstut/questweft/HandInJournal.java
    cp=$tmp
else
    test -f "$1"
    cp=$1
fi
javac -proc:none -cp "$cp" -d "$tmp" "$base"/tools/HandInReplay.java
run() {
    java -Xmx64m -XX:ActiveProcessorCount=1 -cp "$tmp:$cp" dev.nstut.questweft.HandInReplay "$tmp/world" "$1"
}
status=0
run interrupt || status=$?
test "$status" -eq 71
echo "Hand-in journal interrupted with exit $status"
run reconcile
run verify
