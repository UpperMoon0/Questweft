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

## Explicit linked stages

[Two server boots](chain/events.txt) loaded the separately compiled provider from the earlier script run without recompiling that binary. The server passed its original policy checks and the real KubeJS compaction callbacks. A separate Java fixture controlled two linked barrels, committed one oak log into four planks, transferred the actual stack, consumed all four and committed eight sticks. The [owner](chain/owner.snbt) kept eight and the [rival](chain/rival.snbt) zero after restart. This is a trusted integration transaction. It does not infer provenance from two independent inventory changes.

Call `CommittedChain.begin(first, token, input, produced)` immediately after stage one. Keep its nullable handle alongside the batch. Call `finish(second, consumed, output)` once after committing the second stage in the same server tick. Both machines must be explicitly linked to the same owner. The destination must also fall in the task scope. Use one stable root token. The fixture rejected forged reports through the quantity and recipe APIs, a second begin, a consumed handle, an altered intermediate tag, relinking, the same machine, another team and use in a later tick. Do not persist the handle or issue it from a simulated operation.

A task tag `questweft_sample_7` requested a seven-tick FTB submission interval on an instant stock goal. Supported overrides are 1 through 20. Missing, malformed and conflicting tags use the provider default. Duration goals always requested every tick. The test also round-tripped three stale filter strings through native disk and packet methods on seven processing types. Unsupported fields remain visible for repair and block credit until cleared. A changed rolling filter starts a distinct history. Reset the native task when repurposing a completed objective.

The [two-stage chapter](../../../../tools/forge-1.16.5/workshop/000000000072B030.snbt) needs a provider implementing both commits. The included workshop fixture supplies it for this example. Run the workshop commands above with the separate provider, KubeJS and Rhino to repeat.

## Removing script dependencies and editing an active window

Running the same workshop without optional arguments booted [core with only the FTB dependencies](chain/optional-absent/mods.sha256) twice. The [events](chain/optional-absent/events.txt) verify normal processing, the linked stages, reset behavior and the [restarted owner ledger](chain/optional-absent/owner.snbt). The Java example, Rhino and KubeJS were absent.

The fixture temporarily set the six-unit throughput task to a 200-tick window. It put three bread into the linked barrel and reported the committed stack through the provider API. Editing the output filter to apple and polling FTB cleared the live count. It inserted and reported two apples, then reset native progress. Restoring the bread filter and polling again did not recover the old three units. The original configuration was restored before the real hopper test. Each assertion also checked the rival. These are server-side configuration edits. The separate editor fixture covers native client sends.

The [release build and unit test report](chain/core-tests.txt) includes the new independent contract reference. A fixed seed generated 25,000 events each for ordinary and best-window orders. A separate list of committed events supplied the expected active sum after each tick. The comparison included repeated ticks, 60-tick gaps, rollback, reset, quota and width changes, the signed tick boundary and reloads every 37 operations. It checked the current value and the retained best separately. All 16 combinations of enabled, complete and two paid reward flags were checked at six times around the ten-second cooldown.
