# Validation scope

## NeoForge 1.21.1 preview

This section covers the five-mod 0.0.1 preview. Tests use JDK 21, Gradle 8.14 and NeoForge 21.1.240. Integration builds consume the Maven Local publication of the core. The [fixture instructions](api.md) explain how to run the checks.

| Surface | Evidence |
|---|---|
| JVM tests | 8 core, 8 Create, 7 Mekanism, 6 AE2 and 7 Refined Storage |
| Standalone server | Real barrel, bread and stone filtering, repeated sampling, rejected competing binding and empty inventory, sequential processing, duplicate callback rejection, multiple links, area, radius, dimension and aggregation |
| Create | Real motor, 16 RPM millstone, wheat to flour, stress readings, shared kinetic identity and shutdown |
| Mekanism | Chemical tank replacement, two factory lanes, interrupted power and exact operation callbacks, QIO ownership, matrix formation and disassembly |
| Coexistence | All five Questweft projects in the same dedicated server, active AE2 and Refined Storage drives, three anchors across two networks, removal, progress clearing and unlinked barrel discovery in an FTB Chunks claim |
| Client | Native FTB editor with a transient task on Mesa llvmpipe, verified the title and controls and exited with Cancel |

These are focused checks. Game tests run on the test server with synthetic team data. They do not establish end-to-end multiplayer behavior. The editor fixture opens a temporary task without saving. No player authentication or live account is needed for these fixtures.

## Additional development builds

| Target | Local JVM tests | Game evidence |
|---|---:|---|
| Forge 1.12.2 | 19 | Core and the five-module development pack reached the title screen with FTB Utilities. Legacy Create reported a missing vertical framed glass texture. The Gradle daemon exited during client shutdown, so clean shutdown remains unverified. Runtime ownership and machine behavior remain unverified. |
| Forge 1.16.5 | 17 | Core client and five-module development pack reached title screen using software rendering. |
| Forge 1.20.1 | 33 | Seven server tests passed with all five modules, including transfer, unopened loot, sequential processing, drive removal, a 16 RPM motor and an empty Mekanism energy cube. |
| NeoForge 26.1.2 | 16 | Core barrel and Refined Storage controller lifecycle passed on separate GameTest servers. |
| NeoForge 26.2 | — | No stable FTB Quests, Library or Teams artifacts in the reviewed Maven indices. |

The 1.12.2 and 1.16.5 builds provide narrower integration task lists. Check each loader guide before importing a quest. Refined Storage is the only adapter with a verified stable upstream target on 26.1.2. Create and Mekanism lack qualifying releases and AE2 has prereleases only. Each runtime jar has a separately built Maven Local counterpart. CI configuration is proposed in [NsTut-CICD #1608](https://github.com/UpperMoon0/NsTut-CICD/pull/1608).

## Release blockers

* Remaining Minecraft ports and complete feature coverage, including compound conditions, contracts, rate objectives and general proxy identity.
* Automated crafting attribution under partial delivery, cancellation and retries. The current callbacks cover specific machine operations only.
* Optional extension acceptance, network topology changes, restart and reset persistence, large factories, multiplayer synchronization and editor save/reload.
* Central publication and promotion, verified downstream CI, live Jenkins reconciliation and a full release review.

Do not deploy to production worlds or publish as a stable release.
