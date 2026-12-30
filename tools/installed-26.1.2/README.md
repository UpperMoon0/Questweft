# Minecraft 26.1.2 installation

Follow the [shared Linux setup](../installed-1.21.1/) in the sibling directory with JDK 25, NeoForge 26.1.2.76 and the [26.1.2 manifests](../../docs/evidence/26.1.2/installed/). The two supported profiles are core and core with Refined Storage. The latter includes all adapters available on this target. The client profiler uses the installer’s PROCESS_MINECRAFT_JAR processor and the official game manifest. If needed, provide the manifest-pinned LWJGL FreeType jars for Linux under the client-libraries directory beside the new profile.

```sh
cd ../installed-1.21.1
export DISPLAY=:87
python3 matrix.py 26.1.2 "$base" "$pack" "$dedicated"
python3 client_profile.py "$base" "$profile" "$JAVA_HOME/bin/java"
python3 -B play.py "$profile" "$dedicated" "$clients" core refined_storage
python3 -B verify.py "$dedicated" "$clients" "$evidence" core refined_storage
```
