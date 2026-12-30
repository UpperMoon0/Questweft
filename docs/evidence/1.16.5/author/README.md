# Five short sustained tasks after a full restart

The [fixture](../../../../tools/forge-1.16.5/author/README.md) at commit c799be8 ran against core 16ee35f (production sources 3a313fe), Create 2568b9f, Mekanism 9bbadb6, AE2 7556f5f and Refined Storage 5fa0de7. The [mod hashes](mods.sha256) include the instrumented core. See [pins](../editor.md) for Forge 36.2.42 and FTB builds. The run used Java 8u514, Xvfb, English and GUI scale 2 at 800×480.

The [saved empty chapter](cancelled.snbt) precedes all five sends. [Events](events.txt) include rejection of a numeric suffix, incomplete duration, incompatible filters and an absent provider namespace. The author corrected each draft, then reopened the server-created terms. Compare [first shutdown](first.snbt) and [second shutdown](restart.snbt) byte for byte. The non-editor's sixth request left the quest count and IDs unchanged. [WeftA](7bbdb0b1-1967-335b-be5d-3c1a10fe3328.snbt) earned nothing. [WeftB](825aeb94-1e3d-361c-9365-6e51a5ac3ebb.snbt) reached 60 ticks for every task.

| Target | Reader before activation | Physical source after activation | Reader at completion |
| --- | --- | --- | --- |
| Bread | [Waiting frame](below-0.png), hover callback 5 of 10 | 12 | [60 ticks](above-0.png) |
| Millstone | [Waiting frame](below-1.png), hover callback 16 of 32 RPM | 64 RPM | [60 ticks](above-1.png) |
| Smelting factory | [0 of 1 active](below-2.png) | One active | [60 ticks](above-2.png) |
| AE2 controller | [0 of 1](below-3.png) | One online | [60 ticks](above-3.png) |
| RS 1k disk | [0 of 50%](below-4.png) | 750 of 1,000 | [60 ticks](above-4.png) |

The controller completed after 61 server ticks, the others after 60. Each completed tooltip shows the final clock and no longer requests current readings. The first two below-target framebuffers still show the waiting message. The corresponding hover calls in events.txt already had current readings. The Mekanism and RS automatic headings clip at the sides. Completion notices overlap some headings. All ten hover boxes fit. Earlier [two-scale preview and invalid-field checks](../editor.md) used separate native editor runs.
