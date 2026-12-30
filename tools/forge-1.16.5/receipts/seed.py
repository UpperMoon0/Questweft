"""Create new, disposable v1 receipt histories. Never target a real world."""
from pathlib import Path
import struct, sys, uuid, zlib

def utf(text):
    raw = str(text).encode('ascii')
    return struct.pack('>H',len(raw)) + raw

def record(prefix, stage):
    data = prefix + utf(stage)
    return data + struct.pack('>Q',zlib.crc32(data))

def seed(root, count):
    root.mkdir(parents=True,exist_ok=False)
    for i in range(1,count+1):
        op = uuid.UUID(int=i)
        prefix = (struct.pack('>I',1) + utf(op) + b'\x01' + utf(uuid.UUID(int=200000+i))
                  + utf(uuid.UUID(int=400000+i)) + struct.pack('>qq',1,2)
                  + utf('minecraft:bread') + struct.pack('>iq',1,0))
        (root/(str(op)+'.guard')).write_bytes(record(prefix,'PENDING'))
        (root/(str(op)+'.receipt')).write_bytes(record(prefix,'SETTLED' if i%10 else 'DEBITED'))

if __name__ == '__main__':
    seed(Path(sys.argv[1]),int(sys.argv[2]))
