# Changelog

## 0.0.1 · Unreleased

- Added a cooking progress check and two [Forge 1.16.5 chapters](forge-1.16.5/examples/README.md). A lit but blocked furnace breaks the cooking timer.

- Added [NeoForge workshop chapters](examples/README.md#play-five-quests-on-neoforge) with a separate Java condition provider and optional KubeJS examples.

- Added Forge 1.20.1 recipe ingredient counting and fluid job tracking. Forge 1.20.1 and NeoForge now support lit furnace conditions, localized metric displays and committed output batches. Added typed item and fluid quantities on Forge 1.20.1. See the [provider guide](docs/api.md).

- Included the quest book logo and MIT license in each runtime JAR.

- Preserved inactive adapter definitions through [isolated Forge 1.16.5 saves](docs/evidence/1.16.5/provider-matrix/README.md).
- Added [NeoForge provider methods](docs/api.md#output-only-providers-on-forge-1201-and-neoforge-1211-and-2612) for item quantities, fluid volumes and completed jobs.

- Added a [workshop chapter](examples/README.md) for each supported quest book format, with migration steps and team checks.

- Added personal hand-ins on all five versions. Players can check their own receipt, contribute after another member finishes and earn a one-time XP payout.

- Bound each operation token to one team per tick. Exclusive payments now prevent reuse by other event types and reject nested reports during consumption.
- Added stock identity registration for shared inventory, fluid and energy views. Conflicting quantities and unauthorized remote backing blocks invalidate the aggregate.
- Fixed non-operator access to personal Questweft commands on Forge 1.12.2. Link administration still requires level two.

- Added exclusive player hand-ins, order status and retained rolling peaks on every build. The legacy ports also support the exclusive provider API. The processing task packet now carries a best-window flag. Update clients and servers together.

- Fixed same-tick removal of a linked target on 1.16.5 and later. Incomplete links make the reading unavailable. NeoForge 1.21.1 also shares identical instantaneous stock totals within a tick.
- Added native item and block selection and optional KubeJS event bindings on all targets. Added minutes and seconds for timed progress from 1.16.5, plus fluid stock selection from 1.20.1.

- Added consecutive interval quotas for operation and resource contracts, plus an optional KubeJS startup script. Update client and server together.
- Added sustained rolling quotas to processing orders on all five ports. Back up worlds before downgrading. Update the server and all clients together.
- Added hopper push throughput, furnace production and five provider-driven resource tasks with quantity-aware rolling progress across all five builds.

- Added persisted rolling operations, grace periods for observed threshold misses and sided stock filters on all core targets. Upgrade the server and all clients together.
- Added [migration and operating instructions](docs/pack-guide.md) and a [feature matrix](docs/parity.md).

- Added a Forge 1.12.2 event provider API, rolling operation windows, contract batches and compound objectives across all five core targets.

- Added bound team targets, stock and infrastructure measurements, consecutive tick conditions and a processing event API for NeoForge 1.21.1.
- Added team linking, detection scopes and shared measurement identity for NeoForge 1.21.1.
- Added experimental ports for Forge 1.12.2, 1.16.5 and 1.20.1 and NeoForge 26.1.2. See the version guides for task differences.
