# Installed Forge 1.20.1 gameplay

Each row used Forge 47.4.21, Java 17 and matching dedicated and integrated server JAR manifests. A fresh dedicated process started on loopback, ran the operator checks, flushed and stopped. The fixture then copied a playable example and added a separate equipment objective plus a one-shot data pack to the stopped save. The production client opened a copy under Xvfb. On WeftA's first login the pack placed and linked the equipment through server commands. Each checked task saved 1/1 and a completion timestamp. The examples were checked for import and persistence of IDs, task types, scopes and nonempty filters. The one-shot test does not play through each chapter.

| Installed profile | Equipment | Evidence |
| --- | --- | --- |
| Core | Barrel, infrastructure | [Transcript](core.txt) · [F2](installed-core.png) |
| Core and AE2 | Controller with creative energy cell, online | [Transcript](AE2.txt) · [F2](installed-AE2.png) |
| Core and Create | Creative motor with shaft, RPM | [Transcript](Create.txt) · [F2](installed-Create.png) |
| Core and Mekanism | Basic energy cube initialized with 10,000 J, stored energy | [Transcript](Mekanism.txt) · [F2](installed-Mekanism.png) |
| Core and Refined Storage | Creative controller with cable, online | [Transcript](Refined-Storage.txt) · [F2](installed-Refined-Storage.png) |
| All five, first trial | All five devices, one team | [Transcript](first-combined.txt) · [F2](first-combined.png) |
| All five, exact bonus build | All five devices, one team | [Transcript](second-combined.txt) · [F2](second-combined.png) |
| All five, final split-flow build | All five devices, one team | [Transcript](all.txt) · [F2](installed-all.png) |

An empty cube gave no credit, including an uninitialized creative cube. The checked fixture uses explicit stored energy. The single-profile trials span two builds. Core, AE2 and Create used Core 02888d2b (aecc221 era), AE2 b4b5b9d and Create 813d7cf where relevant. Mekanism 3bfa866 and Refined Storage eb805ce used Core b74a02d6 before exact bonus tracking. Use the full per-run SHA-256 values to identify the artifacts. The [scripted furnace](kiln.md) used a separate KubeJS installation.

## Reproduction

Follow the [installation procedure](../README.md#reproduction). Use five sibling checkouts with their normal built release JARs. In tools/forge-1.20.1/packaged, set CANDIDATES to a fresh absolute directory containing the five unmodified release JARs. Accept the Minecraft EULA before setting QUESTWEFT_EULA. Run one profile at a time. Use the first printed integrated.py line for CLIENT.

```sh
export QUESTWEFT_EULA=true
mode=Mekanism  # or core, AE2, Create, Refined-Storage, all
python3 -B gameplay.py "$mode"
xvfb-run -a -s '-screen 0 1200x800x24 -nolisten tcp' python3 -B integrated.py "$CANDIDATES/$mode"
python3 -B gameplay_report.py "$CANDIDATES/$mode" "$CLIENT"
```

The reporter compares the server manifest with freshly computed hashes from the client, checks both saves and copies the screenshot. Replays write evidence images, so use a disposable checkout. Offline service lookups, version checks, external asset index and icon requests can fail. The Create profile also logged a GLSL 4.60 compiler diagnostic on Mesa. These runs cover software-rendered entry and saved gameplay, with no claims about online authentication, shader compatibility or frame rate.

The first two all-mod clients loaded six chapters and nineteen quests and saved all five checked tasks at 1/1. The first used Core b74a02d6 and Mekanism 3bfa866. The second used Core eff0c75 (SHA-256 prefix cedf036f) and Mekanism 8675e34. Both used AE2 aff3205, Create a2210f5 and Refined Storage eb805ce. The first two images are archived under first-combined.png and second-combined.png. The two sets of full hashes appear in the transcripts. The [development check](../../review/combined-round3.txt) used the second set of adapter inputs with the earlier Workshop JAR. Generators was absent. See the [separate optional-provider check](../../review/README.md#adapter-regressions-on-the-reviewed-branches) for removal and restoration.

The last run repeated the same installed check with Core eff0c75, Create 2b49090, AE2 aff3205, Mekanism 8675e34 and Refined Storage eb805ce. It changed only the Create JAR from the previous trial. All five device tasks again saved 1/1 and completed. The [separate Create server check](https://github.com/UpperMoon0/Questweft-Create/blob/2b490903d647b96a852e6efdfad39b8039fe13f6/docs/evidence/1.20.1/flow11.log.txt) exercised the two-sink split and rejected a loop over the same handler. The combined client checks RPM.
