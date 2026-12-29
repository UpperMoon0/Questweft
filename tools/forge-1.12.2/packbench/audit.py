"""Check physical production, ownership, FTB broadcasts, subscriptions and tick samples."""
from collections import Counter
from pathlib import Path
from statistics import median
import json
import re
import sys


def check(value, reason):
    if not value:
        raise ValueError(reason)
    return value


def audit(path):
    events = [line.split("PACKBENCH ", 1)[1] for line in path.read_text().splitlines() if "PACKBENCH " in line]
    check(len(events) == 36, "expected six reports per trial")
    encoded = any(" encoded=" in event for event in events)
    seen = set()
    repeats = Counter()
    print("teams,repeat,subscriptions,ftb_progress_writes,median_ms,p95_ms,p99_ms,worst_ms,worst_sample,over50,heap_bytes,save_ms,initial_loaded,idle_heap_bytes"
          + (",encoded_packets,payload_bytes" if encoded else ""))
    for i in range(0, len(events), 6):
        products, samples, active, save, first, last = events[i:i + 6]
        teams = int(products.split()[0])
        check(teams in (0, 1, 2), products)
        repeats[teams] += 1
        # Ten published streaks per active objective plus one update per committed operation.
        credited = (0, 7, 10)[teams]
        writes = teams * 8 * 10 + credited
        expected = f"{teams} gold=36 iron=36 string=4 ftbWrites={writes} updates={writes}"
        extra = []
        if encoded:
            match = check(re.fullmatch(expected + rf" encoded={writes} payloadBytes=(\d+)", products), products)
            size = int(match[1])
            # FML ID + team short + task int + small progress byte. FTBLib
            # uses two extra bytes for each streak of 140 through 240.
            check(size == writes * 8 + teams * 8 * 6 * 2, products)
            extra = [writes, size]
        else:
            check(products == expected, products)
        check(samples.startswith(f"{teams} tickNs="), samples)
        ns = json.loads(samples.split("=", 1)[1])
        check(len(ns) == 200 and all(type(x) is int and x > 0 for x in ns), "invalid tick sample")
        check(tuple(ns) not in seen, "reused trace")
        seen.add(tuple(ns))
        ms = sorted(t / 1e6 for t in ns)
        counts = f"{teams} ingots=6 team={3 if teams else 0} rival={3 if teams == 2 else 0} polls={teams * 2000} active={teams * 8}"
        heap = check(re.fullmatch(counts + r" heapBytes=(\d+) connections=0", active), active)[1]
        elapsed = check(re.fullmatch(str(teams) + r" saveNs=(\d+)", save), save)[1]
        loaded = check(re.fullmatch(str(teams) + r" initialLoaded=(true|false) forced=0 idle=0", first), first)[1]
        idle = check(re.fullmatch(f"PASS teams={teams}" + r" idle=0 forced=0 loaded=false heapBytes=(\d+)", last), last)[1]
        print(teams, repeats[teams], teams * 8, writes, round(median(ms), 6), ms[189], ms[197], ms[-1], ns.index(max(ns)) + 1,
              sum(t > 50 for t in ms), heap, int(elapsed)/1e6, loaded, idle, *extra, sep=",")
    check(repeats == {0: 2, 1: 2, 2: 2}, "unbalanced workloads")


if __name__ == "__main__":
    audit(Path(sys.argv[1]))
