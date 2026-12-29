# Two offline clients on Forge 1.16.5

This check covers parts of [#11](https://github.com/UpperMoon0/Questweft/issues/11), [#13](https://github.com/UpperMoon0/Questweft/issues/13) and [#14](https://github.com/UpperMoon0/Questweft/issues/14). Follow the [loopback instructions](../../../../tools/forge-1.16.5/loopback/README.md) with Forge 36.2.42, Java 8u514 and the dependencies in [server.sha256](server.sha256). The clients ran the mapped development build at 800 × 480 and GUI scale 2. The dedicated server loaded a reobfuscated Questweft 0.0.1 test JAR. Both clients used deterministic offline identities and separate game directories.

The first attempt on 372e9b6 failed in the server stock probe with NoSuchMethodError for DefaultedRegistry.func_212607_c. The rerun used the Forge registry fix in af1e1ae and the concurrent HandIns, HandInJournal and SharedClaims revisions identified by [source hashes](sources.sha256). The stock crossing run added test callbacks to the same production sources. Its [source hashes](crossing-sources.sha256) and [server hashes](crossing-server.sha256) identify that build. Only the injected fixture classes changed between the two successful builds.

## Edit, replay and restart

[Selected client and server lines](replay.txt) show WeftA reading 37 bread and WeftB reading five against a 64-item goal. WeftA changed the threshold to 96 using the FTB config group and edit message. Both clients received the new target and retained their own team's quantity. WeftA disconnected, rejoined while WeftB stayed connected, then both clients and the server restarted. The saved target and both readings survived.

WeftA sent the same one-unit command twice at each of the three stages. One debit out of six requests left four bread, one personal unit, one team unit, no rival credit and no XP. The independent disk audit confirmed one settled operation, the saved chapter and both player and team balances. The seven XP reward requires three units. This run covers a partial payment through clean restarts. It does not exercise an interrupted payout.

The fixture invokes the native FTB callbacks and network messages programmatically. The checks cover synchronized tooltip text and progress. They do not establish mouse interaction, layout, sustained timing or add-on behavior.

## Crossing the saved goal

[Selected lines from the second restart](threshold.txt) show the same goal on a disposable copy of the verified save. WeftB initially saw five bread, then 95 of 96 and the low-stock advice. Adding two bread completed the task on that client and the server. Progress stopped at 96. WeftA's task remained incomplete at 37. The disk audit read 37 and 97 bread respectively from the two saved barrel inventories. Both players' hand-in balances remained unchanged after another two requests with the original UUID.

The excerpts retain fixture and hand-in chat messages. Startup output and failed attempts to reach online account and update services were excluded. The runner restricts HTTP and HTTPS to a local dummy proxy and uses no account credentials.

## Protocol 4 repeat

The [repeat run](protocol-4.txt) used core 3a313fe with two mapped clients and a separate packaged Forge dedicated server. The runner completed both stages and both post-shutdown audits. The stock and payment ledgers matched the earlier runs. With five bread we saw 5 / 96 again on the second client after restart. At 95 bread that client saw the immediate reading and 40 of 40 ticks remaining on a second sustained objective. With 97 bread the immediate task completed at 96 and the sustained task completed after 40 ticks. The other player's values remained 37 and zero. The audit checked the saved 40 ticks separately from the clamped stock reading.

Before the first payment, server checks reported a mismatched dimension on the primary target for single and radius scopes. Two test events sent through the production API put two bread in a 20-tick rolling window. Detaching the barrel reported a missing link while preserving both events. Reattaching cleared the reason and restored a valid reading of two. These scripted events check the rolling task. Physical processing is covered in the [machine run](../machines.md).
