# Installed Forge 1.20.1 gameplay

Each row used Forge 47.4.21, Java 17 and matching dedicated and integrated server JAR manifests. A fresh dedicated process started on loopback, ran the operator checks, flushed and stopped. The fixture then copied a playable example and added a separate equipment objective plus a one-shot data pack to the stopped save. The production client opened a copy under Xvfb. On WeftA's first login the pack placed and linked the equipment through server commands. Each checked task saved 1/1 and a completion timestamp. The examples were checked for import and persistence of IDs, task types, scopes and nonempty filters. The one-shot test does not play through each chapter.

| Installed profile | Equipment | Evidence |
| --- | --- | --- |
| Core | Barrel, infrastructure | [Transcript](core.txt) · [F2](installed-core.png) |
| Core and AE2 | Controller with creative energy cell, online | [Transcript](AE2.txt) · [F2](installed-AE2.png) |
| Core and Create | Creative motor with shaft, RPM | [Transcript](Create.txt) · [F2](installed-Create.png) |
| Core and Mekanism | Basic energy cube initialized with 10,000 J, stored energy | [Transcript](Mekanism.txt) · [F2](installed-Mekanism.png) |
| Core and Refined Storage | Creative controller with cable, online | [Transcript](Refined-Storage.txt) · [F2](installed-Refined-Storage.png) |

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
