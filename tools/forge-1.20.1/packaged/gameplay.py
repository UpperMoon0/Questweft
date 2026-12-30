"""Install a disposable native quest and one-shot data pack on each clean dedicated snapshot."""
from dedicated import run, root, Path, os
import sys
import shutil

devices = {
    "AE2": ("questweft_ae2:online", "ae2:controller", "ae2:creative_energy_cell"),
    "Create": ("questweft_create:rpm", "create:creative_motor[facing=east]", "create:shaft[axis=x]"),
    "Mekanism": ("questweft_mekanism:energy_stored", 'mekanism:basic_energy_cube{EnergyContainers:[{Container:0b,stored:"10000"}]}', "minecraft:stone"),
    "Refined-Storage": ("questweft_refined_storage:online", "refinedstorage:creative_controller", "refinedstorage:cable"),
    "core": ("questweft:infrastructure", "minecraft:barrel", "minecraft:barrel"),
}


def prepare(path, mode):
    chapters = path / "config/ftbquests/quests/chapters"
    chapters.mkdir(parents=True, exist_ok=True)
    pack = path / "world/datapacks/installed"
    commands = []
    quests = []
    profiles = list(devices) if mode == "all" else [mode]
    for i, name in enumerate(profiles):
        repo = root if name == "core" else root.parent / ("Questweft-" + name)
        example, = (repo / "docs/evidence/1.20.1/examples").rglob("*.snbt")
        shutil.copyfile(example, chapters / example.name)
        metric, block, neighbor = devices[name]
        extra = ', filter: "minecraft:barrel"' if name == "core" else ""
        quests.append(f'{{id:"5B0000000000001{i}", title:"{name}", x:{i}.0d, y:0.0d, tasks:[{{id:"5B0000000000002{i}", type:"{metric}", scope:"LINKED", threshold:1L{extra}}}]}}')
        link = "add" if i else "bind"
        z = i * 3
        commands.extend([f"setblock 0 -59 {z} {block}", f"setblock 1 -59 {z} {neighbor}",
                         f"questweft {link} @s 0 -59 {z}"])
    (chapters / "installed.snbt").write_text('{filename:"installed", id:"5B00000000000000", title:"Installed equipment", group:"", quests:['
                                             + ",\n".join(quests) + "]}\n")
    files = {"pack.mcmeta": '{"pack":{"pack_format":15,"description":"Disposable installation check"}}',
             "data/minecraft/tags/functions/tick.json": '{"values":["weft:tick"]}',
             "data/weft/functions/tick.mcfunction": "execute as @a[tag=!weft_bound] at @s run function weft:setup",
             "data/weft/functions/setup.mcfunction": "\n".join(["tp @s 5 -59 0 90 0", *commands, "tag @s add weft_bound", "say WEFT_BOUND"])}
    for name, text in files.items():
        target = pack / name
        target.parent.mkdir(parents=True, exist_ok=True)
        target.write_text(text + "\n")


if __name__ == "__main__":
    mode = sys.argv[1]
    out = Path(os.environ["CANDIDATES"]).resolve()
    run(out, mode, mode)
    prepare(out / mode, mode)
