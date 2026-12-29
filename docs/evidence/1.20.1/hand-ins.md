# Dedicated server payment checks for #11

The mapped server fixture used the core sources at [62194d6](https://github.com/UpperMoon0/Questweft/commit/62194d6), Minecraft 1.20.1, Forge 47.4.21, Java 17.0.21.1, Architectury 9.2.14, FTB Quests 2001.4.22, FTB Library 2001.2.13 and FTB Teams 2001.3.2. Each case used a fresh offline directory on loopback with its own flat world. The subscribers are test-only. The tests used deterministic Forge FakePlayers. They did not exercise client connections, command permissions or a production modpack.

[Setup and case definitions](../../../tools/forge-1.20.1/hand-in/README.md) · [Observed ledgers, receipts, exit codes and log hashes](hand-in-ledgers.txt) · [Operator recovery](README.md)

## Restart results

The payer started with eight bread, zero progress and zero XP. Each offer was three bread for seven XP. The columns show bread, personal progress, team progress and XP. The disk check independently inspected the compressed player file and FTB team SNBT after each phase.

| Case | Exits | Expected first reload | Observed first reload | After recovery and second reload |
| --- | --- | --- | --- | --- |
| After player save | 71, 0, 0 | 5 / 3 / 0 / 7 | 5 / 3 / 0 / 7 | 5 / 3 / 3 / 7 |

The saved debit retained its original operation ID. The first reload advanced only team credit. The second saw a settled receipt. Replays and a rival identity produced no new credit.

## Reward callbacks

The event case exited 0. A nested claim attempted during the Forge XP event granted no extra award. The teammate received seven XP once. Each cancelled or reduced personal and shared award remained pending after retries. Editing a shared reward to individual or deleting its hand-in task did not permit another payout. The expected final balances were nine bread, six payer XP, seven teammate XP and four unresolved receipts. The server reported all four values. The disk audit confirmed the inventory, both XP totals and one saved team claim. FTB Quests 2001.4.22 lacks the newer pre-claim veto event.
