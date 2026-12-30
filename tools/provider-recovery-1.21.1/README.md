# Interrupted provider payment on NeoForge 1.21.1

Use JDK 21, Python 3.9+, a NeoForge 21.1.240 dedicated server installation
with accepted EULA and the FTB and Architectury versions listed in
[results.txt](results.txt). Put those FTB jars and that Architectury
version under the installation's `mods` directory alongside any other mods.
From this directory, pass the installation path, a packaged Questweft 0.0.1
jar and a **new** disposable path. Keep loopback port 25736 clear. Run only
one version at a time.

```sh
bash run.sh "$installed_server" "$packaged_core_jar" 1.21.1 "$new_output"
python3 -B audit.py "$new_output"
```

The driver creates a fixed-seed offline world and adds the tick subscriber
only to a disposable copy of the mod. The recorded core binary is the
`extbuild5` candidate identified by SHA-256 in the results. The driver uses the chapter in
[repeat-1.21.1](../repeat-1.21.1) with repeats and automatic claims disabled.
A NeoForge fake player has the offline UUID of WeftA. The provider is a test
callback using the public Processing.surrender API and a real, linked vanilla
barrel. This exercise covers the core API boundary without a machine mod,
a network client or a power failure. See also the [26.1.2 run](../provider-recovery-26.1.2).

## Four dedicated processes

* Step 0 removes one of eight bread, flushes the world and synchronously appends
  the operation UUID and new balance to an independent provider log. The
  callback throws before it reports success. The subscriber verifies PENDING
  and zero progress, then halts the JVM with exit 71 without a clean shutdown.
* Step 1 reloads the same barrel and team. Both a replay and a different
  operation are blocked before another callback. The player lacks permission
  to void the receipt. After checking the provider log, the harness restores
  one bread and checkpoints the reversal before the console marks the receipt
  VOID. The original UUID stays blocked. A separate purchase removes one bread
  and adds one of three required units. Its provider receipt remains CREDITED.
* Step 2 verifies the saved barrel, provider log and team progress and tries
  the same operation again. The console marks the purchase SETTLED. Opposite
  resolutions cannot change either terminal decision.
* Step 3 verifies both terminal decisions, replay rejection, no open receipts,
  seven bread and one credited unit after another restart. The order still has
  room to accept more bread, so quest completion cannot explain replay rejection.

The script stops on unexpected exits or missing markers. After each process
exits it snapshots the Anvil region, FTB team saves, journal and provider log.
The separate Python audit reads the barrel directly from chunk (0,0), checks
the FTB team and reward state, validates receipt and guard contents and CRCs,
and compares the ledger history at each checkpoint. It shares the NBT reader
with [recovery-26.1.2](../recovery-26.1.2/audit.py). Re-running the audit alone
does not start Minecraft.

## Operator decisions

Pause payments and preserve a consistent backup of the world, Questweft
journal, FTB data and provider storage and logs. Use `/questweft receipts`
and match the exact operation UUID, original team, task, item, quantity and
baseline to durable evidence on both sides, including rewards. Keep a case
open if the effects are ambiguous. Never retry an uncertain debit with a
fresh UUID.

Here the first durable removal had no credit. After checking for any previous
reversal, the simulated operator restores exactly one bread once, verifies
the saved balance and records `/questweft receipts <uuid> void`. For the
separate successful payment, the operator confirms both saved removal and
credit before recording `/questweft receipts <uuid> settled`. Neither command
moves inventory or edits team progress. These decisions require independent
evidence. A provider callback alone cannot establish atomicity across saves.

## Restore a complete cold backup

Use the stopped, successful output of the previous run as `$new_output`.
Keep that directory intact. Pass a packaged core jar and an unused destination.
The [recorded rollback](rollback.txt) uses core 35f4481 (extbuild8) for both
boots. The world was last saved by the extbuild5 fixture.

```sh
bash rollback.sh "$new_output" "$rollback_core_jar" 1.21.1 "$rollback_output"
python3 -B rollback_audit.py "$rollback_output"
```

The driver checks the paid snapshots first and copies the full stopped world,
configuration and external ledger into a cold backup. It checks a SHA-256
manifest against the source, the backup and each pre-boot copy. It keeps the
original and both test histories separate.

1. A new server loads the paid state and rejects both the settled and voided
   operation UUIDs. A new payment consumes a second bread. The branch closes
   with six bread, two units of progress and a new open provider receipt.
2. The driver moves the divergent files aside. It restores the complete cold
   backup to the same runtime path, including the provider ledger. A fresh
   JVM finds seven bread, one unit of progress, the earlier terminal decisions
   and no later receipt. Both historical UUIDs remain blocked.

The audit reads all three complete worlds and checks the original receipt
and guard bytes as well as FTB progress, inventory and provider log entries.
This intentionally discards post-backup changes from the restored timeline.
It cannot preserve a later UUID that no longer exists on disk. Never restore
just the journal or just the world against a newer external store. Stop writes
and reconcile any external effects outside the same backup before reopening
payments.
