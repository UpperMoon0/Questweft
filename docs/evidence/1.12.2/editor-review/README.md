# Forge 1.12.2 editor checks for #4 and #13

## Time entry

The native FTBLib integer editor now shows game seconds for duration, snapshot interval, grace, rolling window and sustain. Twenty ticks equal one second at nominal server speed. Server lag can increase elapsed wall time. Zero shows the field’s disabled or one-shot mode where allowed. The preview does not change the input syntax, saved ticks or packet format.

[TickHintTest](../../../../forge-1.12.2/src/test/java/dev/nstut/questweft/TickHintTest.java) covers one tick, singular seconds, maximum duration, maximum window, zero modes, malformed or invalid values and unrelated fields. Two JUnit 4.13.2 tests passed on Zulu 8u514.

## Setup

The [authoring procedure](../authoring/README.md#reproduction) uses Minecraft 1.12.2, Forge 14.23.5.2864, stable 39 and the [pinned dependencies](../editor/README.md#what-ran). The mapped development client and dedicated server ran on loopback in an isolated checkout with Xvfb, software OpenGL, two visible processors, one Gradle worker and disposable offline identities. The test dispatched input to native widgets with hit testing. It did not inject quest creation packets.

This run used loopback port 25814 on both ends, a cached ForgeGradle build with downloadMCMeta excluded, longer harness timeouts and copies of the existing diagnostics and repairs fixtures. The first isolated checkout lacked the shared release.gradle and failed during configuration before client startup. A fresh writer ran after copying the unchanged shared Gradle directory. No build or CI files were edited.

The baseline was core 8bb1a4e, Create b4eb7cd, Mekanism ad00f06, AE2 54c7403 and Refined Storage d1f1cef. The mapped core client included this editor change and the pending Bindings and MeasurementTask changes. The dedicated server used the earlier compiled core with SHA-256 dbf8d6523a75d67d6261bdcdaa10a384102bddd36273aaa4fac6702046ec5a99. All five modules were 0.0.1.

## Writer

A [non-operator editor](writer.txt) on the empty chapter typed [100 ticks](author-hint-duration-time.png) and [4 ticks](author-hint-interval.png), seeing 5 and 0.2 seconds. The dialog rejected [−1](author-hint-duration.png) and a threshold with units. Cancellation sent zero creation packets. A pilot had attempted to click the native menu at height 2202 before the first frame of that menu was drawn. The driver now waits for DrawScreenEvent.Post between actions. The rerun scrolled the 472-pixel viewport and verified every target row before clicking.

All seven search drafts were canceled after validating the selected value. They covered water in core, [AE2](author-search-4.png) and [RS](author-search-5.png), [Mekanism oxygen](author-search-6.png) for both stock and consumption, the stick recipe and the first saved task as a compound member. The [AE2](author-selection-4.png), [RS](author-selection-5.png) and [gas](author-selection-6.png) stock previews all showed mB. The new test targets use selection and cancellation only. Five distinct 100-tick objectives were submitted through FTB creation packets and confirmed by client echoes and chapter files. The initial four-tick snapshot interval was part of a canceled draft.

The runtime trial predates the [processing filter guard](../processing-filters/README.md). Missing sound assets, remapped signature and texture warnings appeared during initialization. The trial did not test audio.

## Restart and missing provider

The [first reader attempt](pilots.txt) disconnected during client startup after authentication and before any interaction with the chapter. The retry used another copy of the stopped writer, extended timeouts and lower graphics settings including render distance 3, zero mipmap levels and 30 FPS. Both client and server completed normally. The [reader and missing-provider audit](restart.txt) continues the writer audit above.

WeftB joined team 32 as a non-editor. The reader saw all five saved objectives, first below target at zero progress, then partially complete with 20, 1, 1, 1 and 20 ticks respectively. All five reached exactly 100. See the [stopped mill](author-watch-1-0.png), [active crusher](author-watch-2-1.png) and [three disks](author-watch-4-1.png). The server reported no remaining observation subscriptions after logout. On disk, the reader's team retained 100 on each task while the writer's team had zero. Chapter files were unchanged.

The third server and client ran without Refined Storage and its adapter. The server used a fresh world with the saved configuration only. FTB loaded five tasks including one unknown fallback. The editor [blocked the missing disk ID](author-missing.png) on a new stock draft. Cancel sent no creation packet and left the chapter byte-identical. This run did not load a world with missing blocks.

The generic registry field still says “empty for any” for required stock filters. In those editors, follow the validation message requesting a registered target. No empty-stock wildcard was tested here.
