# Connected receipt recovery on Forge 1.12.2

## Scope

This extends the [dedicated startup benchmark](../receipts/README.md) with real loopback clients. A stopped seed world contains a completed manual repeatable quest, one settled payment and five bread left. The [seed generator](../../../../tools/forge-1.12.2/connected-history/seed.py) copies the world into a fresh directory and expands the valid receipt and guard to 100,000 distinct pairs. It recalculates checksums and marks 45 synthetic task IDs pending, leaving 99,955 settled. The history measures recovery from files, not the time to play through 100,000 orders.

The operator command reads the journal's ordered index with an exclusive cursor. It fetches at most 21 records, displays 20, and uses the last displayed UUID for continuation. The extra row signals another page. Open count comes from the same index. No production command calls the whole-list test helper. ReceiptPageTest passed with JUnit 4.13.2 against the candidate classes. It reopened a 45-record journal, placed an invalid file after indexing to detect rescans and resolved each page cursor before fetching the next page. All entries appeared in order. The final open count was 43.

## Reproduce

Use the disposable dependencies from the [receipt trial](../receipts/README.md) and its stopped seed directory. Use Zulu 8u514, Forge 14.23.5.2864 stable 39, a prewarmed offline Gradle and Minecraft assets cache, and the editor-run options and splash config from the [mapped client setup](../editor/README.md). Provide Xvfb under xvfb/usr/bin and reserve local display 172 and loopback port 25772. The mapped clients use separate game and project directories with unchanged Gradle scripts. Each client JVM is capped at 1,500 MiB and the production dedicated server at 1 GiB. All use a single visible CPU and tier 1 compilation. Set JAVA_HOME and optionally MODULE to the built module. Run from tools/forge-1.12.2.

```bash
work=$(mktemp -d "$PWD/diag-run.connected.XXXXXX")
python3 connected-history/seed.py "$SEED" "$work"
bash connected-history/run.sh "$work"
python3 connected-history/audit.py "$work"
```

The initial scratch setup omitted gradle/release.gradle. Client configuration failed before connection. The runner now copies that script alongside the unmodified wrapper and module scripts.

The next cold mapping needed the Cloud HTTPS proxy and JDK trust store to resolve Forge's access transformer metadata. BUILD_OPTIONS supplies environment-specific JVM network options for that step. Both mapped clients then joined during verification. A 420-second client timeout included the cold mapping and game startup. It expired about two minutes into the scan. Stopping the server interrupted a receipt read. The [initial observations](early.txt) include the misleading restore warning and underlying ClosedByInterruptException. No receipt was edited to recover from that interruption. The follow-up used the same world and warmed mapped projects, with an 810-second client timeout. The owner fixture was extended to void an intentionally unpaid test row and immediately retry that resolution.

## Results

[Two-client run](trial.txt) used the ddb40dc5 core binary. Both deterministic offline identities joined while the background scan ran. The server verified 100,000 receipt pairs in **157.386 seconds** with other JVMs active. WeftA received 124 verification warnings while retrying the listing at one-second intervals. The server logged one 2.078-second delay and skipped 41 ticks. Recovery succeeded under this load. This run cannot establish a 50 ms tick budget.

* WeftA had level 2 operator permission. The client received 45 unique pending UUIDs in pages of 20, 20 and 5, in exact cursor order. It voided the intentionally unpaid twentieth row. Repeating the command returned no open receipt. WeftB had no operator permission, received no rows and remained at zero progress and XP.
* WeftA replayed the original payment, sent FTB's native claim packet, delivered three more bread and replayed that UUID too. A second native claim and a duplicate yielded 14 total XP. Both payment retries acknowledged existing operations. Player NBT showed two bread and 14 XP. The team had reset. The directory gained only three pairs for the two claims and one payment.
* The [next dedicated JVM](restart.txt) verified 100,003 pairs in 38.427 seconds with no clients. The operator console saw 44 open rows before and after retrying the same VOID. Using the removed cursor still returned rows 21 through 40. The disk audit checked CRC and state for the original 45 pending records. Only the selected record was VOID. XP and inventory were unchanged.

After the first audit, run the following against that same stopped world.

```bash
bash connected-history/reconcile.sh "$work"
python3 connected-history/reconcile.py "$work"
```
