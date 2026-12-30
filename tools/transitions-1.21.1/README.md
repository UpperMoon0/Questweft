# Team changes with unfinished orders

Use an installed NeoForge 21.1.240 dedicated server with matching FTB Library, FTB Quests, FTB Teams and Architectury jars, an accepted EULA and JDK 21. For [26.1.2](../transitions-26.1.2/) use its corresponding dependencies. The default Gradle cache must contain the pinned FTB Chunks jar. Run in this directory with Python 3 assertions enabled, absolute paths and a new output directory. Reserve loopback port 25735.

```sh
bash run.sh "$installed_server" "$packaged_core_jar" 1.21.1 "$new_output"
python3 -B audit.py "$new_output"
```

The driver starts four separate offline dedicated processes in order. It uses a fresh disposable world, links the server libraries, and adds only the test subscriber and its player class to a copy of the packaged core. The original jar hashes appear in [results](results.txt). Keep the test copy private. Each phase shuts down cleanly before the driver saves a snapshot. The final independent disk audit also runs automatically.

Five deterministic NeoForge FakePlayers use offline UUIDs for WeftA through WeftE. A through D form an FTB party. E is a rival. The test initializes FTB Chunks member limits because test players do not make ordinary network logins. It exercises actual FTB Teams membership and ownership, FTB Chunks claim changes, server commands, rewards and disk persistence. Competing submissions and claims are serialized in the same server tick. These players do not represent connected clients. See also the [installed TCP switch checks](../../docs/evidence/1.21.1/installed/#switching-dedicated-servers).

1. C starts a personal order, A starts a shared order and transfers party ownership to B. Unclaim the terminal chunk and let E claim it. The old party's terminal and E's unlinked terminal must both refuse payment. Return the claim to the party.
2. After restart, omit C's login and player load. Remove C from the party, let D advance the shared order to two of three, then rejoin C while offline. Release the chunk, disband the party and test the former link. Explicitly release the old binding. Re-form under B with a new party UUID and bind the newly claimed terminal. FTB starts this new team's milestones at zero. Prior payments belong to the dissolved party. They are neither refunded nor transferred. C's personal file must remain byte-identical.
3. Reload all five players. Replay old operation IDs against the new team. C still has one personal unit and finishes with two more. B's own unit remains independent. D and A compete to supply three bread. Only D pays. A, B and D claim the same native shared reward. Only A receives seven XP.
4. Restart, replay the original payments and claims, and let B finish the personal order independently of C. C and B each receive five XP once. E remains at twelve bread and zero XP.

The audit verifies player NBT, party owner and membership, active FTB team progress, unchanged earlier operations, and receipt and guard checksums. The [repeat test](../repeat-1.21.1/) covers unresolved XP receipts and the [recovery fixture](../hand-in-server/) covers interrupted payments separately.

Both runs used the respective packaged cores tested in the [repeat receipt run](../repeat-1.21.1/results.txt) and [26.1.2 counterpart](../repeat-26.1.2/results.txt) with the payment checks in ccceec3. Our initial 1.21.1 test had no member claim allowance because the login events were absent. After initializing that allowance, each server exercised actual claim and unclaim calls. The offline servers logged unreachable online services. Neither run used account authentication.
