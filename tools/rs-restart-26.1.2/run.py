"""Run serial loops in independent copies of the stopped seed. Never launch the original pack."""
import hashlib
from pathlib import Path
import shutil
import subprocess
import sys

BRANCHES = ('control', 'clean', 'crash')
root = Path(sys.argv[1]).resolve(strict=True)
vm = ['java', '-XX:ActiveProcessorCount=1', '-XX:TieredStopAtLevel=1', '-Xmx2g']
args = ['@libraries/net/neoforged/neoforge/26.1.2.76/unix_args.txt', 'nogui']


def run(server, phase):
    print(server.name, phase, flush=True)
    path = server / (phase + '.log')
    if path.exists():
        raise FileExistsError(path)
    with path.open('w') as stream:
        status = subprocess.run(vm + ['-Dweft.mode=' + phase] + args, cwd=server, timeout=360, stdout=stream,
                                stderr=subprocess.STDOUT).returncode
    text = path.read_text(errors='replace')
    expected = 71 if phase == 'crash' else 0
    if status != expected or 'AssertionError' in text or 'RS26 ' not in text:
        raise RuntimeError(f'{phase} exited {status}, check {path}')
    if phase in ('control', 'clean', 'crash') and 'RS26_CHECKPOINT' not in text:
        raise RuntimeError('No active checkpoint')
    if phase in ('control', 'resume') and 'RS26_DELIVERED' not in text:
        raise RuntimeError('No final delivery')
    with (server / 'exits.txt').open('a') as exits:
        print(phase, status, file=exits)


def manifest(server):
    files = [p.relative_to(server) for name in ('world', 'config', 'mods') for p in (server / name).rglob('*')
             if p.is_file()]
    return ''.join(hashlib.sha256((server / p).read_bytes()).hexdigest() + '  ' + str(p) + '\n' for p in sorted(files))


def branch(mode):
    if mode not in BRANCHES:
        raise ValueError(mode)
    destination = root / mode
    destination.mkdir()
    (destination / 'libraries').symlink_to((root / 'libraries').resolve())
    for name in ('world', 'config', 'mods'):
        shutil.copytree(root / name, destination / name)
    for name in ('eula.txt', 'server.properties'):
        shutil.copyfile(root / name, destination / name)
    if manifest(destination) != manifest(root):
        raise ValueError('Seed mismatch')
    (destination / 'seed.sha256').write_text(hashlib.sha256(manifest(destination).encode()).hexdigest())
    run(destination, mode)
    if mode == 'crash':
        owner = destination / 'world/ftbquests/00000000-0000-659c-0000-000000000001.json5'
        shutil.copyfile(owner, root / 'checkpoint-crash.json5')
    if mode != 'control':
        run(destination, 'resume')
    run(destination, 'verify')


if __name__ == '__main__':
    if not (root / 'mods/weftrestart.jar').is_file():
        raise ValueError('Expected a disposable copy produced by prepare.sh')
    if not (root / 'seed.log').exists():
        if (root / 'world').exists():
            raise ValueError('Expected an empty server root')
        run(root, 'seed')
    if 'RS26 seed ' not in (root / 'seed.log').read_text(errors='replace'):
        raise ValueError('Incomplete seed')
    for mode in sys.argv[2:] or BRANCHES:
        branch(mode)
