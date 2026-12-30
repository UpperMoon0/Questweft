"""Run three disposable NeoForge 1.21.1 copies. See docs/factory-restart.md."""
import argparse
import hashlib
import json
import os
import shutil
import socket
import subprocess
import time
from pathlib import Path

MODES = ("control", "clean", "forced")
READY = 'For help, type "help"'
PREFIX = "QUESTWEFT_RESTART "


def check(condition, message):
    if not condition:
        raise ValueError(message)


def wait_for(process, reader, marker, timeout):
    end = time.monotonic() + timeout
    partial = ""
    while time.monotonic() < end:
        line = reader.readline()
        if line:
            partial += line
            if partial.endswith("\n"):
                if marker in partial:
                    return partial.split(marker, 1)[1].strip()
                partial = ""
        elif process.poll() is not None:
            raise RuntimeError(f"server exited {process.returncode} before {marker} in {reader.name}")
        else:
            time.sleep(0.1)
    raise TimeoutError(f"waiting for {marker} in {reader.name}")


def send(process, line):
    process.stdin.write(line + "\n")
    process.stdin.flush()


def segment(directory, command, port, phases, forced, smoke, timeout):
    log = directory / f"console-{phases[0]}.log"
    snapshots = {}
    with log.open("x") as output, log.open(encoding="utf8", errors="replace") as reader:
        process = subprocess.Popen(command, cwd=directory, stdin=subprocess.PIPE, text=True,
                                   stdout=output, stderr=subprocess.STDOUT)
        try:
            wait_for(process, reader, READY, timeout)
            with socket.create_connection(("127.0.0.1", port), timeout=3):
                pass
            for phase in phases:
                marker = PREFIX + phase + " "
                if smoke:
                    send(process, "say " + marker + "SMOKE")
                else:
                    send(process, "function questweft:" + phase)
                data = wait_for(process, reader, marker, timeout)
                if smoke:
                    check(data == "SMOKE", "unexpected echo")
                else:
                    snapshots[phase] = json.loads(data)
            if forced:
                process.kill()
            else:
                send(process, "stop")
            result = process.wait(timeout=timeout)
            check(result == (-9 if forced else 0), f"unexpected process exit {result} in {log}")
        finally:
            if process.poll() is None:
                process.kill()
                process.wait()
            process.stdin.close()
    with socket.socket() as probe:
        probe.settimeout(1)
        check(probe.connect_ex(("127.0.0.1", port)) != 0, "server still listening after shutdown")
    if not smoke:
        capture_storage(log, snapshots)
    return dict(log=log.name, exit=result, snapshots=snapshots)


def capture_storage(log, snapshots):
    requested = next((arg.split("=", 1)[1] for arg in os.getenv("JAVA_TOOL_OPTIONS", "").split()
                      if arg.startswith("-Dweft.storage=")), "off")
    barrel = "-Dweft.destination=barrel" in os.getenv("JAVA_TOOL_OPTIONS", "").split()
    for line in log.read_text(encoding="utf8", errors="replace").splitlines():
        if "QUESTWEFT_STORAGE " not in line:
            continue
        phase, raw = line.split("QUESTWEFT_STORAGE ", 1)[1].split(" ", 1)
        row = json.loads(raw)
        check(phase in snapshots and "storage" not in snapshots[phase], "unexpected storage checkpoint")
        check(row["mode"] in ("ae2", "rs", "both") and row["rival"] == 0, "invalid storage mode or rival progress")
        check(not barrel or row.get("sharedBarrel") is True, "missing shared delivery evidence")
        if row.get("sharedBarrel"):
            finished = phase == "finish"
            check(row.get("full") is (not finished), f"{phase}: unexpected barrel state")
            for name, key, total in (("ae2", "aeDelivered", 64), ("rs", "rsDelivered", 81)):
                expected = total if row["mode"] in (name, "both") else 1
                check(type(row.get(key)) is int and row[key] == (expected if finished else 0),
                      f"{phase}: wrong shared delivery from {name}")
        for network, key, output, target in (("ae2", "ae", "sticks", 64), ("rs", "rs", "nuggets", 81)):
            if row["mode"] not in (network, "both"):
                check(row[key + "Credit"] == 0 and row[output] == 0, "unexpected inactive grid output")
                continue
            busy, count, credit = row[key + "Busy"], row[output], row[key + "Credit"]
            check(type(busy) is bool and type(count) is int and 0 <= count <= target
                  and type(credit) is int and credit == int(not busy and count == target),
                  f"{phase}: invalid {network} output or premature credit")
            check(phase != "before" or (busy and count == 0), "order never started")
            check(phase != "finish" or credit == 1, "order never completed")
        snapshots[phase]["storage"] = row
    if requested != "off" or barrel:
        check(all(row.get("storage", {}).get("mode") == requested for row in snapshots.values()),
              "missing requested storage evidence")


