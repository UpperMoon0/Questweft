"""Check optional script calls, and the cross-loader resource task catalog."""
import json
from pathlib import Path

root = Path(__file__).resolve().parents[1]
methods = {
    "produced": "item_production",
    "fluidProduced": "fluid_production",
    "generated": "energy_generation",
    "consumed": "energy_consumption",
    "converted": "efficiency",
    "transferred": "item_throughput",
    "delivered": "item_delivery",
}
guide = (root / "docs/resources.md").read_text(encoding="utf8")
script = (root / "examples/questweft.js").read_text(encoding="utf8")
for folder in ["forge-1.12.2", "forge-1.16.5", "forge-1.20.1", "neoforge-1.21.1", "neoforge-26.1.2"]:
    source = root / folder / "src/main"
    main = source / "java/dev/nstut/questweft"
    lang, = source.glob("resources/assets/questweft/lang/en_us.*")
    raw = lang.read_text(encoding="utf8")
    labels = json.loads(raw) if lang.suffix == ".json" else dict(
        line.split("=", 1) for line in raw.splitlines() if "=" in line and not line.startswith("#")
    )
    registrar = (main / "Questweft.java").read_text(encoding="utf8")
    events = (main / "api/ResourceEvents.java").read_text(encoding="utf8")
    bridge = (main / "KubeEvents.java").read_text(encoding="utf8")
    assert "Processing.registerSurrender(" in registrar and "questweft:hand_in" in registrar, folder
    for key in ["ftbquests.task.questweft.personal_hand_in", "questweft.editor.personal_xp", "questweft.status.personal", "questweft.status.changed", "ftbquests.task.questweft.hand_in", "questweft.editor.best", "questweft.hand_in.paid", "questweft.hand_in.refused", "questweft.status.best", "questweft.status.sustain", "questweft.status.blocked"]:
        assert labels[key].strip(), (folder, key)
    registration = {
        "forge-1.12.2": "Processing.register(event, ",
        "forge-1.20.1": "Processing.registerResource(",
    }.get(folder, "Processing.register(")
    if folder == "forge-1.20.1":
        assert labels["ftbquests.task.questweft.ingredient_consumed"].strip()
        assert registration + '"questweft:ingredient_consumed"' in registrar and "`ingredient_consumed`" in guide
        assert "ResourceEvents.ingredientConsumed(" in (main / "mixin/FurnaceCommit.java").read_text(encoding="utf8")
        assert '"ingredient_consumed", recipe, consumed, output, null, consumed.getCount()' in events
    for function, task in methods.items():
        assert "public void " + function + "(" in bridge and "ResourceEvents." + function + "(" in bridge, (folder, function)
        assert registration + '"questweft:' + task + '"' in registrar, (folder, task)
        assert labels["ftbquests.task.questweft." + task].strip(), (folder, task)
        assert "public static void " + function + "(" in events and '"' + task + '"' in events, (folder, task)
        assert "api." + function + "(" in script and "`" + task + "`" in guide, (folder, task)
    for key in ["units", "fluid", "bp", "consecutive", "invalid_interval"]:
        assert labels["questweft.editor." + key].strip(), (folder, key)
    print(folder, "resource registrations, labels, script calls and guide agree")
