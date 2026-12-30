# Contested repeatable order on Forge 1.12.2

Two independent mapped clients, Xvfb software rendering, packaged dedicated server and deterministic offline identities shared a single FTB server team. The [log](team.txt) records hashes, each client's wall-clock submissions and final balances. The product source corresponds to core 22cb9b9. Both clients requested the same reward twice for an already paid three-bread order. WeftA received 7 XP. Progress reset and neither player lost bread. Each player then offered three of five bread with a different operation UUID and immediately sent a duplicate. The submissions were 42 ms apart. WeftB won, the duplicate hit replay protection and both requests from WeftA were refused. They requested the next claim twice each, 92 ms apart between clients. WeftB received 7 XP. Together the players retained seven bread and had 14 XP. Shared progress was zero and the stopped world contained exactly four settled receipts, including the initial seed payment. Wall times describe client submissions. They do not establish identical server tick arrival.

Use the stopped seed from [connected history](../connected-history/README.md), before history expansion, with the matching Forge Gradle caches and the newly built core. Run from tools/forge-1.12.2. Reserve port 25778 and display 178. A cold mapping attempt failed to resolve Forge access transformer metadata. Supply BUILD_OPTIONS with the Cloud JVM network and trust settings if the mapped dependency is missing. The driver uses the operator only to give the second player five bread and move both players to the loaded terminal. Claims use real FTB packets.

```bash
work=$(mktemp -d "$PWD/diag-run.race.XXXXXX")
python3 race/seed.py "$SEED" "$work"
bash race/run.sh "$work"
python3 race/audit.py "$work"
```
