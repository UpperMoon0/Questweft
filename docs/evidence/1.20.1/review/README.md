# Forge 1.20.1 review regressions

Use the [pinned stack](../README.md) and Java 17. From the repository root run
`./gradlew -p forge-1.20.1 build`. The build passed 61 JVM tests including malformed filenames and unguarded EOF. For the [four server tests](game.txt), copy [the bakery](../examples/weft_bakery.snbt) into the disposable run's config/ftbquests/quests/chapters and run
`./gradlew -p forge-1.20.1 -Pacceptance runGameTestServer` after EULA acceptance. This capture preceded the final directory error hardening. [Packaged checks](replay.txt) used tools/replay-hand-ins.sh and tools/replay-jar.sh with --uuid-only for the latter.

* Use a single operation object across callbacks in a tick. The first progress transition can unlock a started dependency. Completing can unlock another. Both paths snapshot eligibility before mutation. In each case an already-open task counted 7 then 14 while its dependent counted 0 then 7. Replaying the batch gave no extra credit.
* ResourceEvents.fluidProduced resolves the fluid registry before token reservation. Empty, malformed and missing fluids failed. Correcting to water gave 500 mB once. Hand-in previews require a canonical registered item other than air, with the later nonempty item picker taking precedence.
* [Automatic team XP](../auto-repeat/README.md) must have durable payout proof, no outstanding auto rewards, zero remaining task progress and exactly one completion increment on disk and in memory to settle a reset payment.
* Sided inventory wrappers resolve to the same underlying container via the inv field. Forge 47.4.21 sources under net/minecraftforge/items/wrapper show that SidedInvWrapper holds one Container while CombinedInvWrapper concatenates multiple handlers. A union may partially overlap another view, so ambiguous unions are refused. Integrations must expose reliable identities for their own proxies.

## Restart cost

Run `bash tools/forge-1.20.1/receipts/run.sh` with Java 17. Each size starts with a separate seed JVM, checksummed guard and receipt pairs, 95% settled, and a new JVM with a 512 MiB heap and one active processor. To repeat on those files use the printed directory as D and run for each N:

```sh
java -Xmx512m -XX:ActiveProcessorCount=1 -cp "$D" dev.nstut.questweft.ReceiptLoad restart "$D/$N" "$N"
```

Use the current harness with random operation IDs for retries. The initial [fresh run](fresh.txt) used sequential new IDs. The [saved directory run](restart.txt) used random IDs on those same files with two extra settled operations per directory, under concurrent Forge load. These measurements preceded the filename check. They measure journal calls alone, including forced durable writes, excluding player and team saves.

| Input | Pairs | Startup s | First XP lookup ms | XP total ms | Hand-in lookup ms | Hand-in total ms |
|---|---:|---:|---:|---:|---:|---:|
| Fresh | 10k | 2.54 | 0.079 | 236 | 0.011 | 28 |
| Fresh | 100k | 18.55 | 0.054 | 2803 | 0.008 | 173 |
| Saved | 10k | 11.73 | 0.022 | 20 | 0.004 | 52 |
| Saved | 100k | 116.71 | 0.031 | 38 | 0.005 | 30 |

ServerAboutToStartEvent prepares the index before gameplay. Only unresolved fences remain in the lookup maps. The operator listing still reads the directory, so schedule it during maintenance. Allow startup time proportional to receipt history. Synchronous durability can still exceed a tick under storage pressure. Preserve all receipts. A verified guard isolates damage to that transaction. If identity is unknowable, hand-ins and native reward claims pause globally with a server error and player notice. Stop the server, restore a consistent backup and restart. Never remove a receipt to bypass a fence.
