"""Check the archived mouse traces without starting Minecraft."""
import re
import sys
from pathlib import Path


def check(path):
    width = int(path.stem)
    w, h = {960: (480, 270), 1280: (640, 400)}[width]
    client, server = path.read_text().split("[server]")
    if set(re.findall(r"viewport=(\d+x\d+)", client)) != {f"{w}x{h}"}:
        raise ValueError("Unexpected scaled viewport")
    pages = re.findall(r"MENU_BOUNDS x=(-?\d+) y=(-?\d+) w=(\d+) h=(\d+)", client)
    clicks = re.findall(r"MENU_CLICK step=\d+ x=(-?\d+) y=(-?\d+) button=\d+", client)
    tasks = re.findall(r"MENU_ALL tasks=(\d+) plus Image", client)
    if path.parent.name == "selectors":
        for task, value in (("questweft_create:mixing", "fixture:basin"),
                            ("questweft_create:compacting", "fixture:basin"),
                            ("questweft_mekanism:sps_polonium_consumed", "mekanism:polonium"),
                            ("questweft_mekanism:sps_antimatter_produced", "mekanism:antimatter")):
            row, = [line for line in client.splitlines() if line.startswith(f"MENU_SELECTOR {task} reopened {value} fields=")]
            fields = set(row.split("fields=[")[1].rstrip("]").split(", "))
            expected = {"recipe"} if value == "fixture:basin" else {"output"}
            if fields.intersection({"recipe", "input", "output", "choose_input", "choose_output", "choose_fluid"}) != expected:
                raise ValueError(row)
    if path.parent.name in ("search", "selectors"):
        if "MENU_MEMBERS multiword selection and 64 IDs passed" not in client:
            raise ValueError("Missing compound test")
        for key in ("hand_in", "personal_hand_in"):
            if f"MENU_PAYMENT {key} rejected five invalid IDs, saved picker bread" not in client:
                raise ValueError("Payment validation missing")
        if "MENU_SEARCH brea -> minecraft:bread" not in client or len(tasks) != 1 or int(tasks[0]) < 181:
            raise ValueError("Missing selected result or incomplete task count")
    elif tasks != ["179"]:
        raise ValueError("Historical traversal changed")
    if len(pages) < 2 or not clicks:
        raise ValueError("Missing traversal")
    for box in pages + [(x, y, 1, 1) for x, y in clicks]:
        x, y, dx, dy = map(int, box)
        if not (0 <= x < x + dx <= w and 0 <= y < y + dy <= h):
            raise ValueError(f"Outside viewport {box}")
    first, retry = client.split("MENU_RETAINED chapter=0000000000201378 quests=0")
    for attempt in (first, retry):
        if attempt.count("button=1") != 1 or attempt.count("MENU_STOCK ") != 1:
            raise ValueError("Missing right click or stock selection")
    if "MENU_CANCELLED quests=0" not in server or "MENU_PASS" not in server or "All 1 required tests passed" not in server:
        raise ValueError("Missing server checks")
    synced = re.findall(r"MENU_SYNC ([0-9A-F]+) Items in stock ≥ 33 items bread for 1200 ticks", retry)
    saved = re.findall(r'MENU_SAVED ([0-9A-F]+) .*duration:1200,filter:"minecraft:bread".*threshold:33L', server)
    if len(saved) != 1 or synced != saved:
        raise ValueError("Wrong objective or mismatched server ID")
    print(f"{width} px, {len(pages)} menu views, {len(clicks)} clicks, cancelled and saved {saved[0]}")


for filename in sys.argv[1:]:
    check(Path(filename))
