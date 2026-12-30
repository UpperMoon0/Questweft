# Recent readings on Forge 1.16.5

[Current reading](above-0.png) · [Machine objective](above-2.png) · [Permission denied](proxy-denied.png) · [Access restored](proxy-restored.png) · [Events](events.txt) · [Hashes](mods.sha256)

Keep the pointer over a visible active objective. Each arrow compares two adjacent server samples, oldest first. Up means the measured value rose, down means it fell, and right means no change. The arrows describe values even when a lower number would be better. A task retains at most six samples on the client. Denial or another unavailable status clears the trend, as does a change of team or task configuration. A gap over 2.5 seconds starts a fresh trend. No new packet or persistent field is required.

The [One Minute Factory test](../one-minute/README.md) ran again at 800×480 with the updated client and server core fixtures. The non-editor joined after restart. An authorized proxy over foreign physical backing showed only the denial, objective and timer. Restoring access showed five items. After the stock rose to twelve, the tooltip displayed the rise and a steady reading. All nine server objectives completed and both author and reader audits passed. This run used the earlier example adapter set in the linked hashes. It checks the stock tooltip on screen. Rolling throughput shares the client trend implementation but lacks a separate screenshot here.

The 86-test build includes a six-sample rollover with a maximum long value, denial, team change and delayed replies.
