# Removing and restoring Refined Storage

Use a disposable, completed author run from [the seven-objective profile](../editor-network-1.21.1/) or [the four-objective profile](../client-26.1.2/). Keep the matching JDK on PATH (21 or 25), the original project directory printed by prepare.sh, the author directory and the same trusted adapter pack. The 26.1.2 project must include the current main classes and mixins. The test replaces the temporary Loopback class in a separate copy. The original chapter and adapter pack are never modified.

~~~sh
# From tools/missing-pack, run the command for the selected profile.
python3 run.py 1.21.1 "$project" "$author" "$pack"
python3 run.py 26.1.2 "$project" "$author" "$pack"
# Optional TCP client and live furnace on 26.1.2. Requires a display.
python3 ../client-26.1.2/run.py "$project" "$pack" absent "$author"
~~~

Each server writes the chapter with FTB saveNow and shuts down. Before the fix, FTB Quests 26.1.2.10 rejected the chapter with `Invalid task type 'questweft_refined_storage:online'`. Removing the two jars now makes online and disk usage inert. The editor rejects the missing disk as a stock item and accepts bread. The server retains the adapter configuration and exact original task type. It sends an inactive task to clients without the provider's private settings. The fallback applies only to absent Questweft adapters supported on the selected version. It does not handle missing hard dependencies of an installed adapter, arbitrary foreign task types or removed keys of an installed adapter.

| Version | Original tasks | Without RS | Restored | Chapter SHA-256 after both writes |
| --- | ---: | ---: | ---: | --- |
| [1.21.1](1.21.1/results.txt) | 7 | 5 active | 7 active | `ae653d00aeded7ee1b4fa856d72fe05e02427c47a3fbe26b3e791e87da46aaf4` |
| [26.1.2](26.1.2/results.txt) | 4 | 2 active | 4 active | `1d139fd88e4bead17c7c50cbe0b5020135f640f6e02af05d7303d6bde65178f2` |

The recorded chapter IDs come from earlier networked authors. New author runs assign new IDs and hashes. Each run compares its own before and after bytes and requires every restored timer to be 1,200 ticks. The test checks objective definitions, not progress accumulated before uninstalling. It removes RS and its adapter together. Other adapter removals have no live replay here.

The [26.1.2 non-operator client](26.1.2/client.txt) received two unavailable tasks in the authored chapter and opened the [restore guidance](26.1.2/absent.png). Task paste was disabled and the progress header omitted the internal sentinel. In the same session a real furnace went from [zero](26.1.2/slow.png) to [one smelt](26.1.2/smelt.png). The header showed 0:00 / 0:10 and the tooltip reported one of two items in 600 ticks with 200 sustained ticks remaining. The server checked the physical ingot. The missing-provider driver reuses stages 11–13 of the diagnostics fixture, replacing its prerequisite check with the inactive task.
