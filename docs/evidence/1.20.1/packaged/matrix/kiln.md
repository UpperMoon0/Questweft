# Scripted furnace completion on Forge 1.20.1

The [installed server](kiln-server.txt) registered two types through KubeJS Forge 2001.6.5-build.26 with Rhino 2001.2.2-build.17. A [production integrated client](kiln.txt) opened a copy with the same JAR manifest. The dedicated launch checked registration and unbound callbacks. The player-login test ran on the integrated server using the corrected kiln.js. See the [client capture](../kiln.png).

The server recipe converts one gravel to flint in 40 ticks. The script places an isolated furnace, inserts gravel and coal, then checks the empty input slot and exactly one flint in the result slot. In an initial trial the login bind replaced the furnace link and saved no kiln progress. The fixture now adds the furnace just before reporting the completed recipe, after that bind. It sends the real input, output and recipe ID twice with one operation token. The stopped team's SNBT shows one kiln unit alongside the separate bread and water tests (3 and 250). The proof assumes a closed test furnace with no other input or output path. Scripts remain trusted reporters.

## Reproduction

Use the [installed setup](../README.md#optional-kubejs) and a fresh CANDIDATES directory containing the built Core JAR. In tools/forge-1.20.1/packaged with QUESTWEFT_EULA=true after acceptance, run the following. Set CLIENT to the directory printed by integrated.py.

```sh
python3 -B -c 'from dedicated import run, Path, os; run(Path(os.environ["CANDIDATES"]), "kiln", "core", bridge=True, live=True)'
python3 -B summarize.py "$CANDIDATES/kiln"
xvfb-run -a -s '-screen 0 1200x800x24 -nolisten tcp' python3 -B integrated.py "$CANDIDATES/kiln"
python3 -B client_report.py kiln="$CLIENT"
```
