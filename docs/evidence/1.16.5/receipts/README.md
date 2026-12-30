# Receipt recovery and event validation on Forge 36.2.42

The [three dedicated server boots](startup.txt) used separate Java 8 processes, a 1,600 MiB heap, two active processors, loopback networking and [these server binaries](mods.sha256). The disposable core includes [one probe](../../../../tools/forge-1.16.5/receipts/Probe.java). From the repository root, set JAVA8 to a JDK 8 directory and use a Gradle JDK with the dependencies cached.

```sh
python3 -B tools/forge-1.16.5/receipts/run.py /path/to/forge-template /tmp/new-receipt-test
```

Each history contains a v1 receipt and a pending guard per operation. The [seed generator](../../../../tools/forge-1.16.5/receipts/seed.py) creates 90% settled and 10% debited operations with separate payers and teams. The server reads this disk state on startup before players join. These are synthetic histories on a warm filesystem. No player data or receipt index carries over in memory.

| Operations | Startup preparation | First native XP claim | First personal hand-in |
| ---: | ---: | ---: | ---: |
| 10,000 | 300.636 ms | 1.032 ms | 21.196 ms |
| 100,000 | 2438.181 ms | 2.233 ms | 40.293 ms |

The probe times the whole FTB claim and the payment method including the player checkpoint. One sample per size does not establish a worst-case limit. Both first calls individually fit 50 ms. Synchronous saves still consume tick time. Startup scans are linear. Conflict checks use separate task indexes by team and payer and retain only unresolved fences. New operations still check their UUID files directly. The operator listing deliberately rescans disk and should be run during maintenance on large worlds.

## Recovery

A third boot had one unguarded receipt truncated inside a UUID. The log named the file before gameplay. The unrelated native XP claim was refused with an explicit player warning. FTB recorded no claim, XP stayed at zero and the hand-in left all three bread intact. With no trusted identity, the mod cannot exclude reuse of a former reward ID. It suspends all FTB claims and hand-ins for that server lifetime. Stop the server, preserve the evidence, restore matching receipts, guards, players and FTB saves from a verified backup and restart. Do not delete the damaged record or retry with a new UUID. A valid guard limits a damaged receipt to conflicts with its original task and team or payer. See [operator recovery](../../../../forge-1.16.5/README.md#hand-in-recovery-on-forge-1165).

## Fluid and output identity

The test used an unfiltered fluid task. Null, empty, missing namespace, empty namespace, malformed, empty-fluid and unregistered IDs earned zero. Correcting the same token to minecraft:water credited 100 mB, replay credited zero and a distinct token completed the 200 mB goal. Use canonical registered IDs and report only committed production.

For machines with several distinct outputs, create one operation object per commit. Use Processing.part(operation) once per distinct output and reuse that part for retries. Report the processing event with the parent token. All parts share the owner and the eligibility snapshot taken before completion. Two views of the same result must reuse the same part. Never split a hand-in. These identities last one server tick. A later operation in the same tick can satisfy newly unlocked objectives.

A recovery attempt now checks the same startup suspension before reading a player's pending receipt, including quests with no rewards. The regression creates a valid pending operation alongside the torn record. New claims, new offers and recovery all return the same startup failure. The pending stage remains unchanged and operators can still inspect the original receipt. A fresh journal after an independently verified repair can prepare again.
