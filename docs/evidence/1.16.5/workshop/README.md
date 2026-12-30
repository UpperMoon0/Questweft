# First workshop on Forge 36.2.42

[Play the chapter](../../../../forge-1.16.5/examples/README.md#first-workshop) or inspect the [server log extract](events.txt), [first save](initial), [second save](restart) and [server hashes](mods.sha256). The two saved chapters and both team files matched byte for byte after restarting the JVM.

Run from the repository root with Java 21 for Gradle and JAVA8 set to a Java 8 home. Use a fresh output path and a Forge installation with the EULA accepted and the pinned FTB dependencies in mods.

```sh
python3 -B tools/forge-1.16.5/workshop/run.py /path/to/template /tmp/new-workshop
```

The [server fixture](../../../../tools/forge-1.16.5/workshop/Workshop.java) is compiled only in the disposable copy. It creates two deterministic offline FakePlayers. It executes the links and primary commands through Brigadier. A different team and a distant owner both failed to change the primary. Selecting the barrel nearby worked and persisted. A full barrel stopped the hopper. Two passes of three bread produced six gross movements. A blocked furnace reset the cooking timer. Two iron ingots matched two completed batches, then the still-lit idle furnace reported inactive. The compound required all three milestones.

The owner paid one bread through the personal payment method. Replaying the same UUID changed neither inventory nor progress. Paying the remaining two granted seven XP. All five owner tasks survived restart and the second team had zero progress. This run preceded the startup index change. It exercises normal saves, not interruption between player and team writes. See the [reconciliation steps](../../../../forge-1.16.5/README.md#hand-in-recovery-on-forge-1165) before retrying an uncertain payment.

## A real script callback

[Scripted run](scripted/events.txt) · [Mod hashes](scripted/mods.sha256) · [First save](scripted/initial) · [After restart](scripted/restart) · [Extra task](scripted/000000000072B020.snbt)

The optional test uses the unchanged example.jar from the [earlier provider build](../policy/README.md), KubeJS 1605 and Rhino. After building the provider, supply these three JARs in this order.

```sh
python3 -B tools/forge-1.16.5/workshop/run.py "$SERVER" "$NEW_OUTPUT" \
  "$PROVIDER_RESULTS/example.jar" "$KUBEJS" "$RHINO"
```

A disposable compactor uses two slots of the linked barrel. It consumes nine iron ingots per iron block. The fixture owns the debit and writes the result before calling a server-script listener. The [test bridge](../../../../tools/forge-1.16.5/workshop/WorkshopBridge.java) exposes only the registration hook. KubeJS refused a direct Java class lookup in an earlier attempt. No script permissions changed. The [script](../../../../tools/forge-1.16.5/workshop/machine.js) deliberately calls the [provider callback](../../../../tools/forge-1.16.5/policy/commits.js) twice with the same operation token.

Blocking the output slot left all 18 ingots and gave zero credit. Each successful compaction produced one block and counted once. The second operation ran in the same tick. Two units survived restart, with zero rival credit. Both scripts loaded on both boots. The script chapter is specific to this fixture. Players should import only the regular chapters. This test does not add a new barrel recipe to the release.
