# Repeatable shared hand-ins on NeoForge 26.1.2.76

Follow the [shared driver instructions](../repeat-1.21.1/) with JDK 25. Supply matching server libraries, FTB jars, EULA acceptance and a core jar for this version. The driver uses this directory's JSON5 chapter and defaults, translates the subscriber's FTB and Minecraft API calls, and checks the newer player save and FTB JSON5 formats.

```sh
bash ../repeat-1.21.1/run.sh "$installed_server" "$core_jar" 26.1.2 "$new_output"
```

See [recorded results](results.txt).
