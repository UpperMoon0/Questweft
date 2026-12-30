"""Print relevant class names and registry constants from the installed provider archives."""
from hashlib import sha256
from pathlib import Path
import re
import sys
from zipfile import ZipFile

mods = Path(sys.argv[1]) / "mods"
for filename, registry, patterns in [
    ("KPid9MeX.jar", "block/ModBlocks.class", [
        "Bearing|Saw|Press|Millstone|Fan|Motor|Windmill|WaterWheel|Pump|FluidPipe|StockLink|Package|Train|Railway|Carriage|Boiler|SteamEngine|SequencedAssembly|Conveyor|Station|MechanicalArm|Gauge|Belt",
    ]),
    ("Ce6I4WUE.jar", "common/MekanismBlocks.class", [
        "Miner|Transporter|Boiler|Evaporation|Induction|PressurizedTube|MechanicalPipe|UniversalCable|Fission|SPS|Fusion|Turbine|QIO|Waste|Polonium|Pigment|Slurry",
    ]),
    ("OFVYKsAk.jar", "common/GeneratorsBlocks.class", [
        "Reactor|Turbine|Fission|Fusion|Boiler|SPS|QIO|Waste|Polonium",
    ]),
]:
    path = mods / filename
    print(filename, sha256(path.read_bytes()).hexdigest())
    with ZipFile(path) as archive:
        classes = sorted(s[:-6] for s in archive.namelist() if s.endswith(".class") and "$" not in s)
        print(len(classes), "top-level classes")
        for suffix in patterns:
            for term in suffix.split("|"):
                names = [s for s in classes if re.search(term, s.rsplit("/", 1)[-1], re.I)]
                print((term + " " + str(len(names)) + " " + ", ".join(names[:3])).rstrip())
        for name in archive.namelist():
            if name.endswith(registry):
                print(name, "constant pool identifier matches")
                raw = archive.read(name)
                for term in patterns[0].split("|"):
                    print(term, raw.lower().count(term.lower().encode()))
