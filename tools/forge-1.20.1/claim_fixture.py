"""Resolve FTB Chunks 2001.3.9 literal mixin selectors for an isolated mapped GameTest."""
from pathlib import Path
import re
import sys
from zipfile import ZipFile, ZIP_DEFLATED

base = Path("forge-1.20.1/build")
cache = Path.home() / ".gradle/caches/forge_gradle/deobf_dependencies/dev/ftb/mods/ftb-chunks-forge"
source, = cache.glob("2001.3.9_mapped_official_1.20.1/*.jar")
dest = Path(sys.argv[1]).resolve()
if not dest.is_relative_to(base.resolve()):
    raise ValueError("Use a development run directory")
names = {}
for line in (base / "createSrgToMcp/output.srg").read_bytes().splitlines():
    if line.startswith(b"MD: "):
        _, key, _, name, _ = line.split()
        names.setdefault(key.split(b"/")[-1], set()).add(name.split(b"/")[-1])


def translate(match):
    key = match[0]
    value, = names[key]
    print(key.decode(), value.decode())
    return value


def remap(data):
    # Mixin annotations are string constants. Keep the rest of the class intact.
    cursor = 10
    result = bytearray(data[:cursor])
    slots = int.from_bytes(data[8:10], "big") - 1
    while slots:
        tag = data[cursor]
        slots -= 2 if tag in (5, 6) else 1
        if tag == 1:
            end = cursor + 3 + int.from_bytes(data[cursor+1:cursor+3], "big")
            text = re.sub(rb"m_[0-9]+_", translate, data[cursor+3:end])
            result += b"\x01" + len(text).to_bytes(2, "big") + text
        else:
            width = {3:4,4:4,5:8,6:8,7:2,8:2,9:4,10:4,11:4,12:4,15:3,16:2,17:4,18:4,19:2,20:2}
            end = cursor + 1 + width[tag]
            result += data[cursor:end]
        cursor = end
    return result + data[cursor:]


with ZipFile(source) as incoming, ZipFile(dest / source.name, "x", ZIP_DEFLATED) as out:
    for name in incoming.namelist():
        data = incoming.read(name)
        if "/mixin/" in name and name.endswith(".class"):
            data = remap(data)
        out.writestr(name, data)
