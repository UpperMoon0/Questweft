"""Seed a disposable 1.16.5 world using native NBT, before the first server boot."""
import gzip
from pathlib import Path
from struct import pack, Struct
import sys


# Only the six tag types used in this fixed ASCII document. Each value includes
# its tag byte. Compound members insert names, lists remove the repeated tag.
def _name(text):
    data = text.encode("ascii")
    return pack(">H", len(data)) + data


def _tag(value):
    if type(value) is bool:
        return pack(">BB", 1, value)
    if type(value) is int:
        return pack(">Bi", 3, value)
    if type(value) is str:
        return b"\x08" + _name(value)
    if type(value) is list:
        # Only the flat preset's list of layer compounds is used.
        if not all(type(child) is dict for child in value):
            raise TypeError("expected layer compounds")
        return pack(">BBi", 9, 10, len(value)) + b"".join(_tag(child)[1:] for child in value)
    if type(value) is dict:
        data = bytearray(b"\x0a")
        for name, child in value.items():
            encoded = _tag(child)
            data += encoded[:1] + _name(name) + encoded[1:]
        return bytes(data) + b"\x00"
    if type(value) is bytes and len(value)==9 and value[0]==4:
        return value
    raise TypeError(type(value))


def seed_world(world, seed=1048576):
    """Write level.dat exclusively. Set level-type=default in server.properties."""
    world = Path(world)
    world.mkdir(parents=True, exist_ok=True)
    for existing in ("level.dat", "level.dat_old", "session.lock", "region", "DIM-1", "DIM1", "dimensions"):
        if (world/existing).exists():
            raise FileExistsError(world/existing)
    number = pack(">Bq", 4, seed)
    layers = [{"block": "minecraft:"+block, "height": height} for block,height in
              (("bedrock",1), ("dirt",2), ("grass_block",1))]
    dimensions = {"minecraft:overworld": {
        "type": "minecraft:overworld",
        "generator": {"type": "minecraft:flat", "settings": {
            "biome": "minecraft:plains", "features": False, "lakes": False,
            "layers": layers, "structures": {"structures": {}}
        }}
    }}
    for name, source in (("nether", {"type": "minecraft:multi_noise", "preset": "minecraft:nether"}),
                         ("end", {"type": "minecraft:the_end"})):
        kind = "minecraft:the_"+name
        dimensions[kind] = {"type": kind, "generator": {
            "type": "minecraft:noise", "seed": number, "settings": "minecraft:"+name,
            "biome_source": dict(source, seed=number)
        }}
    payload = _tag({"Data": {
        "DataVersion": 2586, "version": 19133, "LevelName": world.name,
        "Version": {"Id": 2586, "Name": "1.16.5", "Snapshot": False},
        "GameType": 0, "hardcore": False, "allowCommands": False, "initialized": False,
        "WorldGenSettings": {"seed": number, "generate_features": False, "bonus_chest": False,
                             "dimensions": dimensions}
    }})
    target = world/"level.dat"
    with target.open("xb") as stream:
        stream.write(gzip.compress(payload[:1] + _name("") + payload[1:], mtime=0))
    return target


def read_nbt(path):
    """Read trusted fixture saves. Skip array contents that these tests never inspect."""
    with gzip.open(path, "rb") as stream:
        def scalar(code):
            fmt = Struct(">" + code)
            return fmt.unpack(stream.read(fmt.size))[0]

        def text():
            return stream.read(scalar("H")).decode("utf-8", errors="replace")

        def payload(kind):
            if 1 <= kind <= 6:
                return scalar("xbhiqfd"[kind])
            if kind == 8:
                return text()
            if kind == 9:
                item = scalar("B")
                return [payload(item) for _ in range(scalar("i"))]
            if kind == 10:
                fields = {}
                while (child := scalar("B")):
                    name = text()
                    fields[name] = payload(child)
                return fields
            if kind in (7, 11, 12):
                # None of the settings checked here use raw arrays.
                stream.read(scalar("i") * {7: 1, 11: 4, 12: 8}[kind])
                return None
            raise ValueError("Unknown NBT tag " + str(kind))

        if scalar("B") != 10 or text() != "":
            raise ValueError("Missing level root")
        return payload(10)


def verify_world(world, seed=1048576):
    """Read back the actual saved generator. Only for trusted disposable fixture saves."""
    data = read_nbt(Path(world)/"level.dat")["Data"]
    settings = data["WorldGenSettings"]
    dims = settings["dimensions"]
    generator = dims["minecraft:overworld"]["generator"]
    flat = generator["settings"]
    layers = [(item["block"], item["height"]) for item in flat["layers"]]
    if (data["DataVersion"] != 2586 or settings["seed"] != seed
            or generator["type"] != "minecraft:flat" or flat["biome"] != "minecraft:plains"
            or layers != [("minecraft:bedrock", 1), ("minecraft:dirt", 2), ("minecraft:grass_block", 1)]
            or not {"minecraft:the_nether", "minecraft:the_end"}.issubset(dims)):
        raise ValueError("Unexpected world generation settings")
    return "flat seed=" + str(seed) + " layers=bedrock/1,dirt/2,grass_block/1 dimensions=" + ",".join(sorted(dims))


if __name__ == "__main__":
    if len(sys.argv) not in (2,3):
        raise SystemExit("python3 -B flat.py NEW_WORLD_DIRECTORY [SEED]")
    print(seed_world(Path(sys.argv[1]), int(sys.argv[2]) if len(sys.argv)==3 else 1048576))
