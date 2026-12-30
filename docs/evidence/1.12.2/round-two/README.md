# Forge 1.12.2 review regression suite

The [dedicated trial](workshop.txt) runs the [extended bakery](../../../../tools/forge-1.12.2/workshop/Bakery.java) on the installed core with SHA-256 prefix 0515d43c. Use the [workshop setup](../workshop/README.md) and run `bash workshop/run.sh` from tools/forge-1.12.2. The extra five objectives are test fixtures. The six-task playable chapter is unchanged. [JVM results](core.txt) include the new event validation and filter tests.

## One operation, two event types

The fixture assigns both ALL_STARTED and ONE_STARTED to separate dependent tasks. Its parent needs two FE. Each operation generates one FE and consumes three. Both callbacks use the same object and both operations occur in one tick. Invalid generic counter and wrong-unit reports precede the typed evidence on each token.

| Operation | Parent | ALL_STARTED | ONE_STARTED | Already open |
| --- | ---: | ---: | ---: | ---: |
| First | 1 | 0 | 0 | 3 |
| Second | 2 | 3 | 3 | 6 |

Both dependents passed FTB's eligibility check after the first operation but gained no progress from it. Snapshotting before the first increment and before completion preserves the initial eligibility set. The mixed batch also checks completion prerequisites in both callback orders, duplicate reports, wildcard and byproduct totals. Native 1202.9.0.15 exposes the two STARTED modes through DependencyRequirement and Quest.canStartTasks.

Use Processing.record for single operations such as milling. It rejects resource quantities, efficiency, chemical changes and chain reports before reserving a token. Use ResourceEvents for actual item counts, mB, FE and conversions, and CommittedChain for paired stages. Direct quantity calls must agree with the evidence supplied. See [chemical and sibling filters](../processing-filters/README.md). Invalid saved filters remain visible for repair and cannot earn progress.

## Actual smelting across a lit restart

Two ore and two planks went into a cold linked furnace. The first JVM stopped at tick 220 with one physical ingot and one of two credited. The second JVM loaded the lit block with the same one ingot and one credit. At reload tick 205, the second smelt had finished with two physical ingots, two credits, a completed objective and zero rival credit. At tick 405 the furnace was cold and linked. The total remained two and the unfinished long hold had reset to zero. The fixture keeps the dedicated world ticking during this no-client trial.

[Reduced XP recovery](../reduced-xp/README.md), [repeat timing](../cooldown/README.md) and [proxy authorization](../ownership/README.md) have separate control and restart checks.

## Operator listing and verification shutdown

[ReceiptPageTest](../../../../forge-1.12.2/src/test/java/dev/nstut/questweft/ReceiptPageTest.java) starts with 45 entries created in reverse order, reopens the store and inserts an invalid filename after indexing. Pages use the ordered map and the last displayed UUID as an exclusive cursor. The test resolves each cursor before requesting the next page and checks all 45 rows. The command fetches 21 entries, prints at most 20 and obtains the total from the same index.

A client harness deadline interrupted a real 100,000-pair scan. The exception chain from closing the file channel was logged as a repair instruction on that build. The [subsequent build](installed-builds.txt) reports a cancelled verification when the world is stopping and the cause chain contains an interruption. No partial index is published. An EOF while stopping or an interrupted read during gameplay still produces the verification error. This change affects shutdown diagnostics only. The exception classification and pagination tests both passed.
