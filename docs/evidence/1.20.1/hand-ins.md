# Dedicated server payment checks for #11

The initial mapped server run used the core sources at [62194d6](https://github.com/UpperMoon0/Questweft/commit/62194d6), Minecraft 1.20.1, Forge 47.4.21, Java 17.0.21.1, Architectury 9.2.14, FTB Quests 2001.4.22, FTB Library 2001.2.13 and FTB Teams 2001.3.2. Each case used a fresh offline directory on loopback with its own flat world. The subscribers are test-only. The tests used deterministic Forge FakePlayers. They did not exercise client connections or a production modpack.

[Setup and case definitions](../../../tools/forge-1.20.1/hand-in/README.md) · [Observed ledgers, receipts, exit codes and log hashes](hand-in-ledgers.txt) · [Operator recovery](README.md)

## Restart results

The payer started with eight bread, zero progress and zero XP. Each offer was three bread for seven XP. The columns show bread, personal progress, team progress and XP. The disk check independently inspected the compressed player file and FTB team SNBT after each phase.

| Case | Exits | Expected first reload | Observed first reload | After recovery and second reload |
| --- | --- | --- | --- | --- |
| Before debit | 71, 0, 0 | 8 / 0 / 0 / 0 | 8 / 0 / 0 / 0 | 5 / 3 / 3 / 7 |
| After player save | 71, 0, 0 | 5 / 3 / 0 / 7 | 5 / 3 / 0 / 7 | 5 / 3 / 3 / 7 |
| After team credit | 71, 0, 0 | 5 / 3 / 3 / 7 | 5 / 3 / 3 / 7 | 5 / 3 / 3 / 7 |
| During personal XP | 71, 0, 0 | 8 / 0 / 0 / 0 | 8 / 0 / 0 / 0 | 5 / 3 / 3 / 7 |
| Shared XP in memory | 71, 0, 0 | 5 / 0 / 3 / 0 | 5 / 0 / 3 / 0 | 5 / 0 / 3 / 7 |
| Player saved during shared claim | 71, 0, 0 | 5 / 0 / 3 / 7 | 5 / 0 / 3 / 7 | 5 / 0 / 3 / 7 |

With no saved debit, the fixture verified the baseline and voided the pending receipt before making one fresh payment. The original receipt was still void on the next reload.

The saved debit retained its original operation ID. The first reload advanced only team credit. The second saw a settled receipt. Replays and a rival identity produced no new credit.

When the shared XP grant existed only in memory, the fixture verified zero XP and zero shared claims on disk. It voided the uncertain reward receipt and made one new claim. The next restart retained seven XP and one shared claim.

When the player file contained the seven XP but the FTB file lacked the claim, the native claimant and a second identity both retried. The receipt remained pending. The fixture marked the existing grant claimed and settled the receipt without another XP grant. The saved FTB claim count went from zero to one and stayed there through the next restart.

## Party payments and automatic claims

The party test used four dedicated launches with exits 71, 71, 0 and 0 on each of two builds. On 62194d6 an operator had to acknowledge the first automatic payment. We recompiled the server fixture against [aa24dd3](https://github.com/UpperMoon0/Questweft/commit/aa24dd3) using Java 17 and the same mapped dependencies. We replayed the ForgeGradle server command in new disposable directories.

On aa24dd3, three members each started with twelve bread. Each submitted one bread and then two through the personal command. All six receipts settled, and the FTB current player cleared after every invocation. The first finisher received seven XP automatically with one shared claim and **no operator step**. The other two members remained at zero XP. All three had three personal units. The team had three units.

| Checkpoint on aa24dd3 | Saved bread for A / B / C | Saved XP for A / B / C | Team tasks at three | Shared claim count |
| --- | --- | --- | --- | --- |
| Third member paid a second task, before team credit | 9 / 9 / 6 | 7 / 0 / 0 | 1 | 1 |
| Third member paid a third task, after team credit | 9 / 9 / 3 | 7 / 0 / 0 | 3 | 1 |
| After operator settlement of the third task | 9 / 9 / 3 | 7 / 0 / 0 | 3 | 1 |
| Final restart | 9 / 9 / 3 | 7 / 0 / 0 | 3 | 1 |

After the first halt, the payer left the party offline. Retrying against the new team left the receipt pending with zero credit on either team. Rejoining and resuming the original operation via command credited the original team without another debit. During the third task the fixture saved FTB progress inside a quest completion callback and halted before journal advancement. On reload the receipt stayed DEBITED despite retries. The fixture settled that ambiguous receipt once after checking the persisted credit. On the final reload the receipt was SETTLED. Python independently read the three compressed player saves and team SNBT for each checkpoint.

## Reward callbacks

The event case exited 0 on both 62194d6 and aa24dd3. A nested claim attempted during the Forge XP event granted no extra award. The teammate received seven XP once. Each cancelled or reduced personal and shared award remained pending after retries. Editing a shared reward to individual or deleting its hand-in task did not permit another payout. The expected final balances were nine bread, six payer XP, seven teammate XP and four unresolved receipts. The server reported all four values. The disk audit confirmed the inventory, both XP totals and one saved team claim. FTB Quests 2001.4.22 lacks the newer pre-claim veto event.
