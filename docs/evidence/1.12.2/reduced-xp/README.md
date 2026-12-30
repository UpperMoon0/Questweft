# Repeatable manual XP underpayment on Forge 1.12.2

When FTB Quests [resets the final claim](../cooldown/README.md), its task can immediately accept another order. A reduced XP grant leaves a pending receipt indexed by reward ID. The next payment has a different task ID, so the original task check missed it.

[Before the change](before.txt), the dedicated server accepted WeftC’s fresh payment on the same team. WeftA had received 5 of 7 XP and the order had reset. WeftC lost three bread and received a second payment receipt. The failed assertion in this control is intentional.

HandInJournal now also indexes outstanding manual XP by quest for the team and the original payer. This covers the same player changing teams, a teammate paying, and a provider without a player. The existing server startup scan rebuilds these entries. The debit path uses map lookups before reserving a receipt or touching inventory. The original claim stays available for operator review with its existing UUID. The guard does not attempt to repair the payout. Verify the player's actual XP, reconcile any shortfall and check the FTB reset before acknowledging a settlement.

## Verification

The Forge module build passed 81 tests with no failures, errors or skips. RepeatGuardTest covers fresh and reopened journals, multiple outstanding rewards, team and payer namespaces, unrelated quests, provider debits and release after reconciliation.

The [fixture](../../../../tools/forge-1.12.2/reduced-xp/ReducedXpTrial.java) uses deterministic offline Forge FakePlayers and a real bound chest. It calls server delivery and native manual claim directly. WeftA overrides addExperience to subtract two points. This isolates a reduced grant without requiring another mod or a TCP connection. The old and new test jars have identical class contents. The SHA-256 of the concatenated class entries from `unzip -p mods/reduced-xp.jar '*.class'` is `48c7a2fc51ae1681ecb583d49acb6522e2d3c5b0a49d29628a73381d6eafa01f`.

Use Java 8u514, Forge 14.23.5.2864, FTBLib 5.4.7.2, FTB Quests 1202.9.0.15 and Item Filters 1.0.4.2. Prepare the [disposable installation](../corrections/README.md), build the module and set JAVA_HOME to the JDK directory. From `tools/forge-1.12.2`, leave loopback port 25771 free. MODULE can point to a separate built module.

```bash
bash reduced-xp/run.sh > diag-run.reduced-xp.log
python3 reduced-xp/audit.py "$(head -1 diag-run.reduced-xp.log)"
```

[Patched results](after.txt) show that both WeftC and WeftA received the same review UUID before and after a full restart. The four fresh attempts created no receipts. The independent audit confirmed final player NBT of 5 and 0 XP, 3 and 6 bread, no current FTB claim or progress, one settled bread payment and one pending XP receipt with valid checksums.
