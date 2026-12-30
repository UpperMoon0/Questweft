# First workshop on Forge 36.2.42

[Play the chapter](../../../../forge-1.16.5/examples/README.md#first-workshop) or inspect the [server log extract](events.txt), [first save](initial), [second save](restart) and [server hashes](mods.sha256). The two saved chapters and both team files matched byte for byte after restarting the JVM.

Run from the repository root with Java 21 for Gradle and JAVA8 set to a Java 8 home. Use a fresh output path and a Forge installation with the EULA accepted and the pinned FTB dependencies in mods.

```sh
python3 -B tools/forge-1.16.5/workshop/run.py /path/to/template /tmp/new-workshop
```

The [server fixture](../../../../tools/forge-1.16.5/workshop/Workshop.java) is compiled only in the disposable copy. It creates two deterministic offline FakePlayers. It executes the links and primary commands through Brigadier. A different team and a distant owner both failed to change the primary. Selecting the barrel nearby worked and persisted. A full barrel stopped the hopper. Two passes of three bread produced six gross movements. A blocked furnace reset the cooking timer. Two iron ingots matched two completed batches, then the still-lit idle furnace reported inactive. The compound required all three milestones.

The owner paid one bread through the personal payment method. Replaying the same UUID changed neither inventory nor progress. Paying the remaining two granted seven XP. All five owner tasks survived restart and the second team had zero progress. This run preceded the startup index change. It exercises normal saves, not interruption between player and team writes. See the [reconciliation steps](../../../../forge-1.16.5/README.md#hand-in-recovery-on-forge-1165) before retrying an uncertain payment.
