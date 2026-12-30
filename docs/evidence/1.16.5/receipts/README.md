# Receipt recovery and event validation on Forge 36.2.42

The [three dedicated server boots](startup.txt) used separate Java 8 processes, a 1,600 MiB heap, two active processors, loopback networking and [these server binaries](mods.sha256). The disposable core includes [one probe](../../../../tools/forge-1.16.5/receipts/Probe.java). From the repository root, set JAVA8 to a JDK 8 directory and use a Gradle JDK with the dependencies cached.

```sh
python3 -B tools/forge-1.16.5/receipts/run.py /path/to/forge-template /tmp/new-receipt-test
```

Each history contains a v1 receipt and a pending guard per operation. The [seed generator](../../../../tools/forge-1.16.5/receipts/seed.py) creates 90% settled and 10% debited operations with separate payers and teams. The server reads this disk state on startup before players join. These are synthetic histories on a warm filesystem. No player data or receipt index carries over in memory.

| Operations | Startup preparation | First native XP claim | First personal hand-in |
| ---: | ---: | ---: | ---: |
| 10,000 | 300.636 ms | 1.032 ms | 21.196 ms |
| 100,000 | 2438.181 ms | 2.233 ms | 40.293 ms |

The probe times the whole FTB claim and the payment method including the player checkpoint. One sample per size does not establish a worst-case limit. Both first calls individually fit 50 ms. Synchronous saves still consume tick time. Startup scans are linear. Conflict checks use separate task indexes by team and payer and retain only unresolved fences. New operations still check their UUID files directly. The operator listing deliberately rescans disk and should be run during maintenance on large worlds.

## Recovery

