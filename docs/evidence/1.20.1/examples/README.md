# The village bakery on Forge 1.20.1

## Install and play

Start with an empty pack on Forge 47.4.21, Java 17, Architectury 9.2.14, FTB Library 2001.2.13, FTB Teams 2001.3.2, FTB Quests 2001.4.22 and Questweft 0.0.1. Use matching mods on both sides. No machine adapters or scripts are needed. Back up the world and server config, stop the server and copy [weft_bakery.snbt](weft_bakery.snbt) into `config/ftbquests/quests/chapters/`. Keep its filename and don't import it twice. Check for colliding IDs beginning with `5A200100000000`. Start the server and open the chapter in FTB Quests.

1. Place two barrels in loaded chunks belonging to your team. Craft a linker with copper, redstone and a compass and use it once on each barrel. The first link is the primary terminal. Use `/questweft links` to check. For a new team an operator can instead use `/questweft bind Player x y z` on the first barrel and `/questweft add Player x y z` on the second. Bind replaces the whole previous list. Reusing the linker toggles one entry.
2. Put three loaves in one and five in the other. Wait for the two measurements and the compound milestone. The stock stays in the barrels. The two distinct barrel endpoints contribute one each. A shared physical store must not count twice.
3. In survival, hold four apples in your main hand and run `/questweft deliver 4`. The contract consumes them. The target is two batches of two. Ensure no other eligible contract requests the same apples. For recoverable automated submissions supply a fresh UUID after the amount, keep it and follow the [receipt guide](../README.md) on interruption.

The four quests are independent except that the third checks completion of the first two. Progress is a team milestone. This chapter grants no items or currency. Use an isolated copy to practice resets. Keep task IDs stable on upgrades. Changing an ID breaks the compound reference and disconnects progress. Convert short legacy IDs to sixteen-digit hexadecimal codes with leading zeros, update references together and verify uniqueness. Replace numeric item metadata with registry IDs from the target pack. Never copy a legacy world's binary save into an incompatible runtime.

For a full pack, [factory_goals.snbt](../submission/factory_goals.snbt) is a second importable chapter. Use the [matching adapters](../clients.md), bind the target required by each goal and use the [low and high examples](../submission/README.md). The [provider test](../provider/) shows what remains usable with Refined Storage absent. Do not remove mods from a production save to try this.

## Reproduce the import

Use a fresh disposable game directory with an accepted EULA. The commands stop if that path exists. Preserve any prior test directory by moving it elsewhere before running.

```bash
(
set -eu
run=forge-1.20.1/build/run-gameTestServer-core
test ! -e "$run"
mkdir -p "$run/config/ftbquests/quests/chapters"
echo eula=true > "$run/eula.txt"
cp docs/evidence/1.20.1/examples/weft_bakery.snbt "$run/config/ftbquests/quests/chapters/"
./gradlew -p forge-1.20.1 --max-workers=2 -Pacceptance -x downloadAssets runGameTestServer
)
```

The [server results](import.txt) cover FTB's disk loader, live barrel capabilities, linked team ownership, the compound calculation and a four-apple debit via the Java surrender callback with a repeated UUID. The provider test on the same server reports seven accepted items and 125 mB for a single token across two typed tasks. Counts, wrong fluids, zero amounts and duplicate callbacks cannot add credit to those tasks. The bakery test does not simulate a player typing a command. See the [two-client evidence](../clients.md) for player interactions.
