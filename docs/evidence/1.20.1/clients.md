# Reproducing the Forge 1.20.1 client checks

These commands use Java 17, Python 3.11 and a Linux display. For a headless machine use Xvfb with software OpenGL, e.g. `xvfb-run -a -s '-screen 0 1500x1080x24 -nolisten tcp'` before each client command. The Cloud runs used Mesa with `LIBGL_ALWAYS_SOFTWARE=1 LP_NUM_THREADS=2 ALSOFT_DRIVERS=null`. No account credentials are needed. Use an isolated checkout and disposable worlds only. Set `LOOPBACK_EULA=true` only after accepting the Minecraft EULA.

Place the five independent repositories alongside each other. Run from Questweft. The staging helper writes fresh directories under the Forge module build directory. Keep the staged files in place for the duration of the runs.

```bash
gradle=(./gradlew -p forge-1.20.1 --max-workers=2)
"${gradle[@]}" build
core=$(python3 tools/forge-1.20.1/stage.py --core-only)
for provider in Create Mekanism AE2 Refined-Storage
do
    (cd "../Questweft-$provider" && "${gradle[@]}" build "-PquestweftMaven=$core") || exit 1
done
repo=$(python3 tools/forge-1.20.1/stage.py)
pack=(-PstoragePack -PallIntegrations "-PquestweftMaven=$repo")
"${gradle[@]}" -Pacceptance "${pack[@]}" -x downloadAssets runGameTestServer
```

The loopback profiles resolve the development launch arguments with ForgeGradle. They replace the JavaExec main class with an argument collector, leaving the actual launches to Python. Generate each pair immediately before its run. Each profile uses the same output paths and loopback port 25674. Never run them concurrently or run another Gradle build against the module while the clients are active. The first output line gives the directory for the server, clients and logs. These test sources are excluded from the normal JAR.

## Two clients and reconnect

```bash
"${gradle[@]}" -PmultiplayerTest -x downloadAssets runGameTestServer runClient
QUESTWEFT_CAPTURE_HOVER=1 python3 -u tools/forge-1.20.1/loopback.py
```

The disposable GameTest has two slots. WeftA connects first, followed by WeftB. The server checks their name-based offline UUIDs. The clients compare FTB team progress and task tooltip replies. A stock threshold edit travels via EditObjectMessage. The first client shuts down and a new process reconnects as WeftA. A separate check reads the compressed player files directly. The remaining assertions cover payment races, shared claims, hopper credit, personal payment and a party split.

## Editor and non-operator diagnostics

Start with a fresh `build/run-client` under the Forge module. Set `onboardAccessibility:false`, `overrideWidth:1280` and `overrideHeight:800` on separate lines in its options.txt. Set `earlyWindowControl = false` in its config/fml.toml for a headless launch. The Cloud runs skipped the optional asset download. A development client still needs its assets directory to exist.

```bash
mkdir -p "${GRADLE_USER_HOME:-$HOME/.gradle}/caches/forge_gradle/assets"
export QUESTWEFT_DRAFT="$PWD/forge-1.20.1/build/saved-draft"
QUESTWEFT_CAPTURE_EDITOR=1 QUESTWEFT_EDITOR_PACK=1 "${gradle[@]}" -Pacceptance "${pack[@]}" -PeditorTest -x downloadAssets runClient
"${gradle[@]}" -PmultiplayerTest -PdiagnosticTest "${pack[@]}" -x downloadAssets runGameTestServer runClient
python3 -u tools/forge-1.20.1/diagnostics/run.py
```

The editor exercises FTB creation callbacks and widgets with a fixture registry search source. It saves the callback's task data as compressed NBT and its reopened title as text. The next GameTest reads that NBT in a fresh server process. The non-operator client checks the title and observes the stock goal as the server changes the input. This checks task serialization across processes independently from the multiplayer edit and reconnect. It does not reproduce a manual chapter authoring session.

## Reloading the edited world

With the multiplayer profile still active, set `previous` to the first line of the completed two-client run. The following command copies its server directory into a new disposable directory, starts a new GameTest JVM and connects WeftB from a fresh profile. The test looks up the saved task before creating any fixture chapter.

```bash
python3 -u tools/forge-1.20.1/loopback.py --restart "$previous"
```
