# Legacy processing filters on Forge 1.12.2

The [editor and dispatch loop](../../../../forge-1.12.2/src/main/java/dev/nstut/questweft/ProcessingTask.java) now consult the same [producer capabilities](../../../../forge-1.12.2/src/main/java/dev/nstut/questweft/ProcessingFilters.java). Unsupported fields stay hidden for new objectives. Existing nonempty fields remain visible for clearing, including a stale output on an energy task. The preview identifies the field to clear. The server skips incompatible definitions during dispatch, including tasks imported outside the editor. Silently deleting a filter could grant progress for unrelated operations, so loading a chapter preserves its terms.

| Source | Recipe | Item input | Result |
| --- | --- | --- | --- |
| Mekanism oxidation | No | Yes | Gas |
| Mekanism crystallization | No | No | Gas consumed |
| AE2 assembly or requested assembly | Crafting ID | Yes | Item |
| AE2 or RS job completion | No | No | Item |
| RS internal craft, Create, Mekanism machine or factory, core chain | No | Yes | Item |
| Core production | Optional ID | Items only | Item or fluid |
| Energy generation, consumption or efficiency | No | No | No item |
| Hand-in, delivery or throughput | No | No | Item |

[Mekanism RecipeCommit](https://github.com/UpperMoon0/Questweft-Mekanism/blob/ad00f06/forge-1.12.2/src/main/java/dev/nstut/questweft/mekanism/RecipeCommit.java#L98-L122) passes a null recipe for both gas paths. Oxidation copies the actual consumed stack. Crystallization passes empty item stacks and reports its item product separately. The [core API](../../../../forge-1.12.2/src/main/java/dev/nstut/questweft/api/ResourceEvents.java) accepts recipe identifiers for produced items and fluids. External Processing.register tasks retain custom recipe, input and output support. Payment providers remain output-only.

Three [JUnit tests](../../../../forge-1.12.2/src/test/java/dev/nstut/questweft/ProcessingFiltersTest.java) passed under Java 8u514 and JUnit 4.13.2. They cover stale chemical recipe and input filters, repairing both in order, valid oxidation inputs, sibling cases and third-party registration semantics. These are capability checks. They do not simulate a server receiving corrupt editor packets.
