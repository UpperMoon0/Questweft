# Forge 1.12.2 dedicated hand-in interruptions

[Issue #11](https://github.com/UpperMoon0/Questweft/issues/11) · [Operator procedure](hand-ins.md) · [Server events and disk checks](hand-in-events.txt)

## Reproduction

Questweft 0.0.1 at `6290e6418aea2cc5f1562b5538fd8ebecced9ba6`, Minecraft 1.12.2, Forge 14.23.5.2864, Zulu 8u514, Linux amd64. FTB Quests 1202.9.0.15 (3156637), FTBLib 5.4.7.2 (2985811), Item Filters 1.0.4.2 (3003364). The tested reobfuscated production JAR had SHA-256 `16934b663c71545d2c405fe161c5157664e89d03ae5f13475f3918ecc4797d56`.

From `tools/forge-1.12.2`, point `JAVA_HOME` and `PATH` to JDK 8. Install Forge server in an isolated `disposable/` directory with its libraries, Minecraft server JAR and accepted EULA. Place the three pinned dependencies in `disposable/mods/` named `ftb-quests-289412.jar`, `ftb-library-237167.jar` and `item-filters-309674.jar`. Run the following commands with Python 3.9+ and GNU timeout installed.

```bash
(cd ../../forge-1.12.2 && bash gradlew --no-daemon --max-workers=2 clean build)
cp ../../forge-1.12.2/build/libs/questweft-forge-1.12.2-0.0.1.jar disposable/mods/
bash compile-fixture.sh hand-in
bash hand-in/run.sh before party split credited removed claim provider
```

Use only fresh disposable directories. The separate test mod intentionally terminates the dedicated JVM through Forge's hard exit, code 71. Never distribute it. The runner creates a new flat save per scenario on loopback port 25587 with seed 1122 and a 1 GiB heap. Each case starts three processes in series. The second and third reopen the same save and exit cleanly. Logs and disk audits stay under `hand-run/`.

## Ledger

Each case starts with eight bread, no XP, no personal or team progress and no claim. The payer WeftA belongs to alpha (31) and WeftB belongs to rival (32). They use Forge FakePlayer instances with deterministic offline UUIDs. FTB reads the team and player files during server startup. The fixture creates quest `00751002`, task `00751003` and, for native claims, reward `00751004`. Each offer costs three bread. The player pays personally for seven XP or submits a shared order with one team XP reward. The external callback has no reward.

The independent Python reader checks slot zero and the absence of additional stacks, persisted personal units, XP, FTB progress, membership, shared claim IDs and rival state after every process exits. Expected values are derived from the case and phase. The reader has no dependency on the receipt journal or Java test output. A wrong balance, wrong process exit or missing success marker stops the runner.

| Case | Expected on disk after interruption | Recovery action |
| --- | --- | --- |
| before | 8 bread, 0 personal, 0 team, 0 XP | Refuse a conflicting fresh offer. Verify the untouched baseline, void the open UUID and make one fresh payment. |
| removed | 5 bread, 3 personal, 0 team, 7 XP | Restore just the missing milestone from the player checkpoint. |
| party | Same as removed | Change the offline payer's FTB membership to rival. Leave payment pending. Restore alpha membership before the next restart and recover there. |
| credited | 5 bread, 3 personal, 3 team, 7 XP | Replay a settled payment after credit and both checkpoints. |
| claim | 5 bread, 0 personal, 3 team, 0 XP, no claim | Reject two attempts while pending. Verify zero persisted XP, void and claim once. |
| split | 5 bread, 0 personal, 3 team, 7 XP, no claim | Reject retries. Mark the existing payout claimed and settle without granting more XP. |
| provider | 5 bread, 0 personal, 0 team, 0 XP | Interrupt within the debit callback after saving inventory. Reject original and fresh tokens, inspect the open receipt, restore the verified milestone manually and settle. |

## Observed outcomes

All 21 disk checks matched the table across seven forced exits and fourteen clean shutdowns. Final balances were five bread, three team units and zero rival progress in every save. Personal orders retained three individual units and seven XP. Both native reward cases ended with seven XP and one shared claim. The callback case had zero XP. No second payout occurred. The non-operator's attempt to settle was denied in each reopened process. The party case held the original receipt open while WeftA belonged to rival, then restored only alpha's milestone.

The linked event extract includes the fixture's state and operation lines, the operator's pending provider entry and the Python reader's per-process results. IDs on the receipt lines are decimal. The provider listing uses hexadecimal.

## Scope

The fixture uses synthetic server players and direct calls to production payment, replay, permission and FTB reward methods. Reconnection is exercised by recreating those identities from disk. TCP clients, command parsing, GUI interactions, automatic rewards, repeatable quests and third-party storage providers remain outside this run. The provider case implements the callback in the test mod. The post-credit stop occurs after settlement. The tests do not interrupt the write of an individual file.

## Guard regression

[Second series](hand-in-guard-events.txt) uses the same test steps after adding separate guards, damaged-operation reporting and automatic XP callback checks. The runner now copies the production JAR directly from the module build. Its SHA-256 was `b3853146b6f803161eb9dce3736b107459672aa5c50508de4f0e3b4668782cc2`. All seven forced halts and fourteen subsequent clean exits met the same ledger checks. The [multiplayer repair fixture](repairs/README.md) separately checks a synchronous automatic grant.

[Further fault injection and replay](hand-in-guard.md) covers damaged receipts, orphan guards, automatic XP refusal, declined provider payments and operator permissions.
