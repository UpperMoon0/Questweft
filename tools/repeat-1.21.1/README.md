# Repeatable shared hand-ins

Run on Linux against the matching installed NeoForge server with its libraries, accepted eula.txt and pinned FTB dependencies in mods. Include Architectury on 1.21.1. Supply the packaged 0.0.1 core separately. Select JDK 21 for NeoForge 21.1.240 or JDK 25 for [NeoForge 26.1.2.76](../repeat-26.1.2/). Use absolute paths, a new output directory, a free loopback port 25734 and Python 3 with assertions enabled.

```sh
bash run.sh "$installed_server" "$core_jar" 1.21.1 "$new_output"
python3 -B audit.py "$new_output"
```

The driver adds only the compiled Repeat subscriber and its member class to a disposable copy of the core jar. It records the original input hashes before doing so. It starts five separate offline dedicated JVMs. After the second payment cycle the driver copies the stopped world to test manual and automatic claims independently. Each JVM exits before the next starts. Logs, input hashes and snapshots remain in the output directory. The final command independently rechecks all five snapshots and also runs at the end of the driver.

Two deterministic offline NeoForge FakePlayers share a real FTB party. The server processes competing commands sequentially within one tick, as it does for player commands. This test does not open network clients.

1. First attempt a provider payment without a player, an automatic individual XP reward, and an automatic team level reward. Each must be refused before any debit or receipt. Restore the native team XP reward. WeftA supplies one bread and WeftB supplies two. FTB auto-claims the native shared seven-XP reward, increments the completion count once and resets progress. Both members replay the final operation ID.
2. Reload the world. Replay the first final operation from both members. Reverse the payers for the second cycle with fresh IDs and replay its final operation. Both players must now have nine bread and seven XP. All four payment and two reward receipts must be settled.
3. Reload again and replay the last operation. Reduce the next XP grant from seven to two using the NeoForge XP event. Even though FTB increments the count and resets, the payment must stay CREDITED and the grant PENDING. A fresh teammate submission must cause no debit.
4. On the copy from step 2, disable automatic claiming. Submit a full payment and verify its settlement. Reduce the manual team grant from seven XP to two. The reward alone must remain PENDING. Try new operation IDs from the payer and teammate. Neither may debit.
5. Restart the copy and retry both players. Remove the reward from the quest and retry again. The outstanding claim must still block the order even after its reward disappears.

[Recorded results](results.txt) include the commands' observed effects and a separate audit of player NBT, FTB team data, receipts, CRCs and guards. The audit also checks that older receipts kept their original contents.
