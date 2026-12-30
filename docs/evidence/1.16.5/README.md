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
| #2 | [Receipt fences and recovery](receipts/README.md), [proxy denial](history/README.md), [two connected teams](loopback/README.md) and the operation tests below | Arbitrary opaque cross-mod proxy identities, claims changes, disband and rejoin with outstanding orders, simultaneous offline party changes and cross-server transitions |
| #3 | [Furnace cooking, gross movement and personal debit](workshop/README.md), [shared repeat payout](receipts/README.md#forced-termination-after-the-index-change) and [accounting replay](capacity/README.md) | End-to-end production chains across unrelated machines, full energy and fluid coverage and reset migration across every filter change |
| #4 | [Compound selection and real placement](one-minute/README.md), [payment item](payments/README.md), [history and permission feedback](history/README.md) | Exhaustive searchable recipe, chemical and structure controls, highlighting and desktop captures of every task family |
| #5 | [Separate Java provider](policy/README.md) and [scripted commits](workshop/README.md#a-real-script-callback) | Historical third-party binary matrix and interactive editing of every custom policy field |
| #6 | [Installed dedicated migration](installed/README.md), [two-client reload](one-minute/README.md) and [missing adapters](provider-matrix/README.md) | Final packaged client and integrated gameplay with each dependency permutation, larger parties, cross-server changes and full rollback matrix |
| #7 | [Accounting simulation and two measured TCP runs](capacity/README.md) | Multi-hour simultaneous transport and grid churn, attribution of every long tick and a full retained-object census |
| #8 | [Importable chapters and migration](../../../forge-1.16.5/examples/README.md) plus six chapters in one installation | Screenshot and field coverage for all remaining families and release copy review |

The integration reports separate machine measurements from unresolved provenance and lifecycle cases.

* [Create #2 and #3](https://github.com/UpperMoon0/Questweft-Create/blob/f67982b/docs/evidence/1.16.5/README.md) covers saw, crusher, millstone and two receiving tanks. Kinetic replacement, contraptions and the full probabilistic recipe matrix need further coverage.
* [Mekanism #2 and #3](https://github.com/UpperMoon0/Questweft-Mekanism/blob/d51b318/docs/evidence/1.16.5/README.md) covers a split miner drop, cross-chunk freight, QIO and formed reactor and turbine tests. Full chemical chains, sustained reactor supply, SPS provenance and transport rerouting remain open.
* [AE2 #2 and #3](https://github.com/UpperMoon0/Questweft-AE2/blob/f2aac02/docs/evidence/1.16.5/README.md) covers carrier-only tunnel counting, two separate CPU jobs and external supply. Live wireless sessions, tagged filters, external storage aliases and active CPU replacement remain open.
* [Refined Storage #2 and #3](https://github.com/UpperMoon0/Questweft-Refined-Storage/blob/050bacd/docs/evidence/1.16.5/README.md) covers separate internal and delivery commits, manual fulfillment, fluid transfer and rebuilt disk topology. Live wireless, NBT matching, active crafter replacement and arbitrary external aliases remain open.

Core #9 and #10 require coordination across ports and independent release review. These checks do not imply release approval.
