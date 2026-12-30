# Team ownership and outstanding debits

On Forge 47.4.21, FTB Teams 2001.3.2 and Quests 2001.4.22 the [four dedicated launches](transfer.txt) exercised actual party operations. The core was aecc221, with the opt-in hand-in fixture. Three deterministic offline FakePlayers began with 12 bread each and zero XP. The server stopped abruptly twice in the player save callback, after inventory removal and before FTB credit. Both process exits had to be 71. Two normal exits followed.

1. C paid three for a personal order. The independent disk reader found nine bread and a pending receipt.
2. While C was offline, A transferred ownership to B and C left. Neither the payer in the solo team nor the new party owner could take the original payment. C rejoined and recovered exactly three units. A second interrupted payment, this time shared, left C with six bread.
3. B retained ownership after restart. All three left, invalidating the party. Recreating the same name with the same members produced a different UUID. The pending debit awarded neither team any shared progress. The fixture checked that an unauthorized resolution failed.
4. After verifying removal on disk and no shared credit in either team, the operator fixture returned three bread, saved C and voided the shared receipt. The fourth process retried both IDs. The journal had one settlement, one void and zero open operations. The players held 12, 12 and 9 bread. Only C had three personal units. No XP changed.

The reimbursement and void are separate external actions. On a real server stop further attempts, preserve a consistent backup and verify inventory, quest progress, reward effects and the operation ID first. A void alone does not refund anything. Record any compensation before using the operator command. If interrupted during reconciliation, check durable effects again before deciding whether anything remains unpaid. Do not repeat compensation automatically.

After accepting the Minecraft EULA run from the repository root with Java 17. Supply a new absolute directory. Keep other Gradle profiles out of this module's class output while restarting.

```sh
HAND_IN_EULA=true bash tools/forge-1.20.1/hand-in/run.sh "$unused" transfer
```

These are server-side transitions with offline profiles. See the separate [multiplayer runs](../clients.md) for network logins.
