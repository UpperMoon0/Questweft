# Team changes on Minecraft 26.1.2

Follow the [shared scenario and audit](../transitions-1.21.1/) with JDK 25, NeoForge 26.1.2.76 and matching FTB Library, Teams and Quests jars. Use FTB Chunks 26.1.2.11 from the local Gradle cache. The driver translates the FTB Teams profile and Minecraft player-load calls and uses the JSON5 chapters on this version.

```sh
bash ../transitions-1.21.1/run.sh "$installed_server" "$packaged_core_jar" 26.1.2 "$new_output"
```

See [recorded results](results.txt), the [installed TCP checks](../../docs/evidence/26.1.2/installed/#switching-dedicated-servers) and [interrupted payment recovery](../recovery-26.1.2/).
