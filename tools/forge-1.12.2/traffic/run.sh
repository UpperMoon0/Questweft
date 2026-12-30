#!/usr/bin/env bash
# Prepare the disposable server, editor and both fixture JARs as for repairs/run.sh.
set -euo pipefail
cd "$(dirname "$0")/.."
unset REOPEN_FROM
temp=$(mktemp -d)
echo "Capture at $temp"
python3 traffic/count.py > "$temp/frames.txt" &
relay=$!
trap 'kill "$relay" 2>/dev/null || true' EXIT
# Keep the ordinary repair scripts and client unchanged. Only the backend port differs.
sed -e 's/server-port=25585/server-port=25586/' -e 's/dirname "\$0"/dirname repairs\/run.sh/' repairs/run.sh > "$temp/drive.sh"
bash "$temp/drive.sh" | tee "$temp/session.txt"
wait "$relay"
trap - EXIT
python3 repairs/audit.py "$(head -1 "$temp/session.txt")" | tee "$temp/repairs.txt"
python3 traffic/audit.py "$temp/frames.txt" | tee "$temp/summary.txt"
