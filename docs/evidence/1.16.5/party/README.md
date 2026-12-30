# Forge 1.16.5 party, claim and proxy test

This is a dedicated server fixture for core issue #2. It uses Forge 36.2.42, Corretto 8u514, the [pinned FTB libraries](../editor.md) and FTB Chunks 1605.3.4-build.220. The [instrumented build](../../../../tools/forge-1.16.5/party/PartyCheck.java) adds one disposable test class to core. Its three deterministic offline Forge FakePlayers use FTB Teams' own party and rank operations. They do not open network connections. The test drives the server-side linker and payment methods directly. It does not test the client GUI, the linker item interaction guard or the timing of Minecraft login and logout.

The two test endpoints expose distinct Forge item handlers over a single physical barrel in a different chunk. The test registers a canonical tile entity resolver through StockIdentity. It counts calls to getSlots and getStackInSlot, so a denied measurement can be distinguished from reading and then discarding the result. A mod with an opaque proxy must supply a matching resolver. If the physical inventory cannot be identified, return null or use only one known endpoint. The test cannot infer the backing of arbitrary unregistered handlers.

The [runner](../../../../tools/forge-1.16.5/party/run.py) requires Java 8 in JAVA8, Java 21 for Gradle, a Forge server template with an accepted EULA and the pinned FTB dependencies, cached build inputs and a fresh output path. Keep the disposable instrumented JAR out of any pack. Run from the core repository root on Linux.

```sh
f=tools/forge-1.16.5/party
work=$(mktemp -d)
python3 -Bu "$f/run.py" "$SERVER" "$work/check" "$CHUNKS_JAR"
python3 -B "$f/audit.py" "$work/check"
```

The [disk audit](../../../../tools/forge-1.16.5/party/audit.py) checks the version 1 receipt checksums, guard records, debited amounts, original party ID, player inventory, personal units and XP snapshots. Its inventory reader assumes the fixture's single bread stack. Use the [recovery guide](../../../../forge-1.16.5/README.md#hand-in-recovery-on-forge-1165) for interrupted payments in actual worlds.

## Upstream offline event boundary

Two [exception extracts](offline-events.txt) show what happened with users absent from the server's UUID lookup. In this fixture absence means a registered profile with no entry in PlayerList. This reproduces an API edge case. It does not establish whether a normal client can trigger these calls through the default command permissions.

* FTB Teams 1605.3.0-build.157, `PartyTeam.transferOwnership(CommandSource, GameProfile)` line 226, dispatches the transfer. The FTB Chunks 1605.3.4-build.220 listener `FTBChunks.teamOwnershipTransferred` line 448 passes `getTo()` to `FTBChunksTeamData.updateLimits`. Line 135 dereferences the player UUID when the party has initialized claim limits. A missing recipient caused a null pointer exception.
* In the second run the recipient was available for transfer, then the departing player was absent for `PartyTeam.leave(UUID)` line 287. `Team.changedTeam` line 84 dispatched a leave event. `FTBChunks.playerLeftParty` line 392 called `ClaimedChunkManager.getData(ServerPlayerEntity)` line 122 with the absent player. `FTBTeamsAPI.getPlayerTeam` line 43 forwarded it to `TeamManager.getPlayerTeam` line 114, which dereferences the UUID.

For tests with both callbacks, the fixture makes the affected FakePlayer discoverable in PlayerList's UUID index only for the duration of each synchronous call. A finally block removes that entry. It never inserts a network connection, changes a party rank directly or bypasses the claim listener.

For these builds, perform ownership transfers and party departures while the affected users are online. Back up the world first. If either exception occurs, stop further changes and review the party owner, ranks, claims, Questweft links and payment receipts together on a copy. An exception can occur after FTB Teams has already changed membership. Restore a consistent backup if the team and claim state disagree. Do not assume the original transfer or payment can be replayed safely.

## Dedicated claim and membership results

See the [events](events.txt), [mod hashes](mods.sha256) and [post-shutdown disk audit](disk.txt). All six instrumented stages passed on a fresh flat world.

