"""Read only the saved NBT, team JSON5 and binary journals, never the server log."""
from pathlib import Path
from io import BytesIO
from uuid import UUID
import gzip
import hashlib
import re
import struct
import sys
import zlib

if not __debug__:
    raise RuntimeError("This audit requires assertions")


def uid(text):
    return str(UUID(bytes=hashlib.md5(text.encode()).digest(), version=3))


players = [uid("OfflinePlayer:Weft" + suffix) for suffix in "ABC"]


class Reader(BytesIO):
    def unpack(self, fmt):
        return struct.unpack(">" + fmt, self.read(struct.calcsize(">" + fmt)))[0]

    def string(self):
        return self.read(self.unpack("H")).decode()

    def nbt(self, tag):
        if 1 <= tag <= 6:
            return self.unpack("bhiqfd"[tag - 1])
        if tag == 8:
            return self.string()
        if tag == 9:
            element = self.unpack("B")
            return [self.nbt(element) for _ in range(self.unpack("i"))]
        if tag == 10:
            result = {}
            while element := self.unpack("B"):
                key = self.string()
                result[key] = self.nbt(element)
            return result
        return self.read(self.unpack("i") * {7: 1, 11: 4, 12: 8}[tag])


def player(path, identity):
    data = Reader(gzip.decompress((path / 'players/data' / (identity + '.dat')).read_bytes()))
    assert data.unpack("B") == 10 and data.string() == ""
    root = data.nbt(10)
    assert not data.read()
    held, = root["Inventory"]
    assert held["Slot"] == 0 and held["id"] == "minecraft:bread"
    neo = root.get("NeoForgeData", {})
    units = {int(key.split(":")[-1], 16): value["units"] for key, value in neo.get("PlayerPersisted", {}).items()
             if key.startswith("questweft:v1:")}
    return held["count"], units, root.get("XpTotal", 0), neo.get("questweft:last_debit")


def receipt(path):
    raw = path.read_bytes()
    r = Reader(raw)
    assert r.unpack("i") == 1 and r.string() == path.stem and r.unpack("B") == 1
    result = (r.string(), r.string(), r.unpack("q"), r.unpack("q"), r.string(), r.unpack("i"), r.unpack("q"), r.string())
    assert r.unpack("q") == zlib.crc32(raw[:-8]) and not r.read()
    return result


def team(path, identity, progress, reward):
    data = (path / 'ftbquests' / (identity + '.json5')).read_text()
    assert 'uuid: "' + identity.replace('-', '') + '"' in data

    def section(key):
        body = re.search(r'\b' + key + r':\s*\{([^}]*)\}', data)[1]
        return {k: int(v) for k, v in re.findall(r'"([^"]+)":\s*(\d+)', body)}

    assert section('task_progress') == {str(k): v for k, v in progress.items()}
    claimed = section('claimed_rewards')
    assert list(claimed) == ([f'{0:032x}:{reward:016x}'] if reward else [])
    assert all(v > 0 for v in claimed.values())


def audit(root, step):
    party = step == 'party'
    phases = ['crash', 'move', 'recover', 'verify'] if party else ['crash', 'recover', 'verify']
    op = uid('receipt-' + step)
    previous = {}
    for phase in phases:
        path = root / step / phase
        crash = phase == 'crash'
        directory = path / 'questweft/hand-ins'
        assert directory.is_dir(), f"Missing checkpoint {path}"
        entries = {p.stem: receipt(p) for p in directory.glob('*.receipt')}
        guards = {p.stem: receipt(p) for p in directory.glob('*.guard')}
        assert guards == {k: v[:-1] + ('PENDING',) for k, v in entries.items()}
        assert all(entries[k][:-1] == v[:-1] for k, v in previous.items())
        assert phase != 'verify' or entries == previous
        previous = entries
        identity = entries[op][1]
        data = [player(path, who) for who in (players if party else players[:1])]
        expected = {}
        grants = []

        def payment(key, who, task, stage='SETTLED', amount=3, before=0):
            expected[key] = (who, identity, task-1, task, 'minecraft:bread', amount, before, stage)

        if party:
            task = 0x753003
            grants = ['SETTLED']
            for index, who in enumerate(players):
                partial = who + '-partial-'
                payment(uid(partial + '1'), who, task, amount=1, before=min(index, 1))
                payment(uid(partial + '2'), who, task, amount=2, before=1 if not index else 3)
                if index != 2:
                    assert data[index] == (9, {task: 3}, 7 if not index else 0, uid(partial + '2'))
            payment(op, players[2], task+3, 'PENDING' if crash else 'SETTLED')
            if not crash:
                payment(uid('mid-credit'), players[2], task+5, 'DEBITED' if phase == 'move' else 'SETTLED')
            units = {task: 3, task+3: 3}
            if not crash:
                units[task+5] = 3
            assert data[2] == (6 if crash else 3, units, 0, op if crash else uid('mid-credit'))
            progress = {task: 3} if crash else units
            team(path, identity, progress, task+1)
        else:
            task = 0x751003
            shared = step in ['claim', 'split']
            retry = step in ['before', 'xp']
            assert identity == players[0]
            payment(op, identity, task, ('PENDING' if retry or step == 'removed' else 'SETTLED')
                    if crash else ('VOID' if retry else 'SETTLED'))
            if retry and not crash:
                payment(uid('fresh'), identity, task)
            debited = not (crash and retry)
            paid = debited and not (crash and step == 'claim')
            assert data[0] == (5 if debited else 8, {task: 3} if debited and not shared else {},
                               7 if paid else 0, (uid('fresh') if retry else op) if debited else None), data
            progress = {} if crash and (retry or step == 'removed') else {task: 3}
            team(path, identity, progress, task+1 if shared and not crash else None)
            if shared:
                grants = ['PENDING'] if crash else (['SETTLED', 'VOID'] if step == 'claim' else ['SETTLED'])
        rewards = {k: v for k, v in entries.items() if v[4] == 'shared_xp'}
        assert sorted(v[-1] for v in rewards.values()) == grants
        for key, value in rewards.items():
            expected[key] = (players[0], identity, task-1, task+1, 'shared_xp', 7, 1, value[-1])
        assert entries == expected, (entries, expected)
        print(f'AUDIT {step} {phase} op={op} {entries[op][-1]} team={identity} '
              f'bread/units/XP={[v[:3] for v in data]} progress={progress} receipts={len(entries)} '
              f'grants={sorted((k,v[-1]) for k,v in rewards.items())}')


if __name__ == '__main__':
    for name in sys.argv[2:] or 'before removed credited xp claim split party'.split():
        audit(Path(sys.argv[1]) / 'checkpoints', name)
