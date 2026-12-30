# One Minute Factory on Forge 1.16.5

[Import instructions](../../../../forge-1.16.5/examples/README.md#one-minute-factory) · [Server and reader events](events.txt) · [Author events](author/events.txt) · [Mod hashes](mods.sha256)

The 800×480 client used GUI scale 2. The two scrollable menus contained 187 and 186 rows, including 15 native task types. WeftA cancelled once, leaving the chapter empty, then saved a task at (2, 1.5) and authored the other eight over the FTB network. The compound configuration test covered scope, cancellation, saving, reopening and rejecting a duplicate reference locally. It did not send a tenth quest.

After a complete stop the harness installed the supplied chapter in place of the generated one. WeftB joined as a non-editor on restart. All nine task IDs, settings and initial zero readings were checked. The server supplied test inventory, power and network state. Each task required at least 1,200 ticks. The reader saw all nine results and WeftA received no credit. The top-level PNGs are the reader's above-target frames. The [author directory](author) includes placement, Cancel, Save and the menu endpoints.

Use the author fixture with matching mapped and server adapters. Pass `--example forge-1.16.5/examples/chapters/000000000071A001.snbt` to [run.py](../../../../tools/forge-1.16.5/author/run.py). Verify the archived evidence from the repository root.

```sh
python3 -B tools/forge-1.16.5/author/example.py docs/evidence/1.16.5/one-minute
python3 -B tools/forge-1.16.5/author/menu_audit.py docs/evidence/1.16.5/one-minute/author
```
