# Compatibility and source notes

The table describes upstream candidates. Each loader directory is a separate build. See the [1.12.2](../forge-1.12.2/README.md), [1.16.5](../forge-1.16.5/README.md), [1.20.1](../forge-1.20.1/README.md) and [26.1.2](../neoforge-26.1.2/README.md) target guides. A listed upstream release does not imply a tested pack.

| Minecraft | Loader reference | FTB Quests | FTB Library | FTB Teams |
|---|---|---|---|---|
| 1.12.2 | Forge 14.23.5.2864 | 1202.9.0.15 | Legacy 5.4.7.2 | Teams live in FTBLib |
| 1.16.5 | Forge 36.2.42 | 1605.3.7-build.199 | 1605.3.5-build.724 | 1605.3.0-build.157 |
| 1.20.1 | Forge 47.4.21 | 2001.4.22 | 2001.2.13 | 2001.3.2 |
| 1.21.1 | NeoForge 21.1.240 | 2101.1.42 | 2101.1.41 | 2101.1.12 |
| 26.1.2 | NeoForge 26.1.2.76 | 26.1.2.10 | 26.1.2.13 | 26.1.2.5 |

Use Java 8 on 1.12.2 and 1.16.5, Java 17 on 1.20.1, Java 21 on 1.21.1 and Java 25 on 26.1.2 for the game. Forge 1.12.2 requires Item Filters 1.0.4.2. Forge 1.16.5 requires Item Filters 1605.2.5-build.9 and Architectury 1.32.68. Forge 1.20.1 uses Architectury 9.2.14.

