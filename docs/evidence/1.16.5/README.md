# Forge 1.16.5 verification index

These checks concern the Forge 36.2.42 modules only. The [build sheet](editor.md) lists the pinned Minecraft dependencies. Use new disposable directories and keep all instrumented JARs separate from the five regular MIT 0.0.1 builds.

| Issue | Evidence | Boundary |
| --- | --- | --- |
| [#11](https://github.com/UpperMoon0/Questweft/issues/11) | [Nine interruption cases](../../../tools/forge-1.16.5/receipts/results.txt), [automatic XP](../../../tools/forge-1.16.5/receipts/automatic-results.txt), [command payer](../../../tools/forge-1.16.5/receipts/command.txt), [operator guide](../../../forge-1.16.5/README.md#hand-in-recovery-on-forge-1165) | Dedicated-server disk recovery uses offline FakePlayers. Actual reconnect and replay use the [two-client fixture](loopback/README.md). An uncertain external debit or reward requires review. |
| [#12](https://github.com/UpperMoon0/Questweft/issues/12) | [Millstone and smelting](machines.md), [AE2 and Refined Storage](storage/README.md) | Forced exits followed flushed checkpoints. A [dispatched AE2 input stalled in the assembler](storage/assembler-recovery.md). The [recovery copy](storage/assembler-recovery.md#recovery-on-a-copy) delivered 64 sticks and 81 nuggets with one credit each. |
| [#13](https://github.com/UpperMoon0/Questweft/issues/13) | [Nine one-minute objectives](author-nine/README.md), [five short goals](author/README.md), [editor controls](editor.md), [two-client persistence](loopback/README.md) | Automated mouse, text and FTB callbacks. [Stock placement and compact headings](proxy-layout/README.md) use a tall author window and an 800×480 reader. [Scrollable task menus](task-menu/README.md) cover placement, Cancel and Save at 800×480 and 1440×900. |
| [#14](https://github.com/UpperMoon0/Questweft/issues/14) | [Sixteen native tooltip captures](diagnostics/README.md), [visual review](diagnostics/visual-review.md), [proxy denial and recovery](proxy-layout/README.md), [two-team isolation](loopback/README.md) | The permissions exercise uses placement ownership. FTB Chunks and multiplayer reconnection for each broken provider were not tested. |
| [#15](https://github.com/UpperMoon0/Questweft/issues/15) | [Timing, profiles and cleanup](factory.md), [six two-client packet trials](packets/README.md) | Timing uses offline FakePlayers. Connected trials count Minecraft packets by direction and custom channel. AE2 and RS loaded without storage orders. |

Each result identifies its own tested revisions. Earlier screenshots and logs remain tied to those builds. Later validation changes are documented separately. The observation channel now uses protocol 4. Update core on both clients and server together, and build adapters against the matching core.

## Additional Forge 1.16.5 checks

* [Receipt startup and first claims, corruption recovery and corrected fluid events](receipts/README.md)
* [Core workshop with two teams and a restart](workshop/README.md)
* [Independent Java provider and optional KubeJS](policy/README.md)
* [One Minute Factory and compound editor checks](one-minute/README.md)
* [Playable chapters and migration notes](../../../forge-1.16.5/examples/README.md)
* [Accounting and two-client performance measurements](capacity/README.md)
* [Six chapters on the uninstrumented five-module dedicated server](installed/README.md)
* [Bounded hover history and access changes at 800×480](history/README.md)
* [Personal and shared payment editor validation](payments/README.md)

## Review scope for the 1.16.5 candidate

[Installed binaries, dependency hashes and test totals](installed/README.md#candidate-rerun) identify the combined server check. Each gameplay fixture lists its own binaries. Earlier instrumented runs and mapped clients use different hashes. The following boundaries remain relevant for independent review.

| Core issue | Verified here | Remaining acceptance work |
| --- | --- | --- |
| #2 | [Shared networks](storage/networks/README.md), [claims, ownership transfer, disband, reconnect and payment races](party/README.md), [edited rewards, startup fencing and operator recovery](receipts/README.md) | Concealed backing without an identity resolver, arbitrary proxy cycles and effects outside the journal require separate verification. |
| #3 | [Committed chains, cadence, saved filters, reset and recirculation](workshop/README.md), [repeat payout and cooldown](receipts/README.md) | Stage correlation needs a trusted provider. Inventory changes alone do not establish production. |
| #4 | [Searchable selectors and a standalone field](selectors/README.md), [native placement](one-minute/README.md), [payment and second-client debit](payments/README.md), [history and permission feedback](history/README.md) | The layout captures cover representative task families. |
| #5 | [Standalone provider and compatibility contract](policy/README.md), [Java and KubeJS commits, then a separate run without those dependencies](workshop/README.md) | The binary compatibility result covers the tested standalone provider. |
| #6 | [Installed migration and backup restoration](installed/README.md), [installed Forge client](installed/client/README.md), [integrated play](installed/integrated/README.md), [matching RS removal](installed/absent/README.md), [missing adapters](provider-matrix/README.md), [missing Generators](absence/README.md) | Restoring definitions cannot reverse missing Forge block mappings. |
| #7 | [Accounting replay, transport and grid churn with two clients](capacity/README.md) | Multi-hour behavior and a complete heap census remain unverified. |
| #8 | [Importable chapters and migration](../../../forge-1.16.5/examples/README.md) and [six simultaneous chapters](installed/README.md) | Use the matching integration for each provider. The linked-stage extension needs a provider carrying the batch handle. |

## Integration evidence

* [Create #2 and #3](https://github.com/UpperMoon0/Questweft-Create/blob/c18f5ec/docs/evidence/1.16.5/README.md) includes stress, bearing topology, multistage assembly, native random outputs, engine, fans, crafter and two-pass pumped flow.
* [Mekanism #2 and #3](https://github.com/UpperMoon0/Questweft-Mekanism/blob/7f4c14d/docs/evidence/1.16.5/README.md) includes assisted chemical debits, iron processing, fission cooling and shutdown, rerouting, loaded transmitters, changed and disabled FE conversion and [optional Generators removal](https://github.com/UpperMoon0/Questweft-Mekanism/tree/62b40ef/docs/evidence/1.16.5/generators-removal).
* [AE2 #2 and #3](https://github.com/UpperMoon0/Questweft-AE2/blob/0b85e58/docs/evidence/1.16.5/README.md) covers P2P, wireless, pattern keys, physical storage identity, split and merge, drive removal and active CPU and assembler replacement. Read the [assembler recovery note](storage/assembler-recovery.md) before restarting an active order.
* [Refined Storage #2 and #3](https://github.com/UpperMoon0/Questweft-Refined-Storage/blob/d4d3121/docs/evidence/1.16.5/README.md) covers disk NBT, wireless, live cable and drive replacement, late returns, same-output patterns and restored fluid buffers. Both storage integrations tested opposite halves of a double chest and both mods’ interface blocks. They also [reject shared Create tank ports](https://github.com/UpperMoon0/Questweft-AE2/blob/0b85e58/docs/evidence/1.16.5/shared-ports.md).

Core #9 and #10 require coordination across ports and independent release review. These checks do not imply release approval.
