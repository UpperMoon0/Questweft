# Forge 1.12.2 proxy ownership and resource events

The [dedicated server logs](trial.txt) compare the same fixture JAR on two fresh worlds. Only the Questweft JAR changed. In the control, transferring the remote chest to team 32 left team 31's custom metric at six. The built-in item tasks rejected the result after reading 54 slots through the proxies. The assertion terminated the control with status 73. The updated core rejected all three readings with no slot access through the proxies.

[Relay](../../../../tools/forge-1.12.2/ownership/Relay.java) exposes two note blocks as Forge item capability endpoints. Each request creates a distinct wrapper pointing at one real chest in another chunk. A registered stock resolver returns the backing chest. A separate custom metric returns a fixed six with the same tile identity. The trial submits three FTB tasks with a server FakePlayer on team 31. A valid reading is six for linked north, single south and the linked custom metric. The 81 proxy slot accesses represent three views of 27 slots, with only one contribution to each task.

- Rival ownership, no owner, a chest replaced by a trapped chest under the old link and an unloaded chunk all yielded zero progress. The chunk stayed unloaded during the sample.
- Rebinding and reloading the chunk with a different tile instance restored six. The server rejected a duplicate link and a conflicting link.
- The fixture stored 240 FE, extracted 120 and accepted 90 at a capped sink. It removed two bread from the chest. Replaying operation tokens across endpoints preserved totals of 240 generated, 120 consumed, 7500 basis points and two delivered. Production, throughput and rival event progress stayed at zero. A fresh JVM checked four bread, three links and all six event counters again.

## Reproduction

Use a completed ForgeGradle build of the 1.12.2 module and Java 8 on PATH. In `tools/forge-1.12.2/disposable`, prepare Forge 14.23.5.2864 with its Minecraft server JAR, libraries and accepted EULA. Supply FTBLib 5.4.7.2, FTB Quests 1202.9.0.15 and Item Filters 1.0.4.2 under `mods` using the filenames in the log. Run `bash tools/forge-1.12.2/ownership/run.sh` from the repository root. Optionally set `MODULE` to an absolute built module path. The [runner](../../../../tools/forge-1.12.2/ownership/run.sh) creates a new directory with a marker, binds offline to loopback port 25788 and checks two consecutive boots. The fixture uses deterministic offline UUIDs and no network players. Keep it out of production worlds.

## Boundaries

The integration test uses explicit links and a test provider. Claim conflicts are covered separately in `BindingsTest.remoteBackingsNeedAnUnambiguousCurrentLinkOrClaim` (all five Bindings tests passed). A provider must still avoid unauthorized access inside its callbacks. The core checks a custom tile identity after the probe reports a valid value, and a stock tile identity before reading slots. Opaque network objects provide deduplication only. The core cannot infer the owner of an undisclosed backing tile.
