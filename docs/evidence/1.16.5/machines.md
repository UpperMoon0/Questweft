# Active mill and factory restart on Forge 1.16.5

The five dedicated processes used the [pinned versions and commits](editor.md), including core c933b75. [Raw counters](machines.json) and [packaged JAR hashes](machines.sha256) cover Questweft [#12](https://github.com/UpperMoon0/Questweft/issues/12), [Create #3](https://github.com/UpperMoon0/Questweft-Create/issues/3) and [Mekanism #3](https://github.com/UpperMoon0/Questweft-Mekanism/issues/3).

Each fresh world had the same seed and two deterministic offline team IDs, with no connected clients. The fixture asserted that the target chunk was absent before requesting a ticket. It waited for entity ticking, placed a motor, shaft, millstone and basic smelting factory, linked the two machines to WeftA and fed four cobblestone and four iron ore. The factory received energy each tick. The test compared inventory, pending inputs and task progress every observed tick.

| Boundary | Gravel | Iron | Pending | Owner | Rival |
| --- | ---: | ---: | ---: | ---: | ---: |
| All three checkpoints | 1 | 2 | 5 | 3 | 0 |
| Clean and forced reload | 1 | 2 | 5 | 3 | 0 |
| All three finishes | 4 | 4 | 0 | 8 | 0 |

The uninterrupted case continued after the checkpoint. The clean case stopped normally. The forced case halted with exit 72 immediately after a flushed FTB and world save. Both restarted with the target chunk unloaded. These checks prove recovery after a checkpoint. They do not cover a torn write or a kill between independent saves. Uptime counts consecutive observed ticks of mill rotation within the current process.

## Repeat

Use a disposable template with EULA accepted, Forge 36.2.42 and Minecraft server JARs, libraries, and mods containing the four adapters and pinned dependencies. Leave out the core. The build adds subscribers to a separate copy of the core and produces a reobfuscated test JAR. Never distribute that copy. Run from the core checkout with a Gradle-compatible JVM and JAVA8 set to a JDK 8 directory.

```sh
work=$(mktemp -d)
fixture=tools/forge-1.16.5
bash "$fixture/factory/build.sh" "$work/build" -Porg.gradle.java.installations.paths="$JAVA8"
PATH="$JAVA8/bin:$PATH" bash "$fixture/restarts/run.sh" "$server" "$work/build/disposable-only.jar" "$work/runs"
```

The later load benchmark moved its own sampling callback into the overworld tick. That callback stays disabled in these restart runs. Rebuilds can therefore have a different test JAR hash.
