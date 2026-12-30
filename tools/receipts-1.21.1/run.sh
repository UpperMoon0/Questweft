set -eu
here=$(cd "$(dirname "$0")" && pwd)
work=$(mktemp -d)
echo "$work"
for n in 10000 100000; do
    for v in 1.21.1 26.1.2; do
        if [ "$v" = 1.21.1 ]; then j=$JAVA21; else j=$JAVA25; fi
        src="$here/../../neoforge-$v/src/main/java/dev/nstut/questweft"
        "$j/bin/javac" -proc:none -d "$work" "$src/HandInJournal.java" "$here/Restart.java"
        run=("$j/bin/java" -XX:ActiveProcessorCount=1 -Xmx256m -cp "$work" dev.nstut.questweft.Restart "$work/$n" "$n")
        if [ "$v" = 1.21.1 ]; then "${run[@]}" seed; fi
        echo "$v"
        "${run[@]}" measure
    done
done
