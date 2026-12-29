# Player diagnostics on Forge 1.12.2

[Issue 14](https://github.com/UpperMoon0/Questweft/issues/14) · [Client and server observations plus SHA-256](audit.txt) · [Fixture](../../../../tools/forge-1.12.2/diagnostics)

Core d2db65b, Questweft 0.0.1, Forge 14.23.5.2864, Zulu 8u514, FTBLib 2985811, FTB Quests 3156637 and Item Filters 3003364. A packaged dedicated server accepted real local Forge connections from mapped clients with deterministic offline names WeftA and WeftB on different teams. Both were non-operators. Client sessions were sequential. Both server processes checked the distant chunk stayed unloaded during observation and that subscriptions drained after disconnect.

In the same open quest panel, WeftA saw [blocked prerequisite](WeftA-0.png), [missing binding](WeftA-1.png), [unloaded target](WeftA-2.png), [measured zero](WeftA-3.png), [denial](WeftA-4.png), [below target](WeftA-5.png), [active](WeftA-6.png), [reset](WeftA-7.png), [repaired](WeftA-8.png) and [rate window](WeftA-9.png). The server changed real chest contents and bindings. A test StockIdentity resolver temporarily redirected the view to another team's bound chest to test authorization. This does not exercise an external claim plugin. The rate window was idle. Progress in audit rows always refers to the stock task.

After a clean process restart [WeftB](WeftB-0.png) saw a missing link with no count or coordinates. [WeftA](WeftA-reconnect.png) saw eight items and positive progress. Images are native 854 × 480 captures. The stock task uses a 1,200 tick goal and ten ticks of grace.

## Repeat

Prepare the isolated server and Java 8 build as in [hand-in results](../hand-in-results.md). From tools/forge-1.12.2 with DISPLAY set to an isolated X server and ForgeGradle dependencies cached, run the following commands. The runner prints a new disposable directory. Substitute that path in the final command before another run replaces the screenshots.

```sh
(cd ../../forge-1.12.2 && bash gradlew --offline --no-daemon --max-workers=1 build)
bash compile-fixture.sh diagnostics
bash diagnostics/run.sh
python3 diagnostics/audit.py diag-run.XXXXXX
```
