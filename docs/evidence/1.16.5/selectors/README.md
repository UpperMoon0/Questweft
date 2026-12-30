# Forge 1.16.5 native selectors and extension field

Run the [author fixture](../../../../tools/forge-1.16.5/author/README.md) in `--selectors` mode. The software-rendered 800×480 clients used FTB, core with test hooks, Mekanism with its integration and the earlier standalone policy example. [Server and client hashes](mods.sha256) identify this subset. Both players were offline-mode non-operators with distinct deterministic UUIDs.

| Field | Input | Saved value |
| --- | --- | --- |
| [Recipe](selector-0.png) | `minecraft:brea` | `minecraft:bread` |
| [Chemical](selector-1.png) | `mekanism:hydroge` | `mekanism:hydrogen` |
| [Structure block](selector-2.png) | `induction_cas` | `mekanism:induction_casing` |
| [Provider policy](selector-3.png) | `odd` rejected before save, then `pairs` | `pairs` |

WeftA received edit rights in a blank chapter. The client entered text, moved the pointer to each matching suggestion, checked hit testing and sent the native button callbacks. A search shows up to five matches. Narrow the query or enter a full ID for a server-only recipe. Hover displays the complete ID. An initial Escape left the recipe blank. In FTB Library 1605.3.5-build.724, `EditConfigFromStringScreen.onClosedByKey` passes true to the save callback (bytecode offsets 9–25). The suggestion dialog handles Escape with the Cancel result instead.

The four server-generated IDs matched on the author, dedicated server, fresh dedicated JVM and WeftB. The [chapter](chapter.snbt) was byte-identical after the second save. WeftB had no edit privileges and ran `/questweft highlight` against one nearby barrel bound to that player's team. The server returned one target. The [event log](events.txt) calls the final readback `after-denial` because it shares the non-editor acknowledgement handler. This run checked the permission flag. The [five-goal test](../author/README.md) covers rejection of a separate creation request.

The [audit](../../../../tools/forge-1.16.5/author/selector_audit.py) compared every provider class to the previous binary with SHA-256 `adc31eaf425b757d2c3100ac4ec07a09ae9662e4c088de12ae1cf2800a0ff5e9`. The test copy added pack metadata. The old code supplied its own validation without recompilation.

## Additional SPS constraint

After the captures, the SPS consumption and production fields were restricted to polonium and antimatter respectively. Those are the two exact IDs published by [ChemicalEvents](https://github.com/UpperMoon0/Questweft-Mekanism/blob/7f4c14d/forge-1.16.5/src/main/java/dev/nstut/questweft/mekanism/ChemicalEvents.java#L59-L60). An empty field still matches the published chemical. An incompatible saved value remains editable and prevents credit until repaired. [The final 96-test build](../workshop/chain/core-tests.txt) checked both directions, blanks, hydrogen and unrestricted ordinary chemical production. It also included the upstream localization fallback. The client captures predate those two changes.