A third boot had one unguarded receipt truncated inside a UUID. The log named the file before gameplay. The unrelated native XP claim was refused with an explicit player warning. FTB recorded no claim, XP stayed at zero and the hand-in left all three bread intact. With no trusted identity, the mod cannot exclude reuse of a former reward ID. It suspends all FTB claims and hand-ins for that server lifetime. Stop the server, preserve the evidence, restore matching receipts, guards, players and FTB saves from a verified backup and restart. Do not delete the damaged record or retry with a new UUID. A valid guard limits a damaged receipt to conflicts with its original task and team or payer. See [operator recovery](../../../../forge-1.16.5/README.md#hand-in-recovery-on-forge-1165).

## Fluid and output identity

The test used an unfiltered fluid task. Null, empty, missing namespace, empty namespace, malformed, empty-fluid and unregistered IDs earned zero. Correcting the same token to minecraft:water credited 100 mB, replay credited zero and a distinct token completed the 200 mB goal. Use canonical registered IDs and report only committed production.

For machines with several distinct outputs, create one operation object per commit. Use Processing.part(operation) once per distinct output and reuse that part for retries. Report the processing event with the parent token. All parts share the owner and the eligibility snapshot taken before completion. Two views of the same result must reuse the same part. Never split a hand-in. These identities last one server tick. A later operation in the same tick can satisfy newly unlocked objectives.

A recovery attempt now checks the same startup suspension before reading a player's pending receipt, including quests with no rewards. The regression creates a valid pending operation alongside the torn record. New claims, new offers and recovery all return the same startup failure. The pending stage remains unchanged and operators can still inspect the original receipt. A fresh journal after an independently verified repair can prepare again.

## Forced termination after the index change

[Crash, recovery and restart evidence](recovery.txt) covers two cases with the instrumented 1.16.5 core and the six mod hashes at the top of the file. Follow the [fixture instructions](../../../../tools/forge-1.16.5/receipts/README.md), adding `removed auto` after the output path in the run command. Each case uses a fresh offline world, a forced process exit, a recovery process and a third verification process. The Python audits read saved player NBT, FTB team SNBT and checksummed operation files independently.

* **Interrupted personal payment** started at eight bread. Immediately after the player save, five bread, three personal units and seven XP were durable. Team credit was zero. Recovery restored three team units. Player inventory and XP stayed unchanged across both subsequent boots.
* **Automatic team payout** left five bread, three team units, one claim and seven XP on the first disk check. A distinct payment after restart renewed the order. The final two bread and 14 XP survived verification, with two settled payments, two settled XP grants and no pending records.

The pinned FTB Quests 1605.3.7-build.199 binary has a CanRepeatQuestLabel class. Its addMouseOverText method translates ftbquests.quest.can_repeat and draw renders the refresh icon. A case-insensitive check of all 331 class files for repeat or cooldown found that class and the emergency-item cooldown in QuestFile and EmergencyItemsScreen. The pinned Quest, QuestObject and TeamData bytecode contains no native repeat setting. Inspect with `javap -p -c` using the JAR identified in the log. This fixture therefore uses [Questweft renewal](../../../../forge-1.16.5/src/main/java/dev/nstut/questweft/Renewal.java) after every team reward on a single-task order is paid. It does not demonstrate a timed native FTB cooldown.

## Indexed operator pages

Run the same probe command above for the [second review](pagination.txt). These three boots used Java 8 with 1,050 MiB, two active processors, preseeded flat worlds and concurrent factory tests. The first two histories had 1,000 and 10,000 open entries. The third had one truncated receipt without a guard.

| History | Prepare before gameplay | First XP | First hand-in | First operator page |
| ---: | ---: | ---: | ---: | ---: |
| 10,000 | 708.278 ms | 6.820 ms | 42.128 ms | 6.897 ms |
| 100,000 | 3953.042 ms | 1.615 ms | 41.341 ms | 3.994 ms |

Operators with permission level 2 use `/questweft receipts` and then `/questweft receipts after <operation-uuid>`. Each page shows up to ten entries, the live total and a continuation when more exist. The cursor is exclusive in Java UUID order. Restart from the first page to see new entries before the cursor. Settlement and void commands still read the receipt from disk. Never edit a live history. Stop the server and restore a consistent backup if the history is untrusted.

Both native command runs returned operations 10 through 100, then 110 through 200 in increments of ten. An unprivileged source obtained no page. A unit test settles the last entry of page one and moves the entire directory away before requesting pages two and three. Listings use the in-memory pending index, with one ordered seek and at most ten rows. A damaged unguarded history blocks listing, payment and XP with an explicit log. These single observations include disk synchronization on payment and give no worst-case latency guarantee.

The probe also sends null, malformed and fluid task IDs through the generic recipe event before correcting the same token with a registered fluid. None of the rejected events advances the unfiltered task or reserves its token.

## Legacy team cooldown

Enable renewal on a single-task order and add the task tag `questweft_cooldown_10` in FTB's tags field for a ten-second wait after team quest completion. One positive decimal number of seconds up to 999999999 is supported. Omitting the tag keeps immediate renewal after all team rewards are claimed. Conflicting tags, malformed durations, missing completion timestamps and a server clock earlier than completion block configured renewals. Personal XP hand-ins remain one-time. Use `/questweft status <task-id>` to inspect an outstanding wait.

[Three boots](cooldown.txt) used the automatic XP fixture. An immediate second operation consumed nothing and wrote no receipt. After the forced exit and elapsed interval, the same second UUID succeeded. Disk checks at the crash, recovery and verification boundaries found 5, 2 and 2 loaves and 7, 14 and 14 XP. A deterministic unit test compares every millisecond around a two-second delay, rollback and malformed configurations.

## Provider evidence

`Processing.record` represents one committed recipe operation. Use ResourceEvents or the dedicated quantity reporter for unit counts, fluids, energy and chemical measurements. A committed item operation that exposes no recipe ID can register through `Processing.registerWithoutRecipe`. Existing registration remains available. The editor hides unsupported empty fields and exposes stale values for clearing. A stale unsupported filter blocks the operation until corrected. This includes chemical recipes, chemical inputs except production, and Create basin item filters. An RS pattern identifier can still be used as a recipe condition.

## Removing a reward during reconciliation

The updated [mismatch fixture](../../../../tools/forge-1.16.5/receipts/HandInServer.java) ran in three separate JVMs on Forge 36.2.42. The run used the [listed jars](edited-order/events.txt), with a test-only copy of core. Replay with the receipts runner using `mismatch`. The original single-reward forced-exit logs remain available. The new case adds a second native team XP reward.

1. WeftA delivered three of eight bread. The one-point reward settled. Forge reduced the seven-point grant to three. The process stopped with exit code 71 after saving a total of four XP and the native claim.
2. The next boot rejected a duplicate claim and renewal. The test removed the seven-point reward and saved the [chapter](edited-order/edited.snbt). The remaining reward was already claimed. Native repeat criteria passed. Questweft refused the payment before reservation.
3. After a second restart only the one-point reward loaded. Retrying the same operation left five bread, [three credited units](edited-order/team.snbt), four XP and no new receipt. The disk verifier checked all three CRCs and found exactly one settled payment, one settled payout and one pending payout.

The pending XP index now follows both the original team and the payer by quest ID. Unit tests cover two outstanding grants, a player changing teams, an unrelated team and clearing one receipt at a time. [Preflight checks](../party/README.md) also reject unverifiable automatic rewards. The core build passed 93 tests across 19 suites with no skips or failures. Its uninstrumented jar had SHA-256 `965d6e82bbb9a6f5b421118dbf85ed2fcafb24761dbe028ca0c9204ae2f98c53`.

For a real incident, suspend new offers and back up the whole save. Inspect the operation with `/questweft receipts`. Compare player XP, the saved team claim, task progress and any external payout log. Restore the original reward definition and ID before trying to confirm a paid claim. Reconcile a missing delta once with an operator and retain the evidence. Follow the receipt recovery commands above only after verifying the actual effect. Removing a reward, editing inventory or deleting the receipt does not settle a claim.

The same instrumented build also exercised [a supported automatic team payout](edited-order/automatic.txt) across three more boots. The first payment reduced bread from eight to five and granted seven XP. The immediate repeat made no receipt. After the configured cooldown, the same renewal operation reduced bread to two and raised XP to fourteen. A further restart preserved both totals. The independent disk audit found exactly two settled payments and two settled payouts, with nothing pending.

After manual reconciliation, use `/questweft receipts <operation-uuid> settled` to confirm a verified grant. For shared XP this also checks the original native claim in the team save. Use `/questweft receipts <operation-uuid> void` only for a confirmed non-effect. These commands record the decision. They do not grant or refund items or XP.
