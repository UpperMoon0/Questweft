# Forge 1.12.2 hand-in faults and replay

[Current checks](corrections/README.md) cover native block rejection, device-specific zero readings and payment replay across two TCP connections. The earlier run below used the fixture revision recorded there.

[Issue #11](https://github.com/UpperMoon0/Questweft/issues/11) · [Server and disk extracts](hand-in-guard.txt) · [Earlier interruptions and setup](hand-in-results.md)

## Reproduction

Use the disposable Forge 14.23.5.2864 server and JDK 8 setup in the earlier run. This series uses Questweft 0.0.1 with production sources at `c5b3104`, FTB Quests 1202.9.0.15, FTBLib 5.4.7.2 and Item Filters 1.0.4.2. The reobfuscated Questweft JAR has SHA-256 `26522e88a8976a33039ed14098ccafca9a0128a7f61a9c89cb23577efda73930`.

From `tools/forge-1.12.2` after building the module, run

```bash
bash compile-fixture.sh hand-in
bash hand-in/run.sh cancel provider damaged orphan
```

Use a disposable installation only. The test mod intentionally halts each new server with code 71. The runner audits the save with Python, reopens it twice, and audits after each clean shutdown. Each instance uses a 1 GiB heap and two active processors on loopback port 25587. WeftA on alpha (31) and WeftB on rival (32) have deterministic offline UUIDs. They use Forge FakePlayer instances except for the automatic reward payer, who uses an EntityPlayerMP test subclass because FTBLib excludes FakePlayer instances from team member enumeration. Calls enter server methods directly. These cases cover the permission checks inside the handlers. See the [client run](repairs/README.md) for network interaction.

## Faults and expected outcomes

Each case begins with eight bread, zero progress and zero XP. The payer offers three bread on task `751003`. The audit reads player and FTB NBT independently of the receipt code.

- **Damaged or orphaned receipt.** Interrupt during the player save, with three of six units paid personally and no team credit. After the first audit, preserve the original receipt under a different extension and leave the guard in place. For `damaged`, flip the final bit in the receipt. For `orphan`, leave the receipt absent. The operator listing should identify the operation and scope as damaged. Refuse both operator resolutions. Block replay and a fresh payment for that task. A separate task `751005` for the same player, team, quest and item must accept exactly one bread and retain one personal and team unit after replay.
- **Cancelled automatic XP.** FTBLib sees the payer online through its temporary player reference. The shared order finishes and FTB invokes the automatic seven XP team reward. Forge 2864 has no cancellable XP-change event for this grant. The test player intercepts the real `addExperience(7)` call and returns without changing XP. Legacy FTB records its claim first. Expect five bread, three team units, one claim, zero XP and two open operations for manual review. Retry both the payment UUID and the reward claim. Neither the payer nor the rival should receive XP.
- **Provider refusal and interruption.** The first debit callback returns false. Expect a void operation with no payment or credit. A different callback removes three bread, saves and halts before returning. On restart, retries must never call the debit again. After checking the payment, the fixture restores the missing team credit and the operator settles the receipt. The declined UUID must stay void.

For both guard faults and the refused XP grant, the rival attempts to list, settle and void receipts. Each attempt must raise the permission error. Every disk audit checks that rival progress and shared claims remain empty.

## Observed outcomes

All twelve disk audits matched across four forced exits and eight clean restarts. The operator saw both damaged operations with their original payer, team, task and amount. The server refused both resolutions and logged the expected receipt errors. Each control task settled with a final balance of four bread and one control unit. The original tasks remained at three personal units and zero team credit.

The automatic reward retained the same pending UUID across both restarts. Its payment stayed credited. One FTB claim remained recorded with zero XP. Neither retry granted XP. The provider's initial refusal stayed void and the interrupted callback ended settled with five bread and three team units. All tested rival receipt commands failed permission checks and all rival ledgers stayed empty. The event extract includes the test JAR hash, selected server markers, operator listings, injected fault IDs and all audit results.

The first XP pilot with a FakePlayer did not reach the automatic grant. FTBLib skipped that payer during team enumeration. Only the later EntityPlayerMP runs count toward the twelve audits.

## Combined regression on e4759cb

[Ten-case server and ledger extract](hand-in-series.txt) · [Operator procedure](hand-ins.md)

This repeat uses the client field-hint build, the same server pins and the updated fault fixture from 35962d3. Repeat from tools/forge-1.12.2 on fresh disposable worlds with the same setup as above.

```bash
set -o pipefail
bash compile-fixture.sh hand-in
bash hand-in/run.sh before removed credited claim split party provider damaged orphan cancel | tee final-receipts.log
python3 hand-in/report.py final-receipts.log
```

The runner expects exit 71 for the fault and zero for both restarts. It reads the world immediately after each exit. Keep the run folders for the report step, which matches those audits to the log, checks the same five JARs in every instance and reads the final world of each case again. It verifies that the damaged receipt differs from its original in the last bit only and that the missing receipt is still absent. Both guards must survive.

The offline team change tests withholding recovery while the payer is on rival and resuming after return to alpha. The before-debit case uses a new offer after voiding the unpaid operation. The split case stops with XP persisted and the team claim absent. The fixture reconciles provable state and checks that the player keeps just seven XP. The cancelled automatic grant instead leaves two unresolved operations for review. The post-credit case interrupts after settlement. The suite does not simulate a torn player-file write or a TCP disconnect during a debit.

All 30 disk audits passed across ten forced halts and twenty clean restarts. The report rechecked ten final saves and both guard faults. The two guard cases also accepted one unrelated control payment each. The provider case tested refusal and reconciliation separately.
