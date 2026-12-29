# NeoForge 1.21.1 stock backing permissions

The test uses the multiplayer development source set with one offline, non-operator player named WeftDiag. FTB's quest screen stays open on the same task and the player's linked endpoint remains authorized. The test registers a canonical stock identity for that barrel and mirrors another barrel's inventory to model a proxy. The backing owner is changed using the production placement index. There is no third-party storage or claims mod in this profile.

Use JDK 21 and a display of at least 1100 × 720. In this directory run `bash prepare.sh` and pass its first output line, the path to a temporary project, to `python3 run.py "$project"`. The controller creates a new GameTest world at `127.0.0.1:25694`, checks the server exit status and checks the three client screenshots. Only the disposable test environment contains the fixture.

The server checks its own team progress after each capture. The client checks live tooltip lines, rejects any disclosure of the other owner's 59 items and captures the quest screen before, during and after the change. Readings are expected to be 8, denied and 12. The last quantity differs from the first to distinguish a fresh reply from an old one.

## Captured result

The [GameTest run](evidence/results.txt) passed. The same quest screen showed [8 items](evidence/permitted.png), [access blocked](evidence/denied.png) and [12 items](evidence/restored.png). The server recorded 160, 0 and 20 sustained ticks at the corresponding checkpoints. Denial reset progress despite the 80-tick grace period. The simulated proxy exercises Questweft's backing check, without installing a separate proxy mod.