def verify(runs):
    reference = runs["control"]
    for mode, snapshots in runs.items():
        for phase, sample in snapshots.items():
            for field in ("committed", "pending", "task", "team", "rival", "uptime", "cancelled"):
                check(type(sample.get(field)) is int and sample[field] >= 0, f"{mode}/{phase}: invalid {field}")
            if "gravel" in sample:
                check(sample["gravel"] == sample["millCredit"] and sample["iron"] == sample["factoryCredit"]
                      and sample["gravel"] + sample["iron"] + sample["pending"] == 8,
                      f"{mode}/{phase}: machine ledger mismatch")
            total = sample["committed"]
            check(sample["team"] == sample["task"] == total and sample["rival"] == 0,
                  f"{mode}/{phase}: credit differs from committed output or rival gained credit")
        before, resume, finish = (snapshots[p] for p in ("before", "resume", "finish"))
        if "gravel" in before:
            for item in ("gravel", "iron"):
                check(before[item] == resume[item] == reference["before"][item] and finish[item] == 4,
                      f"{mode}: wrong {item} after reload")
        if "storage" in before:
            selection = before["storage"]["mode"]
            check(all(sample["storage"]["mode"] == selection for sample in snapshots.values()),
                  "inconsistent storage mode")
            for network, key in (("ae2", "aeUptime"), ("rs", "rsUptime")):
                if selection in (network, "both"):
                    check(finish["storage"][key] > resume["storage"][key], f"{network} did not resume")
        check(before["pending"] > 0 and before["committed"] > 0, f"{mode}: inactive checkpoint")
        check(all(before[k] == reference["before"][k] for k in ("committed", "pending")),
              f"{mode}: different starting workload")
        check(before["committed"] == resume["committed"], f"{mode}: committed inventory changed on resume")
        check(resume["pending"] + resume["cancelled"] == before["pending"], f"{mode}: unaccounted order change")
        check(finish["pending"] == 0 and finish["committed"] == before["committed"] + before["pending"],
              f"{mode}: incomplete or duplicate final output")
        check(finish["uptime"] > resume["uptime"], f"{mode}: network did not resume")


def run(source, target, smoke, port, timeout, java):
    source, target = source.resolve(), target.resolve()
    check(source != target and source not in target.parents, "output inside source")
    check((source / "world/level.dat").is_file(), "need stopped server with world/level.dat")
    check(not any(p.is_symlink() for p in source.rglob("*")), "copy a self-contained server without symlinks")
    loaders = list(source.glob("libraries/net/neoforged/neoforge/21.1.*/unix_args.txt"))
    check(len(loaders) == 1, "expected one installed NeoForge 21.1.x server")
    check(1024 <= port <= 65535 and timeout > 0, "invalid port or timeout")
    command = [java, "-Xmx3G", "-XX:ActiveProcessorCount=2", "-XX:TieredStopAtLevel=1", "@" + str(loaders[0].relative_to(source)), "nogui"]
    target.mkdir(parents=True)
    report = dict(smoke=smoke, command=command, port=port, runs={}, sha256={})
    for item in [source / "world/level.dat", *sorted(source.glob("mods/*.jar"))]:
        with item.open("rb") as file:
            report["sha256"][str(item.relative_to(source))] = hashlib.file_digest(file, "sha256").hexdigest()
    records = {}
    for mode in MODES:
        directory = target / mode
        shutil.copytree(source, directory)
        with (directory / "server.properties").open("ab") as file:
            file.write(("\n\nserver-ip=127.0.0.1\nserver-port=" + str(port) +
                        "\nonline-mode=false\nenforce-secure-profile=false\nenable-rcon=false\n"
                        "enable-query=false\nlevel-name=world\n").encode())
        (directory / "eula.txt").write_text("eula=true\n")
        segments = report["runs"][mode] = []
        records[mode] = {}
        phases = [["before", "resume", "finish"]] if mode == "control" else [["before"], ["resume", "finish"]]
        for group in phases:
            print(mode, group, flush=True)
            entry = segment(directory, command, port, group, mode == "forced" and group == ["before"], smoke, timeout)
            segments.append(entry)
            records[mode].update(entry["snapshots"])
            (target / "results.json").write_text(json.dumps(report, indent=2))
    if not smoke:
        verify(records)
    print("Process lifecycle only" if smoke else "Snapshot assertions passed", flush=True)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("source", type=Path)
    parser.add_argument("target", type=Path)
    parser.add_argument("--smoke", action="store_true", help="check process lifecycle only")
    parser.add_argument("--port", type=int, default=25675)
    parser.add_argument("--timeout", type=int, default=300)
    parser.add_argument("--java", default="java", help="absolute path to Java 21 or command on PATH")
    parser.add_argument("--accept-eula", required=True, action="store_true",
                        help="accept Minecraft EULA for these disposable worlds")
    args = parser.parse_args()
    run(args.source, args.target, args.smoke, args.port, args.timeout, args.java)
