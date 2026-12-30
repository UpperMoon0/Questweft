# Active storage orders on Forge 1.16.5

These dedicated server checks cover [Questweft #12](https://github.com/UpperMoon0/Questweft/issues/12), [AE2 #3](https://github.com/UpperMoon0/Questweft-AE2/issues/3) and [Refined Storage #3](https://github.com/UpperMoon0/Questweft-Refined-Storage/issues/3). See the separate [Create and Mekanism results](../machines.md). Use the [pinned dependencies and adapter commits](../editor.md).

## Setup

Use a disposable EULA-accepted Forge 36.2.42 template with the core prerequisites, AE2 8.4.7 and Refined Storage 1.9.18. The subscriber references both APIs even when only one network is built. Install just the matching adapter for each standalone case and both for the shared case. Omit the production core, Create and Mekanism. No clients connect. WeftA and WeftB use deterministic offline UUIDs. From the core checkout with a Gradle JVM and Corretto 8u514 toolchain, run

```sh
f=tools/forge-1.16.5/storage
d=$(mktemp -d)
bash "$f/build.sh" "$d/build" -Porg.gradle.java.installations.paths="$JAVA8"
for mode in rs ae2 both; do
  JAVA_TOOL_OPTIONS=-Dweft.keepTicket=true PATH="$JAVA8/bin:$PATH" bash "$f/run.sh" "$templates/$mode" "$d/build/disposable-only.jar" "$d/$mode" "$mode"
done
```

Each run begins with the target chunk absent and creates an obstructed barrel with 27 full slots. One ME cell holds eight logs for 64 sticks. The RS network receives one iron block for 81 nuggets. An online tick requires an active AE2 CPU cluster or an active RS crafter on a runnable network. Counters reset at JVM restart. Forced shutdown uses exit 73 after an explicit flush. The ledgers separate stored plus delivered output from the items actually delivered to the barrel. The fixture waits 40 ticks with output blocked and drives extra native exporter cycles after clearing the barrel.

## Results with the assembler disconnected

The [fixture](../../../../tools/forge-1.16.5/storage) uses production core c36f0ed. It delays connecting the molecular assembler until the pending CPU state is read back, retaining the target chunk ticket during the restart. This gives a repeatable checkpoint before dispatch. All six AE2 ledgers have the same CraftID before and after reconnect within each run and all eight logs still in the CPU. No cancellations or retries were necessary. The exports delivered the full output once without changing the credit.

| Run | Output after clearing the barrel | Owner / rival credits |
| --- | --- | --- |
| AE2 [control](ae2-control.json), [clean](ae2-clean.json), [forced](ae2-crash.json) | 64 sticks each | 1 / 0 |
| Both [control](both-control.json), [clean](both-clean.json), [forced](both-crash.json) | 64 sticks and 81 nuggets each | 2 / 0 |

Each matching .txt file contains the original CPU snapshots. See [AE2 binaries](ae2.sha256) and [shared binaries](both.sha256). Run `python3 -B tools/forge-1.16.5/storage/audit.py docs/evidence/1.16.5/storage` from the core checkout to verify all nine ledgers. The separate RS run below used the earlier fixture without a saved ticket.

## Interrupted assembler dispatch

A separate [failed run](assembler.txt) kept the chunk ticket across an exit and submitted AE2 before RS confirmed its asynchronous request. The saved CPU resumed busy. After 600 online ticks it still held seven logs and was waiting for four planks. It had no sticks and no credit. The test operator cancelled the stalled job. Only seven logs were available, so the fixture refused to submit another order. RS had completed 81 nuggets and received one credit. The rival received zero. A [saved chunk inspection and upstream source review](assembler-recovery.md) located the eighth oak log in slot 0 of the stalled assembler after cancellation. The original craft stalled. A separate copy recovered the input and completed one replacement order. There is no evidence of a completed AE2 job missing Questweft credit.

To exercise that boundary, apply [the fixture change](assembler.diff) in a disposable copy with `patch -d tools/forge-1.16.5/storage -p0 < docs/evidence/1.16.5/storage/assembler.diff`. Rebuild and run only `both crash` with `JAVA_TOOL_OPTIONS=-Dweft.keepTicket=true`. The failed run's [JAR hashes](assembler.sha256) identify the exact binaries. The production adapter never cancels or retries an order.

A [second failure](early.txt) requested a save immediately after submitting to the CPU, releasing the force ticket. The shared forced restart came up idle with zero logs available in ME storage, no AE2 output and zero AE2 credit. The fixture refused to resubmit. Use [this variation](early.diff) without the ticket option to exercise that timing. With the ticket retained this same fixture also [completed after a forced exit](early-ticket.json), while the clean restart stalled. The result depends on where the upstream assembler is in its cycle. See the [binary hashes](early.sha256). A clean standalone run at that boundary again stalled on four planks.

## Refined Storage only

Core 372e9b6 with the [early RS variant](rs.diff) verified the [control](rs-control.json), [clean stop](rs-clean.json) and [forced exit](rs-crash.json). The only installed Questweft adapter was 1b753d0. See [hashes](rs.sha256). Each run started unloaded and delivered 81 nuggets after the obstruction cleared, with exactly one owner credit and zero rival credit. To repeat this variant use the patch command above with rs.diff and the rs template. This variant waits one tick after requesting the job.
