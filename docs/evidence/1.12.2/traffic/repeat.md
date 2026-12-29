# Repeatable shared hand-ins on Forge 1.12.2

[Questweft #6](https://github.com/UpperMoon0/Questweft/issues/6) · FTB Quests 1202.9.0.15, FTBLib 5.4.7.2, Forge 14.23.5.2864, Java 8u514. The two dedicated-server worlds started empty and each ran through three separate JVMs. Only the production core, its pinned required dependencies and the test fixtures were installed. The fixtures use deterministic server-side identities with no client connection. The [two-client trial](README.md#concurrent-clients) separately covers connected play.

The [manual run](repeat-manual.txt) used the intermediate c0240c56 JAR and a Forge FakePlayer. WeftA started with eight bread. Payment of three persisted through shutdown as a complete unclaimed quest. After 80 ticks with no player connected, the stored payment was unchanged. Another offer before the claim failed. The first shared claim gave seven XP and reset progress to zero. A duplicate claim did nothing. The same server tick accepted a fresh payment UUID for three more bread. Its claim raised XP to 14. The second restart replayed both payment IDs and attempted another claim.

The [automatic run](repeat-auto.txt) used the revised 094c488f JAR. A server-side EntityPlayerMP represented the FTBLib member during payment because FTBLib excludes Forge FakePlayer from automatic rewards. The fixture enabled NO_TOAST, preserving FTB's automatic claim path without a network connection. Each delivery had to give seven XP, consume three bread, reset the quest and leave no unresolved receipt before the call returned. Both restarts waited 80 ticks without connected players.

Both final independent audits require **two bread, 14 XP, zero task progress and no active claim**. The reader checks the saved player and team NBT plus the four settled receipts, payer IDs, checksums and guard files. There must be exactly two payment receipts and two shared XP receipts. The [fixture](../../../../tools/forge-1.12.2/traffic/repeat/RepeatServer.java) also checks the operation replay path and duplicate claims.

FTB Quests 1202.9.0.15 exposes a canRepeat flag. Its Quest.checkRepeatableQuests calls changeProgress with RESET immediately after the final claim. QuestData.setRewardClaimed invokes this check. This port provides no configurable delay there. The observed same-tick second manual order verifies that immediate reset behavior. Neither trial simulates a timed cooldown, arbitrary offline factory progress or an interrupted multi-reward payout.

## Reproduction

Use the pinned disposable installation from the [repairs trial](../corrections/README.md) and Java 8. The diagnostics fixture seeds deterministic FTBLib player and team files. The repairs marker disables its normal scenario. Build the desired production candidate in advance and set MODULE to the absolute Forge module path containing its compiled classes, reobfuscated JAR, classpath and mappings. The runner compiles only the separate test fixture. Loopback port 25763 must be free. From tools/forge-1.12.2 run each case separately and substitute its fresh directory in the audit.

```bash
bash traffic/repeat/run.sh
python3 traffic/repeat/audit.py diag-run.repeat.XXXXXX
AUTO=true bash traffic/repeat/run.sh
python3 traffic/repeat/audit.py diag-run.repeat.YYYYYY
```

The manual fixture ran before the optional automatic branch was added. Rebuilding the fixture changes its hash. The recorded logs identify all production and test binaries by SHA-256.
