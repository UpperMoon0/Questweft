# Forge 1.12.2 verification

Current results are in the [workshop](workshop/README.md), [receipt timings](receipts/README.md) and [recovery trial](damage/README.md). The revision table below records an earlier checkpoint. See the [module guide](../../../forge-1.12.2/README.md) for the playable chapter.

This directory covers [Questweft #10](https://github.com/UpperMoon0/Questweft/issues/10) follow-ups on Minecraft 1.12.2, Forge 14.23.5.2864 and Java 8. The individual reports identify the earlier checkpoints used in each run. The five production builds used MIT 0.0.1 and the revisions below. The editor and server fixtures stay outside the production JARs.

| Project | Production revision | Tests passed |
| --- | --- | ---: |
| [Core](https://github.com/UpperMoon0/Questweft/commit/a58a10b9b610ac41bec967f5ec55277e2f0632c5) | a58a10b | 65 |
| [Create](https://github.com/UpperMoon0/Questweft-Create/commit/85dc89c4e8775b43b16507e44f4be2953eeaf9cd) | 85dc89c | 13 |
| [Mekanism](https://github.com/UpperMoon0/Questweft-Mekanism/commit/4ca1f594362aabbc3409ea19b099397626a07613) | 4ca1f59 | 10 |
| [AE2](https://github.com/UpperMoon0/Questweft-AE2/commit/78516996a249aaf2f2b84b6cf4ba2c3c570fb230) | 7851699 | 18 |
| [Refined Storage](https://github.com/UpperMoon0/Questweft-Refined-Storage/commit/2351279d5e168735caa393eb5162b3e3be61387e) | 2351279 | 15 |

The five Gradle XML result sets contained [121 tests](corrections/builds.txt) and zero failed, errored or skipped cases. Build core first and stage it in a disposable local Maven repository. All four adapters were built against a58a10b. The new Create and Mekanism editors require its Objective.blockFilter method.

```bash
# From the directory containing the five independent checkouts, with Java 8 and dependencies cached
repo="$PWD/Questweft/tools/forge-1.12.2/maven"
(cd Questweft/forge-1.12.2 && bash gradlew --offline --no-daemon --max-workers=1 build publishToMavenLocal -Dmaven.repo.local="$repo")
for adapter in Mekanism AE2 Refined-Storage Create; do
  (cd "Questweft-$adapter/forge-1.12.2" && bash gradlew --offline --no-daemon --max-workers=1 build -PquestweftMaven="file://$repo" -PcoreRepo="file://$repo")
done
```

## Issue evidence

[Review follow-up](corrections/README.md) covers rejected stone and chest filters, four device-specific zero readings and replay after a TCP reconnect.

| Issue | Observed | Boundary |
| --- | --- | --- |
| [#11](hand-in-results.md) | [Ten forced exits and twenty restarts](hand-in-series.txt) after the two seven-case series. [Damaged and orphaned receipts, provider refusal and cancelled automatic XP](hand-in-guard.md). Separate automatic XP and replay [using the registered command](repairs/README.md). [Operator recovery](hand-ins.md). | The crash driver uses fake players. The command test uses a connected player. An unknown external debit requires reconciliation. |
| [#12](factory.md) | Mill, factory, AE2, RS and [concurrent orders into one full chest](storage.md) compared across uninterrupted, clean and forced cases. | Forced termination follows a flushed checkpoint. No power-loss or partial-write guarantee. |
| [#13](editor/README.md) | [Five FTB creation packets, full holds by a second player, and missing-provider checks](authoring/README.md). [Single-machine validation](editor/flag-events.txt) and two GUI scales. | The absent provider check uses a copy of the saved chapter in a new world. It does not remove blocks from an existing world. |
| [#14](diagnostics/README.md) | Non-operator sessions, rival isolation, prerequisite, link, load and access failures, measured zero, grace reset, window and [live repairs](repairs/README.md). | Denial used a redirected backing inventory. The clients joined sequentially. |
| [#15](packbench/README.md) | Six trials and [six repeats from the same initial save with encoded packet counts](packbench/encoded/README.md). Production totals matched and subscriptions drained. | No connected capacity test. The complete machinery stayed loaded at the initial check even with tracking off. The original eleven slow ticks remain unattributed. |

Only disposable worlds on loopback were used. Each fixture documents its own test mods, version pins, instrumentation and limits.