The 1.21.1 build also pins Architectury 13.0.11. Optional FTB Chunks 2101.1.25 supplies current claim ownership and team claim enumeration. See ClaimedChunkManagerImpl.getChunk and ChunkTeamDataImpl.getClaimedChunks in its source artifact. Check the [FTB release index](https://maven.ftb.dev/releases/dev/ftb/mods/) before adding any new target. Verify future targets against the NeoForge release metadata for [FTB Quests](https://maven.ftb.dev/releases/dev/ftb/mods/ftb-quests-neoforge/maven-metadata.xml), [FTB Library](https://maven.ftb.dev/releases/dev/ftb/mods/ftb-library-neoforge/maven-metadata.xml) or [FTB Teams](https://maven.ftb.dev/releases/dev/ftb/mods/ftb-teams-neoforge/maven-metadata.xml). Development branches do not establish stable release availability.

## Porting boundaries

* The legacy Quests branch at 85b7652b uses per-task data and a Quest constructor. FTB Library Legacy at 47586e9a supplies Universe and getter-based ConfigGroup fields. Retrieved Quests file 3156637, FTBLib 2985811 and Item Filters 3003364 (1.0.4.2) from ForgeCDN.
* Quests 7cff8f4c and Teams 18e16df8 on 1.16/main were used where Maven source classifiers returned 404. TeamManager.getPlayerTeam maps players to their actual teams. Forge capabilities return LazyOptional on 1.16 and 1.20. The 1.12 dispatcher returns a nullable object.
* Modern FTB source artifacts expose TaskTypes.register, Task, TeamData.setProgress and FTBQuestsEventHandler. Use the team UUID supplied by FTB. Modern TeamManagerImpl resolves the current party. Numeric configuration goes through FTB Library ConfigGroup, with EditableConfigGroup in 26.1.2. Review networking and data serialization separately per port.
* Vanilla block entity access can request a chunk. Check ServerChunkCache.getChunkNow before querying a NeoForge capability. The loaded entity instance is part of the continuity check. The binding saves identifiers and position only.

## NeoForge 26.1.2 dependency review

This snapshot uses the public Modrinth version lists linked below. Count entries whose `game_versions` includes exactly `26.1.2` and whose `loaders` includes `neoforge`. The release column counts only `version_type` equal to `release`. Catalog contents can change. Recheck before adding a port.

| Project | Matching versions | Releases | Consequence for this matrix |
|---|---:|---:|---|
| [Create](https://api.modrinth.com/v2/project/create/version) | 0 | 0 | No matching artifact in the reviewed list |
| [Mekanism](https://api.modrinth.com/v2/project/Ce6I4WUE/version) | 0 | 0 | A development branch cannot establish a tested binary dependency |
| [Mekanism Generators](https://api.modrinth.com/v2/project/OFVYKsAk/version) | 0 | 0 | No matching optional add-on in the reviewed list |
| [AE2](https://api.modrinth.com/v2/project/ae2/version) | 11 | 0 | Includes [26.1.16-beta](https://modrinth.com/mod/ae2/version/7Si4j5q4). This matrix excludes prereleases. |
| [Refined Storage](https://api.modrinth.com/v2/project/refined-storage/version) | 24 | 16 | The adapter uses [3.5.0](https://modrinth.com/mod/refined-storage/version/l1fy4PmE). Later listings do not extend the tested range. |

These counts describe the queried projects only. The [Create review](https://github.com/UpperMoon0/Questweft-Create/blob/feat/initial-implementation/docs/upstreams.md), [Mekanism review](https://github.com/UpperMoon0/Questweft-Mekanism/blob/feat/initial-implementation/docs/UPSTREAM.md) and [AE2 review](https://github.com/UpperMoon0/Questweft-AE2/blob/feat/initial-implementation/docs/upstreams.md) track additional upstream sources.

## Furnace source references

The furnace review used the internal Minecraft source archive (MC-Modding-Src revision `01087a3908d6e14c43de4ecc39cf1d4f5025a8bb`) and the loader mappings for each build. These are the integration points to recheck before upgrading.

| Version | Completion boundary | Safeguard |
|---|---|---|
| 1.12.2 | `TileEntityFurnace.smeltItem` or `func_145949_j` | The class transformer wraps this exact no-argument method. Suppress no-op calls and leave recipe ID empty. |
| 1.16.5 | `AbstractFurnaceTileEntity.burn` or `func_214007_c` | Compare slots 0 and 2 around the recipe call. |
| 1.20.1 | `AbstractFurnaceBlockEntity.serverTick` and `setRecipeUsed` | Track the input identity and both counts during this tick. The Forge runtime selectors also include `m_155013_` and `m_6029_`. |
| 1.21.1 | Same two methods with a recipe holder | Match the holder's ID. |
| 26.1.2 | Server-level tick and recipe holder | Resolve the recipe resource key to an identifier. |

All paths require one consumed input and a positive increase in output during processing. No handler observes transfers into a furnace as an independent production signal. A changed machine implementation may bypass these paths. Recheck both blocked output and an initially occupied output slot before adding support.

## Hopper push hooks

These boundaries follow vanilla hopper code and the corresponding Forge or NeoForge patches for the pinned loaders above. The server compares five source slots around a successful push. It accepts one item of one registry type leaving a slot. It rejects a failed offer, no debit, a changed item type in an occupied slot or multiple slot changes. A custom handler can change the meaning of success. Test such handlers in a pack before advertising a route.

| Minecraft | Method | Integration |
|---|---|---|
| 1.12.2 | `TileEntityHopper.transferItemsOut` or `func_145883_k` | Class transformer on the boolean method |
| 1.16.5 | `HopperTileEntity.ejectItems` or `func_145883_k` | Instance method entry and return |
| 1.20.1 | Forge-patched `HopperBlockEntity.ejectItems` | Static method with level, position, state and hopper |
| 1.21.1 and 26.1.2 | `HopperBlockEntity.ejectItems` | Static method with level, position and hopper |

The thread-local stack tracks up to 32 nested push attempts by source identity. An interrupted call cannot hold a world open. The next tick drops unmatched frames. At capacity the oldest frame is evicted, so extreme recursion can undercount. The acceptance report distinguishes live push tests from bytecode and accounting checks.

## Optional KubeJS references

| Minecraft | Compile reference | Binding point |
|---|---|---|
| 1.12.2 | 1.1.0.65, CurseForge file 3052392 | Forge BindingsEvent |
| 1.16.5 | 1605.3.19-build.299, CurseForge file 3647098 | KubeJSPlugin.addBindings |
| 1.20.1 | 2001.6.5-build.26 | KubeJSPlugin.addBindings |
| 1.21.1 | 2101.7.2-build.382 | KubeJSPlugin.registerBindings |
| 26.1.2 | 26.1.2-8.0.3 | KubeJSPlugin.registerBindings |

These are compile-only references. Install the appropriate KubeJS runtime and its dependencies only for scripting. Version 26.1.2-8.0.9 requires a newer NeoForge than this project's pinned build. The 26.1.2 tests used 8.0.3. See [resource events](resources.md) for callback semantics.
