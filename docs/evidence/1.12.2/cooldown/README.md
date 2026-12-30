# Repeat orders and clock boundaries on Forge 1.12.2

**A new order can start immediately after a verified final reward claim.** The [pinned FTB Quests 1202.9.0.15 bytecode](upstream.txt) shows `QuestData.setRewardClaimed` invoking `Quest.checkRepeatableQuests` at bytecode offset 27 for the team path. That method checks `canRepeat`, returns at offset 48 if any reward is still unclaimed, and invokes `changeProgress(RESET)` at offsets 52–57. The reset path reads no timer. The matching cooldown field on `QuestFile` is for emergency items. The legacy port has no native timed repeat delay. A pack requiring a positive delay needs a separate gate.

## Server trial

The [fixture](../../../../tools/forge-1.12.2/cooldown/RepeatTrial.java) uses two JVMs and one disposable world. WeftA and WeftC are deterministic Forge FakePlayers on alpha. Rival must remain at zero. There are no TCP clients. Server actions execute serially, including competing claims within the same tick. See also the [single-reward manual and automatic trials](../traffic/repeat.md).

1. The players contribute one and two bread to the same three-unit order. WeftC claims the first shared XP reward. WeftA's duplicate attempt grants nothing. A new payment fails while a second reward remains.
2. A linked chest in chunk 256,256 receives a four-unit throughput report. The server unloads that chunk. A report from its detached tile and an attempted payment earn no credit and leave the chunk unloaded. The server stops with the first reward claimed and four units in the window.
3. The next server checks the saved claim, progress and unloaded chunk. The fixture explicitly loads the chunk at tick 21. WeftA claims the last reward, pays for a second order that tick and claims in reverse order with WeftC. Both players finish with eight XP. Replaying the payment changes neither inventory.
4. A synthetic committed movement of three units exercises the restored 100-tick window. The expected sum is seven. Rewinding the total game clock by five ticks invalidates that history. A new two-unit report must remain at age 99 and expire at age 100. A manual FTB reset must discard the next three units before another single-unit report.

The trial uses actual FTB reward claims and persistence. Throughput reports come from the test extension, without a hopper. The first fixture attempted to change total time through a method absent on the dedicated server and stopped after the second payout. The rerun used `WorldInfo.setWorldTotalTime` in a new world.

## Reproduction

Use Java 8u514, Forge 14.23.5.2864, FTBLib 5.4.7.2, FTB Quests file 3156637 and Item Filters 1.0.4.2. Prepare the [disposable installation](../corrections/README.md) and build the Forge 1.12.2 module. Set JAVA_HOME to the JDK directory. From `tools/forge-1.12.2`, with port 25770 available, run the commands below. MODULE optionally points to a separate built candidate. The runner prints its new directory on the first line.

```bash
bash cooldown/inspect.sh
bash cooldown/run.sh > cooldown-run.log
python3 cooldown/audit.py "$(head -1 cooldown-run.log)"
```

The [independent Python audit](../../../../tools/forge-1.12.2/cooldown/audit.py) passed all ten checkpoints. The [results](trial.txt) include candidate dbf8d652 and all JAR hashes. Final player files retained two and four bread and eight XP each. Alpha retained only one fresh throughput unit, rival retained none, and neither had an active team claim. All three payment and four XP receipts had valid CRCs and terminal SETTLED states.
