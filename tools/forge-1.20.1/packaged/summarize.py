"""Validate device-independent dedicated server logs and produce short extracts for review."""
from pathlib import Path
import sys

from dedicated import chapter, digest


def report(directory):
    contents = (directory / "console.log").read_text()
    lines = contents.splitlines()
    print(directory.name, "console-sha256", digest(directory / "console.log"))
    checksums = "".join(f"{digest(p)}  {p.name}\n" for p in sorted((directory/"mods").glob("*.jar")))
    if checksums != (directory / "mods.sha256").read_text():
        raise RuntimeError("Changed JARs")
    print(checksums, end="")
    for mark in ["--launchTarget, forgeserver", "Forge mod loading, version 47.4.21", "Starting Minecraft server on 127.0.0.1:", "Done (",
                 "0 open hand-in receipts", "WeftA has 33", "Saved the game", "All dimensions are saved"]:
        print(next(line.strip() for line in lines if mark in line))
    for line in lines:
        if "WEFT_" in line or "Loaded 1 chapter groups" in line or "scripts in " in line and "KubeJS" in line:
            print(line.strip())
    saved = directory / "config/ftbquests/quests/chapters" / chapter.name
    if saved.is_file():
        if saved.read_bytes() != chapter.read_bytes():
            raise RuntimeError("Changed chapter")
        print(chapter.name, digest(saved))
    if "An unexpected error" in contents or "[Server thread/ERROR]" in contents:
        raise RuntimeError(directory)


if __name__ == "__main__":
    for i, name in enumerate(sys.argv[1:]):
        if i:
            print()
        report(Path(name))
