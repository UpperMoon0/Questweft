"""Check saved proof independently of the client and server callbacks."""
import gzip
import itertools
from pathlib import Path
import re
import sys
import zlib

root = Path(sys.argv[1])
crossed = (root / 'crossing').exists()
server = root / 'server'
world = server / 'world'
payer = '7bbdb0b1-1967-335b-be5d-3c1a10fe3328'
rival = '825aeb94-1e3d-361c-9365-6e51a5ac3ebb'
operation = '8caf79ba-7802-45ca-b069-02d7d2281301'


def require(condition, reason):
    if not condition:
        raise ValueError(reason)


chapter = (server / 'config/ftbquests/quests/chapters/000000000071A001.snbt').read_text()
require('threshold: 96L' in chapter and 'filter: "minecraft:bread"' in chapter, 'wrong stock goal')
for team, expected in ((payer, {'71A010': 37, '71A017': 1}), (rival, {'71A010': 96 if crossed else 5})):
    text = (world / 'ftbquests' / (team + '.snbt')).read_text()
    rows = re.search(r'task_progress:\s*\{([^}]*)\}', text).group(1)
    found = {key: int(value) for key, value in re.findall(r'0000000000(71A01[07]):\s*(\d+)', rows)}
    require(found == expected, (team, found))
    if '000000000071A019' in chapter:
        held = re.search(r'000000000071A019:\s*(\d+)', rows)
        require((int(held[1]) if held else 0) == (40 if team == rival and crossed else 0),
                'sustained duration mismatch')
    require('can_edit: ' + str(team == payer).lower() in text, 'wrong editing permissions')

player = gzip.decompress((world / 'playerdata' / (payer + '.dat')).read_bytes())
fields = [b'\x01\x00\x05Count\x04', b'\x01\x00\x04Slot\x00', b'\x08\x00\x02id\x00\x0fminecraft:bread']
inventory = b'\x09\x00\x09Inventory\x0a\x00\x00\x00\x01'
require(any(inventory + b''.join(order) + b'\0' in player for order in itertools.permutations(fields)),
        'expected one stack of four bread in slot zero')
require(player.count(b'\x03\x00\x07XpTotal' + bytes(4)) == 1, 'unexpected payout')
require(player.count(b'\x0a\x00\x13questweft:v1:71a017') == 1 and
        player.count(b'\x04\x00\x05units' + (1).to_bytes(8, 'big')) == 1, 'wrong personal units')
[receipt] = (world / 'questweft/hand-ins').glob('*.receipt')
data = receipt.read_bytes()
require(receipt.stem == operation and operation.encode() in data and data.count(payer.encode()) == 2
        and b'minecraft:bread' in data and b'SETTLED' in data, 'unexpected operation receipt')

# These two barrels occupy chunk (0, 0). Verify the actual saved slots, even when
# the quest clamps its displayed progress to a smaller target.
region = (world / 'region/r.0.0.mca').read_bytes()
start = int.from_bytes(region[:3], 'big') * 4096
require(start and region[start + 4] == 2, 'expected a zlib-compressed origin chunk')
chunk = zlib.decompress(region[start + 5:])
for x, counts in ((5, [37]), (6, [64, 33] if crossed else [5])):
    coords = b''.join(b'\x03\x00\x01' + key + value.to_bytes(4, 'big')
                      for key, value in ((b'x', x), (b'y', 80), (b'z', 5)))
    header = coords + b'\x09\x00\x05Items\x0a' + len(counts).to_bytes(4, 'big')
    offset = chunk.index(header) + len(header)
    for slot, amount in enumerate(counts):
        fields = [b'\x01\x00\x05Count' + bytes([amount]), b'\x01\x00\x04Slot' + bytes([slot]),
                  b'\x08\x00\x02id\x00\x0fminecraft:bread']
        require(any(chunk.startswith(b''.join(order) + b'\0', offset) for order in itertools.permutations(fields)),
                f'unexpected bread in barrel x={x}, slot={slot}')
        offset += sum(map(len, fields)) + 1
    require(chunk.startswith(b'\x08\x00\x02id\x00\x10minecraft:barrel', offset), 'wrong block entity')

print('WEFT_DISK target=96 ownerStock=37 rivalStock=%d rivalProgress=%d held=4 personal=1 team=1 rivalPaid=0 xp=0 settled=1'
      % ((97, 96) if crossed else (5, 5)))
