# Manual team XP reduced during a repeatable quest

The [baseline and candidate extracts](reduced.txt) use the [hand-in runner](../../../../tools/forge-1.20.1/hand-in/README.md) with its optional `reduced` case. Use the [pinned stack](../auto-repeat/README.md). The captured run used an isolated Java 17 build with its cached ForgeGradle launcher, loopback port 25789 and two deterministic offline Forge FakePlayers sharing one FTB party.

The quest requires three bread, has no repeat cooldown and grants seven team XP on a manual claim. WeftA hands in three of eight bread. A Forge PlayerXpEvent.XpChange listener reduces the native claim to three XP once. FTB clears the claim, increments completion count to one and resets progress to zero. The original payment is settled. The XP receipt must stay pending.

On [036ede8](https://github.com/UpperMoon0/Questweft/commit/036ede8) the next command accepted a fresh operation, took another three bread and wrote a settled receipt while the seven-XP grant was unresolved. The assertion halted the baseline immediately. The candidate repeats that command check for each teammate and calls the public Processing.surrender API with a linked barrel. A pending reward must prevent even the provider's debit callback.

The test starts a fresh dedicated JVM for each phase. On the third launch it first repeats the refusal checks. Only then does it restore exactly four XP, save the player and issue the operator command `questweft receipts <grant-id> settled`. The missing amount is known from the fixture. This is not an instruction to infer a shortfall from a pending receipt alone. The provider callback is now reachable and deliberately declines consumption, leaving one void probe. A fresh payment and full native reward must then complete the second cycle.

Disk checks independently verify the exact inventories, XP totals, completion count, cleared task and claim, receipt amounts, owners, checksums and stages. The same unresolved grant ID must appear before repair on every launch.

| Shutdown | Bread A / B | XP A / B | Completions | Settled | Pending | Void |
| --- | --- | --- | --- | --- | --- | --- |
| Initial | 5 / 8 | 3 / 0 | 1 | 1 | 1 | 0 |
| First restart | 5 / 8 | 3 / 0 | 1 | 1 | 1 | 0 |
| Second restart, repair and renewal | 2 / 8 | 14 / 0 | 2 | 4 | 0 | 1 |

All three refusal checks saw zero provider callbacks. The post-repair probe saw one. The existing automatic-payment and seeded-history disk audits also passed when rerun against their saved worlds.

## Reward replacement and indexed pages

The [latest rerun](reduced-edit.txt) used the quest-level payout check and indexed receipt pages. On the first restart, the fixture removed the original reward `751004`, created a manual XP reward `751005` and saved the [edited chapter](reduced-replacement.snbt). The second restart loads that replacement before testing the same new offers. Each launch issues both `questweft receipts page 1` and `questweft receipts page 2`, checks that the first page contains only the pending grant and checks that the second page is empty. Both commands report the total open count. Before the controlled repair the fixture restores the original reward ID. It requires the indexed total to reach zero after operator settlement. The runner now includes these additional checks in the `reduced` case.
