# Authorized proxy with a foreign backing inventory

A disposable Forge GameTest server linked WeftA to a test barrel exposing an item handler over a second physical barrel. That link stayed valid throughout the ownership changes. Only the physical barrel's placement owner changed. The client was an offline non-operator. No claim mod was installed.

The fixture counts identity resolutions and calls to the physical handler's `getSlots` and `getStackInSlot`. The [server and client extract](live.txt) records the three consecutive states while the same task remained open.

| Backing | Resolutions | Inventory calls | Tooltip |
| --- | ---: | ---: | --- |
| Authorized, five bread | 26 | 1,430 | [Five of 33](diagnostic-3.png) |
| Rival, 47 bread | 20 | 0 | [Access blocked](diagnostic-4.png) |
| Authorized again, five bread | 10 | 550 | [Five of 33 restored](diagnostic-5.png) |

The denied case was above the threshold of 33. The test checked zero task progress and required the task's diagnostic lines to contain only the timer and permission guidance. The prior reading disappeared. No owner, coordinates or observed amount appeared. Exact call counts vary with network and render timing. The denied phase requires at least one resolution and zero inventory calls. A separate instant-stock GameTest checks both teams' authorization and denies rival credit.

## Reproduction

From the core repository root, use Java 17 and a display or Xvfb. Set `LOOPBACK_EULA=true` after accepting the Minecraft EULA for disposable worlds. The first command generates launch settings without starting the test JVMs. Run the two commands consecutively, with port 25674 free.

```bash
./gradlew -p forge-1.20.1 --max-workers=2 -PdiagnosticTest -PmultiplayerTest -x downloadAssets runGameTestServer runClient
python3 -u tools/forge-1.20.1/diagnostics/run.py --core --proxy
```

The recorded run also used the saved draft from the [editor](../../clients.md) via `QUESTWEFT_DRAFT`. Without it the fixture supplies the same bread threshold, duration and grace. Ordinary diagnostics without `--proxy` still exercise denial of the linked endpoint itself.

The [verification extract](verification.txt) includes the packaged core hash, replay checks and all eight required combined GameTests. The core build passed 53 JVM tests with no skips.