* Two wrappers over 32 items counted as 32. The rival received no stock credit. Changing the physical backing chunk to a rival claim denied both wrappers before any slot reads. An ambiguous resolver also denied both wrappers without reads. Returning to the original claim and resolver restored 32.
* Two members paid one and two bread against their respective targets of three. The shared display read two. Replay and rival submissions failed. The party promoted and demoted the second member, then later transferred ownership to that member.
* The departing member could no longer spend via the old party. The new owner paid the remaining single item and gained seven XP. After rejoining, the original owner paid the remaining two and gained seven XP. The rival kept all five bread and received zero XP.
* After both members left, the old party and its terminal were gone. A new party with a different ID had no terminal until it claimed and linked one. Neither payer could receive a second personal payout. On disk, each payer retained two bread, three credited units and seven XP. The four settled receipts and four original guards all passed checksum validation.

## Two connected clients and a restart

This is a separate instrumented test with ordinary client connections, using native FTB Teams, chat command packets and FTB reward messages. See the [server fixture](../../../../tools/forge-1.16.5/party/Loopback.java), [client fixture](../../../../tools/forge-1.16.5/party/LoopbackClient.java), [server mod hashes](tcp/mods.sha256) and [compiled Java source hashes](tcp/source.sha256). It used the development snapshot before the later automatic reward preflight fix. Its native team reward uses manual claiming. FTB Chunks is absent from this connection test. The three-player fixture above covers claims.

The [first server process](tcp/first.txt) created the party and linked a barrel. WeftA and WeftB were non-operators with eight bread each. Both clients submitted personal offers twice with the same operation IDs. WeftB also submitted the first shared payment twice. The resulting personal balances were one and two. The team displayed two, shared progress was one and neither player had XP. WeftB became officer then owner with the orders outstanding.

Only WeftA disconnected during the first boot. WeftB finished the personal payment in WeftA's absence. WeftA returned, retried the first operation and completed the personal payment. Each client submitted the remaining two-bread shared balance twice, then each sent two native team claims. One shared debit and one team claim succeeded. This is a competing retry test. The server recorded the two delivery acknowledgements 19 seconds apart because WeftA was still loading. It does not establish same-tick delivery or claim ordering.

After a [fresh JVM](tcp/restart.txt), both clients rejoined with the same deterministic offline UUIDs and retried payment and claim packets. The saved [FTB team](tcp/team.snbt) had both tasks at three and one team reward timestamp. The [disk audit](tcp/disk.txt) validated four personal payments, two shared payments, one team XP receipt and all seven guards, including checksums. WeftA kept five bread and seven XP. WeftB kept two bread and 18 XP, including the 11-point team reward. No payments remained open. The server logs showed no ERROR or FATAL lines. Each of the five client launches logged unavailable offline authentication and a missing window icon. External asset objects were absent. No real token or login was used.

Run with the same Java setup as above, cached client dependencies, Xvfb and a new working directory. The [standard runner](../../../../tools/forge-1.16.5/loopback/run.py) defaults to port 25689. For this run a temporary copy changed both client and server to 25763. The [process transcript](tcp/process.txt) records both clean exits.

```sh
tools=tools/forge-1.16.5
work=$(mktemp -d)
bash "$tools/party/build-party.sh" "$work/build" -Porg.gradle.java.installations.paths="$JAVA8" --offline
sed 's/25689/25763/g' "$tools/loopback/run.py" >"$work/run.py"
PYTHONPATH="$PWD/$tools" xvfb-run -a -s '-screen 0 1600x1000x24 -nolisten tcp' \
  python3 -Bu "$work/run.py" "$SERVER" "$work/build/forge-1.16.5" "$work/results"
python3 -B "$tools/party/audit.py" "$work/results"
```

## Automatic reward preflight

The [seven-stage rerun](preflight/events.txt) used [these builds](preflight/mods.sha256) after the automatic reward preflight change. The same build passed all 93 JUnit tests. Before the original payments, the fixture attached one native automatic reward at a time and tested the following cases.

* An automatic item reward, an individual XP reward, team XP of zero and negative team XP all rejected the first personal offer. Each attempt left five bread, zero XP, zero personal units, zero team progress and no payment record.
* Positive automatic team XP passed preflight for the player. The same configuration rejected a payerless submission. Both its debit and credit callbacks would throw if reached.
* After the fixture removed those rewards, all six existing stages passed. The [disk check](preflight/disk.txt) found only the original four settled payments and their four guards. Both final player snapshots matched the previous run byte for byte.

The server stopped cleanly. The already-running Python wrapper still expected six markers and flagged the seventh. The updated seven-marker check was rerun against the saved log and world and passed alongside the independent receipt audit.
