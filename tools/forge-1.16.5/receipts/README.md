# Forge 1.16.5 hand-in interruption checks

Use an isolated Forge 36.2.42 server with an accepted Minecraft EULA. Place the exact runtime JARs from the [Forge readme](../../../forge-1.16.5/README.md) in its `mods` directory, excluding optional FTB Chunks and Questweft. Use filenames starting with `architectury`, `ftb-library`, `ftb-quests`, `ftb-teams` and `item-filters` respectively.

From the Questweft checkout, use the normal Gradle JVM and a Java 8 toolchain for the build. The script copies only the module sources and build scripts into a new directory, adds the test-only subscriber there, then reobfuscates the disposable JAR. Never distribute or install it in a live world.

```bash
fixture=tools/forge-1.16.5/receipts
bash "$fixture/build.sh" /tmp/receipt-build -Porg.gradle.java.installations.paths="$JDK8"
PATH="$JDK8/bin:$PATH" bash "$fixture/run.sh" /path/to/server \
    /tmp/receipt-build/disposable-only.jar /tmp/receipt-results
python3 -B "$fixture/verify.py" /tmp/receipt-results/world-*
```

Use fresh directories. Append case names to select a subset. Each case runs one JVM at a time on loopback port 25681, with a distinct world and quest configuration. A forced exit (71), recovery (0) and repeat verification (0) must each pass an independent Python 3 check of the saved player NBT and FTB SNBT. Read the per-process logs and the `HAND_IN_DISK` lines on stdout. Initial balances are eight bread, zero personal and team progress, and zero XP. The offered three bread earn a single seven-XP payout.

After the final shutdown, `verify.py` checks each receipt's checksum, operation, player, team, quest, task, amount and stage against the expected payments and claims. It also checks the final balances again. Only the mismatch world should retain a pending receipt.

| Case | Crash boundary | Bread / personal / team / XP at crash |
| --- | --- | --- |
| before | Journal created before inventory changes | 8 / 0 / 0 / 0 |
| xp | Personal XP granted in memory before save | 8 / 0 / 0 / 0 |
| removed | Player saved before team credit | 5 / 3 / 0 / 7 |
| move | Same as removed, with party change on recovery | 5 / 3 / 0 / 7 |
| credited | Payment returned successfully | 5 / 3 / 3 / 7 |
| claim | Native shared payout in memory | 5 / 0 / 3 / 0 |
| split | Shared payout saved before FTB claim checkpoint | 5 / 0 / 3 / 7 |
| mismatch | Forge reduced payout, FTB claim saved | 5 / 0 / 3 / 3 |
| provider | External callback entered before known debit | 8 / 0 / 0 / 0 |

The fixture reads the saved balances before operator reconciliation. It voids known unpaid offers and retries with a fresh operation, restores provable milestones, and marks the verified split payout claimed without repeating the XP grant. All ordinary scenarios finish with five bread, three team units and seven XP. The deliberately reduced payout must stay open for operator review, block renewal and preserve three XP across both restarts.

The provider case has no XP reward. It halts inside the public surrender callback, before removal. The unresolved offer must block another provider and a player. The server command dispatcher must allow the console to list and void the receipt and reject both operations for WeftB at permission level zero. Only after the void can a new player delivery take three bread and credit the task. Repeated resolution must fail.

The identities are Forge FakePlayers using deterministic offline UUIDs for WeftA and WeftB. The fixture uses the server player-list save and load methods and direct FTB TeamData calls. It does not simulate a network login. A new player save or XP balance alone cannot establish the origin of a payment on a live server.
