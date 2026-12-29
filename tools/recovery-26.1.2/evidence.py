"""Check TCP replies and process markers against audited checkpoints and print a compact record."""
from pathlib import Path
import argparse
import hashlib
from audit import audit, uid, players

parser = argparse.ArgumentParser(description=__doc__)
parser.add_argument("base", type=Path)
parser.add_argument("steps", nargs="*")
parser.add_argument("--exits", type=Path, help="stdout captured from run.sh")
options = parser.parse_args()
base = options.base
steps = options.steps or 'before removed credited xp claim split party'.split()
client = (base / "client.log").read_text() if steps != ["party"] else ""
exits = options.exits.read_text().splitlines() if options.exits else None
print("Minecraft 26.1.2 / NeoForge 26.1.2.76 / loopback port 25701")
print("Server input SHA-256 before adding the test subscriber")
for line in (base / "inputs.sha256").read_text().splitlines():
    digest, filename = line.split(maxsplit=1)
    name = Path(filename).name
    if name in {"HandInServer.java", "run.sh"}:
        assert digest == hashlib.sha256(Path(__file__).with_name(name).read_bytes()).hexdigest(), name
    print(digest, name)
for step in steps:
    print()
    phases = ['crash', 'move', 'recover', 'verify'] if step == 'party' else ['crash', 'recover', 'verify']
    for phase in phases:
        log = (base / f'{step}-{phase}.log').read_text()
        if exits is not None:
            status = 71 if phase in ['crash', 'move'] else 0
            marker = f'HAND_IN_EXIT {step} {phase} {status}'
            assert exits.count(marker) == 1
            print(marker)
        if phase == 'crash' or phase == 'move':
            assert f'HAND_IN_HALT {step} operation=' in log
        else:
            assert f'HAND_IN_PASS {step} {phase}' in log
        for line in log.splitlines():
            if phase != 'verify' and line.startswith(('HAND_IN_RECEIPT', 'HAND_IN_REWARD', 'HAND_IN_PARTIAL')):
                print(line)
            if line.startswith(('HAND_IN_LEDGER', 'HAND_IN_HALT', 'HAND_IN_PASS', 'HAND_IN_DENIED',
                                'HAND_IN_OPERATOR', 'HAND_IN_AUTO', 'HAND_IN_MOVE', 'HAND_IN_CREDIT')):
                print(line)
        if phase in ['recover', 'verify'] and step != 'party':
            marker = next(s for s in log.splitlines() if s.startswith('HAND_IN_CONNECTED '))
            _, number, payer = marker.split()
            assert payer == players[0]
            part = client.split(f'RECOVERY_CONNECT {number}\n', 1)[1].split('RECOVERY_CONNECT ', 1)[0]
            assert f'RECOVERY_READY {number} WeftA {payer}' in part
            payment = 'deliver' if step in ['claim', 'split'] else 'personal 751003'
            replay = f'RECOVERY_REPLAY {number} questweft {payment} 3 {uid("receipt-" + step)}'
            assert replay in part
            after = part.split(replay)[1]
            assert "Existing operation. No new payment attempted." in after
            verified = f'RECOVERY_VERIFIED {number} 5 bread, 3 progress, 7 XP'
            assert verified in after
            print(marker)
            print(replay)
            print(verified)
    audit(base / 'checkpoints', step)
