"""Validate the active-order logs and summarize actual codec counts."""
from pathlib import Path
import re
import sys

if not __debug__:
    raise RuntimeError("Enable Python assertions")
source = Path(sys.argv[1])
lines = source.read_text().splitlines()
assert lines.count("METER_PASS") == 1
one = any(line.startswith("METER_RETAIN ") for line in lines)
players = ("WeftA", "WeftB") if one else ("WeftA",)
modes = ("one overlap off overlap off one hover hover" if one else "off tracked hover hover tracked off").split()

def record(prefix):
    found = [line for line in lines if line.startswith(prefix + " ")]
    assert len(found) == 1, (prefix, found)
    return found[0]

def numbers(line):
    return {k:int(x) for k,x in re.findall(r"(\w+)=(\d+)", line)}

print("trial,mode,in_count,in_bytes,out_count,out_bytes,ftb_out,ftb_bytes,hover_in,hover_out,p50_ns,p99_ns,busy_ticks,save_ns,retained,heap_after_gc")
for index,mode in enumerate(modes):
    label = f"{index} {mode}"
    active = int(mode != "off")
    job = numbers(record("METER_JOB " + label))
    assert job["credit"] == active and job["output"] == 162 and job["busy"] > 1
    assert job["ticks"] == (900 if one else 800)
    if one:
        assert job["rival"] == 0
        route = numbers(record("METER_ROUTE " + label))
        assert route == {"stock":32, "credited":32*active, "rival":0}
        cost = numbers(record("METER_COST " + label))
        assert min(cost["ae"],cost["rs"]) >= active*900
        if not active:
            assert cost["ae"] == cost["rs"] == 0
        save = numbers(record(f"METER_SAVE {index}"))["ns"]
        retained = numbers(record(f"METER_RETAIN {index}"))
        assert save > 0 and retained["observed"] == 2*(index+1)
        tail = [save,retained["live"],retained["heap"]]
    else:
        assert numbers(record("METER_PROGRESS " + label)) == {"grid":800*active, "furnace":800*active}
        cost,tail = {"p50":job["p50ns"],"p99":job["p99ns"]},["","",""]
    totals = [0]*8
    for player in players:
        row = record(f"METER_ROW {label} {player}")
        quantities = list(map(int,row.split(" Snapshot")[0].split()[4:]))
        width = len(quantities)//2
        assert width == len(players) and min(quantities[:width]) > 0
        assert quantities[width:] == [x*active*(player=="WeftA") for x in quantities[:width]]
        values = list(map(int,re.findall(r"(?:packets|bytes)=(\d+)",row)))
        assert len(values) == 12 and values[0] and values[2]
        assert bool(values[8]) == bool(values[10]) == (mode=="hover")
        totals = [x+y for x,y in zip(totals,values[:4]+values[6:9]+[values[10]])]
    assert bool(totals[4]) == bool(active)
    print(index,mode,*totals,cost["p50"],cost["p99"],job["busy"],*tail,sep=",")
