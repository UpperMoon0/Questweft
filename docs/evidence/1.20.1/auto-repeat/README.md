# Forge 1.20.1 repeatable payment and automatic XP

A three-bread hand-in completed a repeatable quest with a seven-XP automatic team reward and zero cooldown. Each completion cleared both team progress and the native claim. The [captured checks](checks.txt) cover three dedicated JVMs on the same disposable save.

| Process | Offers | Bread A / B | XP A / B | Completions | Settled payment + XP receipts |
| --- | --- | --- | --- | --- | --- |
| First | ID 1 | 5 / 8 | 7 / 0 | 1 | 2 |
| Second | Retry ID 1, then ID 2 | 2 / 8 | 14 / 0 | 2 | 4 |
| Verify | Retry both IDs | 2 / 8 | 14 / 0 | 2 | 4 |

Each ID was submitted by WeftA, WeftB, WeftA and WeftB in that order during one server tick. The server serializes those commands. Both players are deterministic offline Forge FakePlayers on the same FTB team. The test covers competing offers for the same operation. Distinct IDs represent different purchases. No remote client was used.

The fixture checks completion count, cleared task progress, XP, both inventories and absence of pending receipts immediately after each command **before** trying a manual claim. The latter attempts must leave balances unchanged. Each restart also loads the players and team before any retry. After each shutdown, [audit.py](../../../../tools/forge-1.20.1/hand-in/audit.py) separately checks saved inventory and total XP, FTB counters, cleared claims, receipt checksums, amounts, team, player and settlement stages.

## Reproduction

Use Java 17 and Python 3 from the repository root. After accepting the Minecraft EULA, use an unused output path.

```sh
HAND_IN_EULA=true bash tools/forge-1.20.1/hand-in/run.sh /tmp/questweft-repeat-1201 repeat
```

The captured test compiled the production and fixture Java sources with Corretto 17.0.21.1 in an isolated copy. It reused the ForgeGradle server launcher and dependencies from an earlier hand-in run, binding loopback port 25789. The normal runner generates its own launcher and uses port 25681. Versions were Forge 47.4.21, Architectury 9.2.14, FTB Library 2001.2.13, Teams 2001.3.2 and Quests 2001.4.22. Offline service checks failed as expected.

## Regression check

The same test against [f35b04f](https://github.com/UpperMoon0/Questweft/commit/f35b04fd2259ee74e2eb1930f4413082cca65b81) failed on the first command before manual claims. The [server warning and receipt strings](baseline.txt) show the bread payment stuck at `CREDITED` while the linked team's shared XP receipt was already `SETTLED`. To reproduce, run the current fixture with that revision's Forge main sources and a new output directory.
