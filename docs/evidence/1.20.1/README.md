# Forge 1.20.1 verification

The implementation starts at [62194d6](https://github.com/UpperMoon0/Questweft/commit/62194d6). It ports the receipt checks through 903cd25 and editor and diagnostic behavior through cf1f1ff. Use Java 17, the repository Gradle 8.14 wrapper and the [pinned Forge module](../../../forge-1.20.1/build.gradle). Local checks used Corretto 17.0.21.1, Forge 47.4.21, Architectury 9.2.14, FTB Library 2001.2.13, Teams 2001.3.2 and Quests 2001.4.22.

## Current 0.0.1 review

See the [review regressions and pinned adapter evidence](review/README.md#adapter-regressions-on-the-reviewed-branches) for the miner batch, Generators restoration, SPS chemistry, basin selectors, disk percentages and CPU attribution.

| Scope | Evidence |
| --- | --- |
| #2 shared ownership and payments | [Gating, proxy identity and recovery](review/README.md), [claim transfers](review/claims.md), [party transfer and disbanding](review/transfer.md), [two automatic cycles](auto-repeat/README.md), [item and mixed payouts](review/items.md), [reduced manual XP](review/reduced.md), [dedicated first transactions](review/dedicated.md) |
| #3 operation and condition controls | [Committed quantities, linked routes, furnace and stock checks](review/combined-round3.txt) |
| #4 editor and feedback | [Blank chapter and cancel](menu/README.md), [native submission and restart](submission/README.md), [player diagnostics](diagnostics/README.md) |
| #5 providers and scripting | [Independent Forge mod](review/README.md#independent-extension), [scripted furnace](packaged/matrix/kiln.md), [earlier provider binary](review/README.md#combined-binaries-and-earlier-provider) |
| #6 installation and lifecycle | [installed gameplay](packaged/matrix/README.md), [installed mods and rollbacks](packaged/README.md), [missing provider](provider/README.md), [multiplayer](clients.md), [factory restarts](factory/README.md) |
| #7 performance | [Accounting](performance/README.md), [combined factories](performance/soak/README.md), [active export traffic](performance/traffic/README.md), [connected client JFR](performance/connected/README.md), [receipt pages](review/indexed.txt) |
| #8 pack setup | [Authoring guide](authoring.md), [importable bakery](examples/README.md) |

These are version-specific test records. Use the hashes and limitations in each report. Installed-world checks and some multiplayer and recovery runs use earlier preview builds. The two embedded load players do not substitute for WAN clients. Cross-server transfers, every possible opaque proxy, every GUI permutation and a capacity guarantee remain outside the demonstrated results.

## Hand-in recovery for #11

See the [dedicated restart results](hand-ins.md) and [independent ledger](hand-in-ledgers.txt).

Players can give an operation UUID to `/questweft deliver <amount> <uuid>` or `/questweft personal <task-hex> <amount> <uuid>`. Save that ID before payment. After interruption, reconnect and repeat the same command with the same ID. A saved player marker, matching terms, unchanged original team and task progress, and a pending receipt can allow the server to restore the milestone. Reusing a terminal ID cannot start a payment. Stop on an operator review message.

1. Suspend offers and payouts on the affected order. Back up the entire world, including `questweft/hand-ins`. Use `/questweft receipts` from the console or an account with permission level 2. Match operation, original team, player or provider, quest, task, item, amount and prior progress.
2. Compare the independent transaction record with player inventory, XP, ForgeData and FTB team SNBT. An integrated host uses the player record in level.dat. An external provider must prove removal independently. Never infer a debit from a pending receipt. Leave uncertain receipts open.
3. If there was no debit or the operation was fully reversed, acknowledge it with `/questweft receipts <uuid> void`. If any confirmed effect is missing, correct it once in the responsible system, verify all balances and record the correction before using `/questweft receipts <uuid> settled`. These commands only finalize a receipt. A second resolution has no effect.
4. For `shared_xp`, the task field is the reward ID and the prior value is the completion count. Forge FTB 2001 marks a claim before calling the reward and lacks the newer pre-claim event. Questweft journals before that mark and checks the saved XP delta and team claim or repeat count. If XP was paid and the claim disappeared, restore and save the original FTB claim before settling. Never void an uncertain payout. This guard covers native team XP on hand-in quests. Custom subclasses, item rewards and individual FTB claims are outside it.
5. Restart and repeat the listing. Keep all terminal receipts with the save to prevent replay. Restore a consistent backup if files are damaged.

## Packaged core checks

Run from the core repository root.

```sh
./gradlew -p forge-1.20.1 --max-workers=2 build
jar=forge-1.20.1/build/libs/questweft-forge-1.20.1-0.0.1.jar
bash tools/replay-hand-ins.sh "$jar"
bash tools/replay-jar.sh "$jar" --uuid-only
```

The build passed 49 JVM checks with zero skips, failures or errors. The journal subprocess exited with code 71 as requested. Separate reconciliation and verification processes passed. The UUID replay passed 10,000 player pairs, exclusive events and payment bounds. These checks exercise the packaged rules outside Minecraft.

## Built artifacts

Every row uses Minecraft 1.20.1, Forge 47.4.21 and MIT 0.0.1. The adapter builds consumed the local core JAR via a file-based Maven directory and `-PquestweftMaven=file:///absolute/path/to/local-artifacts`. No artifacts were uploaded. The [factory fixture](../../../tools/forge-1.20.1/factory-server/build.gradle) lists the dependency coordinates for each integration.

| Repository | Revision | JVM checks passed | SHA-256 of installed JAR |
| --- | --- | ---: | --- |
| Questweft | [62194d6](https://github.com/UpperMoon0/Questweft/commit/62194d6) | 49 | `bf0758791963f3fee6cd743594d270a6537e5ff6fd3eea166ea7ec1cf1208a1f` |
| Questweft-AE2 | [7935932](https://github.com/UpperMoon0/Questweft-AE2/commit/7935932) | 15 | `85d6259e0aa354b09063a8710f1eab6572bf24cc823f563809a64c3b0d59427b` |
| Questweft-Create | [da2ceb3](https://github.com/UpperMoon0/Questweft-Create/commit/da2ceb3) | 28 | `9487f0a543f10285cd8660fed79ceb0bccb4b04fab1469007065f56ecacaf76e` |
| Questweft-Mekanism | [44fa81a](https://github.com/UpperMoon0/Questweft-Mekanism/commit/44fa81a) | 18 | `f941b6a55489820158b30d68daa26724094009b0e3d0d4488a48b1b11990991b` |
| Questweft-Refined-Storage | [0e11dcf](https://github.com/UpperMoon0/Questweft-Refined-Storage/commit/0e11dcf) | 10 | `4c4a8d3a64ded9a3d43d516b5555a7a66f99c6b7026dbd8c02c2b46ffefda1e8` |

## Core GameTests

Run `./gradlew -p forge-1.20.1 -Pacceptance -x downloadAssets runGameTestServer` against a fresh disposable world. All four required tests passed. The run included the scope selector return-value refactor after 62194d6. The [log extract](core-game.txt) records the interrupted debit, host and guest saves, ownership checks, linked inventory behavior, streak grace and recirculation. The barrel test asserted an active subscription before pausing and verified its release after polling stopped. The unloaded target check used a distant chunk and verified it remained absent.

## Follow-up verification

The [client instructions](clients.md) and [packaged factory runs](factory/README.md) describe independent fixtures. Each factory result identifies its own seed and installed artifacts.

The two-client [run log](multiplayer.txt) records distinct synthetic UUIDs, an interrupted personal payment across reconnect, competing offers and claims, and a party split. Both player files contained three personal units. The non-operator saw [missing binding](hover/stock-link.png), [denial](hover/stock-denied.png), [measured zero](hover/stock-zero.png), [five units](hover/stock-5.png) and [three after the target edit](hover/stock-3.png). All captures are from the same client. Vanilla onboarding notices appear in the corner of the fresh profile. The run predates the addition of item units to the rolling rate text.

[aa24dd3](https://github.com/UpperMoon0/Questweft/commit/aa24dd3) passed 52 core JVM tests and the packaged journal and UUID replay suites. This includes the 1.21.1 updates through b435d07. The journal lists a damaged operation using the surviving guard. Its task, team and payer remain protected. A guard alone cannot establish whether a debit or reward was delivered. For a DAMAGED entry, stop payments, preserve the damaged files and restore a verified consistent backup before reconciliation. The resolution command requires the valid receipt.

## Editor checks for #13

The [full-pack client](editor/run.txt) reopened all seven creation callback results with matching previews. The checks covered stock, infrastructure, both network online flags, disk utilization, millstone speed and active smelting. The client rejected invalid drafts including absent resources and a flag threshold of 33 for a single source. The linked sum was valid. The exported stock task used 33 bread, 1,200 ticks and 100 ticks of grace. The separate layout example shows 128 bread on the north side and 40 ticks of grace. Compare [scale 2](editor/objective-2.png), [scale 3](editor/objective-3.png) and the [invalid numeric input](editor/invalid-number-3.png).

The rebuilt adapter revisions were [AE2 b21d2a7](https://github.com/UpperMoon0/Questweft-AE2/commit/b21d2a7), [Create 35e5da6](https://github.com/UpperMoon0/Questweft-Create/commit/35e5da6), [Mekanism f889138](https://github.com/UpperMoon0/Questweft-Mekanism/commit/f889138) and [Refined Storage c39f64e](https://github.com/UpperMoon0/Questweft-Refined-Storage/commit/c39f64e). Their 71 JVM tests and 52 core tests passed with no skips.

The [restart check](multiplayer.txt) used a copy of the completed two-client world. A fresh server found the saved 96-item objective and a new WeftB client showed 95/96 incomplete. Raising physical stock to 97 completed the task at 96/96.

See the [14 non-operator diagnostic captures and recorded transitions](diagnostics/README.md) for #14.

The [combined server checks](combined-game.txt) passed all eight required tests, including recovery from a lost primary link without erasing rolling output. The timing update through 20d309e uses matching clocks or tick units on both sides of the progress bar and omits the processing start marker. The server asserted that internal progress 8 of 10 displays as 7t of 9t, and progress 601 of 1201 as 0:30 of 1:00. The revised core passed 53 JVM tests and the packaged replays.

## Standalone adapter GameTests

Using f3f0d4b and the four adapter revisions above, all 11 [standalone tests](adapter-games.txt) passed in addition to the eight combined tests. From each adapter root, run `./gradlew -p forge-1.20.1 --max-workers=2 "-PquestweftMaven=$repo" -Pacceptance -x downloadAssets runGameTestServer` with the [staged artifacts](clients.md). Replace `-Pacceptance` with `-PcreateGameTests` for Create and add `-PwithGenerators` for Mekanism. Use a fresh flat world on loopback for each test. The Cloud runs used seed 1048576 with structure generation off.

For #13 see the [native blank-chapter submission, second player after full restart and fourteen sustained readings](submission/README.md).

The [missing-provider restart check](provider/README.md) compares the authored chapter and FTB progress with both Refined Storage jars removed and restored.

The [blank chapter mouse test](menu/README.md) exercises the task list, cancellation and a second placement. The [combined regression log](regression.txt) covers the provider and menu fixes with 55 core tests, both packaged replays and all eight integrated server tests. The earlier factory runs used the builds identified in their own evidence.
