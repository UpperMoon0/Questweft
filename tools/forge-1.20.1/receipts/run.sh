#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/../../.."
tmp=$(mktemp -d forge-1.20.1/build/receipt-load.XXXXXXXX)
echo "$tmp"
javac -proc:none -d "$tmp" forge-1.20.1/src/main/java/dev/nstut/questweft/HandInJournal.java tools/forge-1.20.1/receipts/ReceiptLoad.java
for n in 10000 100000; do
    for mode in seed restart; do
        java -Xmx512m -XX:ActiveProcessorCount=1 -cp "$tmp" dev.nstut.questweft.ReceiptLoad "$mode" "$tmp/$n" "$n"
    done
done
