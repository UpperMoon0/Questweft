# FTB Chunks ownership and link controls

The [dedicated GameTest run](claims.txt) used FTB Chunks Forge 2001.3.9 with the [pinned stack](../README.md). The four required tests passed. Two offline teams had one extra claim each. A barrel containing seven bread occupied a separate chunk ten chunks away from other fixtures. The fixture explicitly loaded it and set no forced ticket. Duplicate links for both teams were rejected.

In one server tick the first team claimed the linked barrel, released the claim, then the other team claimed and released it. Linked, claimed and rival claimed readings changed from 7/7/0 to 0/0/7 to 7/0/0. The terminal became inaccessible during foreign ownership. The search test checked one barrel result, no match for another mod, no foreign result and no stale position returned to highlighting. Claims and unclaims invalidate cached candidate lists and instantaneous totals. The sustained checks still require source continuity on the next tick.

Use `/questweft links` or append a search string such as `barrel`, a network block ID, a multiblock casing ID or dimension name. Matching rows retain their original one-based number and the first binding is primary. Use a Quest Linker in the main hand to add or remove a target. Click a row or use `/questweft highlight 2` to request a private burst of particles. The server rechecks current team, loaded block, dimension and 96-block distance. An unavailable row exposes no position or resource ID. This selects physical linked targets. It does not enumerate machines in unloaded chunks.

## Reproduction

Run the [standalone provider procedure](README.md#independent-extension) up to the game server invocation. Run this extra command before launching the fresh world.

```sh
python3 -B tools/forge-1.20.1/claim_fixture.py "$dir/mods"
```

ForgeGradle resolves the pinned compile-only dependency and generates build/createSrgToMcp/output.srg. The published Chunks JAR has literal SRG selector names in its common mixins and no refmap. With the unmodified development copy, PistonBaseBlockMixin fails to resolve m_60181_ in the mapped runtime. The helper translates the mixin name constants using those mappings, retaining method bodies and all checks. Use this development copy only in the GameTest working directory. No dependency JAR is distributed.
