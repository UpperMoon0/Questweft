# A connected Forge 1.20.1 server under repeated stock changes

One production client stayed connected over loopback for 6,000 counted ticks (04:54:13 to 04:59:48 UTC). A data pack changed bread in one of two linked barrels 150 times. The player opened the filtered target list and highlighted the second barrel through keyboard input. All 32 linked tasks saved 2/8. The server flushed saves and reloaded resources at 1,200, 2,800 and 4,400 ticks. Its final overworld query found no force-loaded chunks. See the [checked transcript and measurements](report.txt) and [client view](connected.png).

The Minecraft JFR interval includes login and client startup, covering 432.954 seconds. The server sent 5,352 packets (1,633,988 bytes) and received 350 (9,824 bytes) across all protocols. These are reported packet sizes before transport overhead. See [task-specific accounting](../traffic/) for the separate grid workload. Fifteen collections took 4.273 seconds in total. Post-collection heap rose from 219.5 to 251.8 MB and ended at 221.9 MB. A single run cannot rule out slower leaks. The profiler's sampled server tick metric had median 18.88 ms, p99 198.91 ms and maximum 1,668.43 ms. With other concurrent workloads on this Cloud host even this small installation exceeded 50 ms at the tail. Avoid flushing and reloading during time-sensitive gameplay. No sustained machine capacity guarantee follows from the synthetic trial.

## Repeat

Prepare the [installed fixture](../../packaged/) using JDK 17 with jfr on PATH and the exact JARs in the transcript. The recorded intermediate Core build predates the selector and automatic item changes. The client runs under Xvfb using Mesa software rendering. After accepting the EULA, from tools/forge-1.20.1/packaged use a new absolute CANDIDATES folder containing the built Core JAR.

```sh
export QUESTWEFT_EULA=true
python3 -B gameplay.py core
xvfb-run -a -s '-screen 0 1200x800x24 -nolisten tcp' python3 -B connected.py "$CANDIDATES/core" "$CANDIDATES/pair"
python3 -B connected_report.py "$CANDIDATES/pair" "$CANDIDATES"
```

The pair uses port 25792 on loopback with offline WeftA. The checker verifies binary hashes on both sides, saved progress, session markers, diagnostic feedback, three reloads, saves and the final player count. Keep the raw JFR local as it can include environment and host details.
