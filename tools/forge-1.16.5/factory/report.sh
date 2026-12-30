#!/usr/bin/env bash
# Reuse the six-run comparator and JFR extractor, pointing the source hash at this port.
set -euo pipefail
fixture=$(realpath "$(dirname "$0")")
tools=$(realpath "$fixture/../..")
staging=$(mktemp -d)
mkdir "$staging/load"
cp "$tools/factory_compare.py" "$staging/"
cp "$tools"/factory-load-live/{audit.py,collect.py,Samples.java} "$staging/load/"
cp "$fixture/FactoryLoad.java" "$staging/load/"
python3 "$staging/load/collect.py" "${1:?matrix root}" "${2:?output directory}" "${3:?controls JSON}"
