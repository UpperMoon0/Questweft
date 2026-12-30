# Native objective editor on Forge 1.12.2

[Blank-chapter follow-up](../authoring/README.md) exercises FTB creation packets and complete holds on a second client.

[Issue #13](https://github.com/UpperMoon0/Questweft/issues/13) · [Client events](events.txt) · [Test driver](../../../../tools/forge-1.12.2/editor/EditorChecks.java)

## What ran

Source revisions were core `d2db65b`, Create `c04514f`, Mekanism `c506517`, AE2 `8d708ea` and Refined Storage `6f63c27`.

Two development clients ran sequentially with all five Questweft 0.0.1 modules loaded. Both used Minecraft 1.12.2, Forge 14.23.5.2864, MCP stable 39, Zulu OpenJDK 8u514, FTB Quests 1202.9.0.15 (3156637), FTBLib 5.4.7.2 (2985811) and Item Filters 1.0.4.2 (3003364). The [preparation script](../../../../tools/forge-1.12.2/editor/prepare.py) pins Create Legacy 0.2.0a, Mekanism and Generators 9.8.3.390, AE2 2747063, Refined Storage 1.6.16, CTM, MysticalLib and MelonLib. The client used mapped classes and resources. Forge warned about missing signatures on remapped AE2 and Refined Storage, Java module metadata in ASM dependencies and an unrelated missing Create glass texture.

The fixture creates an empty client chapter and quest and selects each registered task type in code. It dispatches keyboard input and mouse clicks through native FTBLib widgets, including hit testing, search, result selection and the editor buttons. Every objective uses MINIMUM and a 1,200-tick hold. The first pass writes a task NBT file after acceptance and checks a disk reload plus a network buffer round trip. The next JVM reads the previous files before repeating the edits. The screen captures are unmodified 854 × 480 client frames at GUI scales 1 and 2.

| Target and search text | Expected and saved filter | Quantity | Screenshots |
| --- | --- | --- | --- |
| Core stock, Bread | `minecraft:bread` | 64 items | [search](full-0-search.png) · [invalid](full-0-invalid.png) · [scale1](full-0-scale1.png) · [scale2](full-0-scale2.png) |
| Create speed, Millstone | `create:millstone` | 16 RPM | [search](full-1-search.png) · [invalid](full-1-invalid.png) · [scale1](full-1-scale1.png) · [scale2](full-1-scale2.png) |
| Mekanism active machine, Crusher | `mekanism:machineblock` | 1 active | [search](full-2-search.png) · [invalid](full-2-invalid.png) · [scale1](full-2-scale1.png) · [scale2](full-2-scale2.png) |
| AE2 network stock, Iron Ingot | `minecraft:iron_ingot` | 128 items | [search](full-3-search.png) · [invalid](full-3-invalid.png) · [scale1](full-3-scale1.png) · [scale2](full-3-scale2.png) |
| Refined Storage disks, 4k Storage Disk | `refinedstorage:storage_disk@1` | 2 disks | [search](full-4-search.png) · [invalid](full-4-invalid.png) · [scale1](full-4-scale1.png) · [scale2](full-4-scale2.png) |

## Reproduction

Use a disposable checkout layout with all five repositories as siblings. Build each Forge 1.12.2 module with JDK 8 and its Gradle wrapper. Make the core dependency available to the adapters via their configured Maven repository. Use a Gradle cache with the pinned mapped dependencies and prepared Minecraft assets. From the core repository root, start a fresh Xvfb display and run the following commands.

```bash
Xvfb :112 -screen 0 1280x800x24 &
export DISPLAY=:112 LIBGL_ALWAYS_SOFTWARE=1 ALSOFT_DRIVERS=null LP_NUM_THREADS=2
python3 tools/forge-1.12.2/editor/prepare.py
printf '%s\n' guiScale:2 soundCategory_music:0.0 soundCategory_master:0.0 > tools/forge-1.12.2/editor-run/options.txt
cd forge-1.12.2
bash gradlew --no-daemon --max-workers=1 -PeditorTest -PfullEditor runClient -x downloadAssets
touch ../tools/forge-1.12.2/editor-run/editor-fixture/reopen
bash gradlew --no-daemon --max-workers=1 -PeditorTest -PfullEditor runClient -x downloadAssets
```

Start with an unused `tools/forge-1.12.2/editor-run` directory. Both invocations should print `FULL_EDITOR_COMPLETE`. The second should print five `FULL_EDITOR_REOPEN` lines. The FTB item search uses English display names. The automated driver is compiled only in this opt-in client mode.

## Coverage

Both processes accepted all five saved filters. The second client reopened every task from the first process with matching filter, threshold, duration, unit and preview. It rejected the incompatible numeric entry `7mB` in each threshold dialog and preserved the previous value. This tests integer parsing for fixed units. The editor has no separate unit chooser. Negative durations kept the valid 1,200-tick setting. A missing registry target or unsupported disk tier blocked both Accept and the close key. The threshold stayed intact. Changing the hold to zero switched the preview to one-time mode and Cancel restored the saved NBT.

The task choice starts in code. The exercise excludes creation through the chapter picker, save through an FTB server, synchronized multiplayer progress and actual machine output. The missing registry case targets an unavailable resource in a loaded pack. Removing an entire provider mod remains untested. The error appears in the editor heading. The first two passes showed Air on the picker action after selection. A [third pass](preview-events.txt) verified the picker preview fix and supplied the screenshots shown here. Legacy Mekanism uses a block-family filter, so the saved Crusher selection can also match other machines sharing that registry block.

The separate [live repair run](../repairs/README.md) imports the five accepted NBT files, then checks every objective received over FML against those files. This bypasses the author-to-server save request.

A [fourth pass](flag-events.txt) used the [final five builds](../README.md). The single-machine target of 33 was rejected before save. The driver corrected it to one and repeated all five selector and reload checks. Legacy dimension IDs use numbers such as 0 and -1. The editor also checks area corners, rejects inventory faces and requires a multi-source sum for binary readings above one.
