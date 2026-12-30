# Interrupted provider payment on NeoForge 26.1.2

Use JDK 25, Python 3.9+, the dedicated NeoForge 26.1.2.76 installation with
accepted EULA and the FTB jars listed in [results.txt](results.txt). Run from
here with a packaged Questweft 0.0.1 jar, a new disposable path and loopback
port 25736 free. Run only one version at a time. The recorded core binary
is the `extbuild5` candidate identified by SHA-256 in the results.

```sh
bash ../provider-recovery-1.21.1/run.sh "$installed_server" "$packaged_core_jar" 26.1.2 "$new_output"
python3 -B ../provider-recovery-1.21.1/audit.py "$new_output"
```

The [shared driver and reconciliation procedure](../provider-recovery-1.21.1)
use the 26.1.2 server quest accessor, [JSON5 chapter](../repeat-26.1.2/chapter.json5)
and world dimension layout on this version. Four separate server JVMs cover
the interrupted durable removal, replay fence, verified reversal before VOID,
a new purchase, verified settlement and final restart. The test provider uses
a vanilla barrel and a synchronous operation log. No storage adapter or
network client participates. The audit reads each paused world independently.

## Restore a complete cold backup

Use the stopped, successful output above and an unused rollback destination.
The [rollback results](rollback.txt) use core 35f4481 (extbuild8) to load the
paid extbuild5 world and test both a later purchase and an independent restore.

```sh
bash ../provider-recovery-1.21.1/rollback.sh "$new_output" "$rollback_core_jar" 26.1.2 "$rollback_output"
python3 -B ../provider-recovery-1.21.1/rollback_audit.py "$rollback_output"
```

The [shared procedure and limits](../provider-recovery-1.21.1#restore-a-complete-cold-backup)
apply here too. Restore the whole world, configuration and provider ledger
from one stopped checkpoint. The audit checks the 26.1.2 dimension region,
JSON5 team data and binary receipts in all three world trees.
