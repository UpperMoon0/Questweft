# Dedicated hand-in recovery on Minecraft 26.1.2

This destructive fixture runs only in new local test worlds. The shell driver requires a fresh output directory, accepted EULA, loopback address and offline mode. It copies the installed server's mods, properties and EULA, and links its libraries. It compiles the server subscriber separately and adds it to the **disposable copy** of Questweft. Never distribute this copy or run the fixture in a regular save. Each deliberate interruption calls `Runtime.halt(71)` without a shutdown hook. Exit 72, a timeout, a missing marker or a failed assertion fails the run.

Use JDK 25, Python 3.10+, unzip, a local X display and an installed NeoForge 26.1.2.76 dedicated server. Install Questweft and its Refined Storage adapter 0.0.1, Refined Storage 3.5.0, FTB Library 26.1.2.13, Teams 26.1.2.5 and Quests 26.1.2.10. Set `server-ip=127.0.0.1`, `online-mode=false`, `level-type=minecraft:flat`, `level-seed=20261229`, `spawn-protection=0`, `view-distance=3` and `simulation-distance=3`. The driver replaces the existing `server-port` setting with 25701. Keep that port free.

Run from this directory. The first line from prepare.sh is an absolute path to the temporary development profile. It requires the same Gradle dependencies and assets as the core client. The temporary build disables packaging.

```sh
bash prepare.sh --no-daemon > profile.log
export CLIENT_PROFILE=$(head -1 profile.log)
cases=(claim split before removed credited xp party)
bash run.sh /absolute/path/to/installed/server /absolute/path/to/new/output "${cases[@]}" > run.log
python3 audit.py /absolute/path/to/new/output "${cases[@]}"
python3 -B evidence.py --exits run.log /absolute/path/to/new/output "${cases[@]}"
```

For the offline route used in [the recorded run](results.txt), use an existing core development profile with a captured runClient.json, generated for this same version by prepare.sh or the [packet fixture](../packet-load-26.1.2/). Replace the first two commands above with the following. The original profile supplies the runtime classpath and asset paths. The helper replaces both mod folders with classes and resources from the supplied production core JAR in a new directory and compiles only RecoveryClient.java.

```sh
export CLIENT_PROFILE=/absolute/path/to/new/client-profile
python3 offline.py /absolute/path/to/existing/profile /absolute/path/to/core.jar "$CLIENT_PROFILE"
```

The Bash array above preserves the recorded execution order and connection numbers. Shorten it to run a subset. For a server-only smoke test, unset CLIENT_PROFILE. This uses server test players for every phase and omits network evidence. In this mode run only audit.py after run.sh. The separate evidence.py requires client replay responses.

## Run provenance

The [recorded evidence](results.txt) uses server and client core [20d309e](https://github.com/UpperMoon0/Questweft/commit/20d309e51c39203263291d97c47ee8715e34cf6c) and [adapter d9247da](https://github.com/UpperMoon0/Questweft-Refined-Storage/commit/d9247daafd239594a368efd8335d38eeff01fbea). The server ran with a 1900 MiB heap limit and client with 1750 MiB. Both used one active processor and tier-one compilation. Gradle attempted to refresh Mojang's version manifest in offline mode, so the run used offline.py with the existing 26.1.2 development runtime, an isolated class path for the test subscriber and production classes from the same server JAR. This tests local command replay, inventory, FTB progress and XP. It does not test paid accounts or external authentication.

## Expected ledgers

The ordinary cases start with the same survival FakePlayer WeftA, eight bread and zero personal units, team units and XP. The first process uses the fake player to inject precise failures in a native XP call or NeoForge save callback. The next two processes accept a real loopback development client under that same offline UUID. Each process loads the persisted quest, issues commands in player or console context, checks the receipt and tries an additional payment. The client sends the original request again and must observe five bread, three team units and seven XP at least 40 ticks later. The shared cases retain zero personal units. The personal cases finish with three. A second recovery must preserve all receipt fields and balances.

| Case | Interruption | Saved bread / personal / team / XP | Recovery |
| --- | --- | --- | --- |
| before | Journal started, inventory untouched | 8 / 0 / 0 / 0 | Void after checking balances, then pay with a fresh ID |
| xp | Personal XP granted in memory before player save | 8 / 0 / 0 / 0 | Same as before |
| removed | Player saved, journal still pending | 5 / 3 / 0 / 7 | Complete credit from the original durable marker |
| credited | Completed payment returned | 5 / 3 / 3 / 7 | Reject second payment |
| claim | Native team XP grant before player save | 5 / 0 / 3 / 0 | Verify no payout, void, claim once |
| split | Same grant after explicit player save, before FTB claim flag | 5 / 0 / 3 / 7 | Restore the missing FTB flag manually and settle without granting XP |

The party case uses three deterministic survival FakePlayers in a real FTB party and four server processes. Each starts with 12 bread and pays one then two units. Only the first finisher earns seven automatic team XP. The third player pays a separate three-unit order. A forced exit leaves the debit pending. The next process removes that offline player from the party, refuses recovery under the new team and completes it after rejoining. A third order forces another exit inside the FTB quest completion event after saving team progress, while the receipt is still DEBITED. After checking the ledger the console records settlement. Another process checks no second credit. Final bread counts must be 9, 9 and 3, with XP 7, 0 and 0.

The separate Python audit reads post-exit copies of compressed player NBT, FTB JSON5 and each checksummed receipt and guard. It reconstructs deterministic payment IDs and compares the exact player, team, quest, task, amount, prior progress and stage. FTB party IDs and native reward operation IDs vary between runs. See the [operator procedure](../../docs/orders.md) before handling actual ambiguous debits.
