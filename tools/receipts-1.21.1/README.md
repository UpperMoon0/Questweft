# Receipt restart probe for NeoForge 1.21.1 and 26.1.2

Set JAVA21 and JAVA25 to JDK homes. Run `bash tools/receipts-1.21.1/run.sh` on a disposable
volume with room for 220,004 files plus compiled classes. The script prints the temporary directory.
For each size the independent writer seeds one pending debit and otherwise settled operations
with checksummed guards. Each port starts a new JVM. The second sees one additional resolved
probe operation. This measures journal calls, excluding FTB saves, player data and world loading.

[Two runs in order](results.txt) use one reported processor and a 256 MiB heap on shared
Cloud storage. The second used tier 1 compilation. At 100k, preparation took 5.48–15.62 s
before login. The first unrelated reward lookup took 0.011–1.612 ms. The first hand-in
begin took 33.28–143.21 ms, including two forced writes. Preparation removes the directory
walk from gameplay. Synchronous durability can still exceed one tick. These trials do not
bound storage latency or measure migration of historical records that lack guards.

ServerAboutToStart prepares the team and payer fences once. Updates maintain both indexes.
The explicit operator listing still reads the directory. ReceiptIndexTest verifies that a
valid guard isolates corrupt records. Without trustworthy ownership, empty and mid-record
EOF pause all payments and rewards. The server logs the cause, the claimant gets a message
and the cached failure prevents repeated scans. Restore the matching receipt and guard from
a consistent backup before restarting. Do not infer payout from a guard.
