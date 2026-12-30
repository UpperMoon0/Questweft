# Unreadable legacy receipts on Forge 1.12.2

The [server fixture](../../../../tools/forge-1.12.2/damage/DamageServer.java) uses an unrelated native FTB Quests checkmark and a seven-point personal XP reward. The deterministic WeftA identity belongs to alpha. A separate cancelled bread offer belongs to rival, with different quest and task IDs. The server-side claimant is a Forge FakePlayer. The test captures messages at the player callback, without a network client.

A stopped-world copy of the original VOID receipt supplies the recovery data. The [runner](../../../../tools/forge-1.12.2/damage/run.sh) moves the guard aside and leaves only the first seven bytes of the receipt, modelling an unguarded legacy file that ends before validation. Each phase uses a new JVM against the same disposable world.

## Recovery

A corrupt receipt without a valid guard cannot identify the affected payer, task or team reliably. The server keeps the failed index unavailable until restart. All payments and native reward claims are blocked, including unrelated claims. The player receives an operator-review message with the receipt UUID. The server log identifies the indexing failure, the truncated receipt and the blocked reward.

Stop the server and preserve the damaged world before recovery. Locate the reported UUID under `world/questweft/hand-ins/`. Restore verified data for that operation from a consistent backup after reconciling inventory, progress and XP. Restart and check the startup log before resuming claims. Deleting the receipt or treating the guard as proof of payout can allow duplicate grants. A readable guard with a damaged receipt has [separate scoped handling](../hand-in-guard.md).

## Reproduction

Use Forge 14.23.5.2864, FTB Quests 1202.9.0.15, FTBLib 5.4.7.2 and Item Filters 1.0.4.2. Build the Forge 1.12.2 module and prepare the [disposable installation](../corrections/README.md) with its accepted EULA. Set JAVA_HOME to JDK 8. From `tools/forge-1.12.2`, run `bash compile-fixture.sh diagnostics` followed by `bash damage/run.sh`. The diagnostics fixture seeds the teams. Only the test server uses loopback port 25769.

## Results

The [three startup and reward extracts](trial.txt) include the SHA-256 digests of the production core, fixtures and dependencies. The broken startup reported EOF and the affected receipt UUID. A claim attempt on the completed checkbox produced zero XP, left the claim flag clear and delivered an operator-review message naming that UUID. The generic text refers to payment even for a native reward.

Only the verified original receipt was restored. The next startup backfilled a guard byte-for-byte identical to the original and reported zero blocking receipts. The completed checkbox remained unclaimed until the player tried again. Two consecutive claims then yielded seven XP total and one recorded claim.

## Background verification

[Repeat with the background loader](background.txt) used the same procedure on core `d7586c22`. The server kept the unrelated native claim unclaimed with zero XP and the player saw “Reward claim blocked. Ask an operator to check receipt” followed by the exact UUID. After restoration two claims produced seven XP total. The loader reported zero blockers. Repeated notifications during the same login are rate limited in the subsequent candidate.

## Final candidate

[Final fault and restore run](listed.txt) used core SHA-256 starting with `dbf8d652`. The background verifier reported the EOF and the claim attempt reported the same UUID to the player. The native claim stayed clear at zero XP. After restoring the original receipt and restarting, verification found zero blockers and the player received seven XP once.
