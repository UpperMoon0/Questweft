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
The operator command now uses a sorted UUID index of open operations. The command
`/questweft receipts` prints at most ten entries, a total and a continuation command
`/questweft receipts after <uuid>`. Keep the cursor even if the last listed receipt
has just been resolved. Restart from page one to see new entries before that cursor.
The operator list reflects the startup snapshot plus live journal writes. Shut down
before restoring files. A 23-entry test covers pages of 10, 10 and 3, a removed cursor,
and a post-start malformed directory entry that would fail a second scan.
A shared XP operation blocks the original quest for its team and payer even when
the reward is edited away. Resolving the operation removes both fences.

 ReceiptIndexTest verifies that a
valid guard isolates corrupt records. Without trustworthy ownership, empty and mid-record
EOF pause all payments and rewards. The server logs the cause, the claimant gets a message
and the cached failure prevents repeated scans. Restore the matching receipt and guard from
a consistent backup before restarting. Do not infer payout from a guard.

[Operator page replay](pages.txt) uses the same harness after adding the open index.
The process ran at reduced priority alongside live clients. It had one existing
debit and one newly opened receipt and returned both from the first page at
each size. Resolving one reduced the total to one without a restart. At 100,000
operations, the first operator page took 4.22 ms on 1.21.1 and 0.78 ms on 26.1.2.
Startup took 27.42 and 21.52 seconds. Unrelated reward checks took 0.018 and
0.010 ms. The first durable begin took 221.48 and 125.17 ms. These are single
measurements of a contended filesystem. They are not tick latency guarantees.
