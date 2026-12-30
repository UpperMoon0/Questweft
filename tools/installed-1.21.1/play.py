"""Open a saved copy via Minecraft Quick Play and drive a real integrated player."""
import gzip
import hashlib
import json
from pathlib import Path
import os
import shutil
import subprocess
import sys
import time
import uuid
from input_x11 import Driver

NAME="WeftA"
def offline(seed):
    return str(uuid.UUID(bytes=hashlib.md5(seed.encode()).digest(),version=3))

ID=offline("OfflinePlayer:"+NAME)
ORDER=offline("installed-order")
CHAPTER="""{
 id: "0000000000751001",
 group: "",
 order_index: 0,
 filename: "0000000000751001",
 default_quest_shape: "",
 default_hide_dependency_lines: false,
 quests: [{
  x: 0.0,
  y: 0.0,
  id: "0000000000751002",
  tasks: [{
   id: "0000000000751003",
   type: "questweft:personal_hand_in",
   output: "minecraft:bread",
   count: 3,
   personal_xp: 7,
   scope: "SINGLE",
   aggregation: "SUM",
   batches: 1,
   radius: 16,
   window: 0,
   sustain: 0,
   consecutive: false,
   best: false,
   input: "",
   recipe: "",
   dimension: "",
   corners: ""
  }]
 }],
 images: [],
 quest_links: []
}
"""

def stage(seed, work, newer):
    work.mkdir()
    shutil.copytree(seed/'mods',work/'mods')
    shutil.copyfile(seed/'mods.sha256',work/'mods.sha256')
    world=work/'saves/world'
    shutil.copytree(seed/'world',world)
    # Enable setup commands in this copy only. Preserve the rest of the dedicated save.
    level=world/'level.dat'
    data=gzip.decompress(level.read_bytes())
    key=b'\x01\x00\x0dallowCommands'
    if data.count(key)!=1:
        raise RuntimeError("No unique allowCommands byte")
    level.write_bytes(gzip.compress(data.replace(key+b'\0',key+b'\1')))
    path=work/'config/ftbquests/quests/chapters'
    path.mkdir(parents=True)
    if newer:
        shutil.copyfile(Path(__file__).resolve().parent.parent/"repeat-26.1.2/data.json5",path.parent/"data.json5")
    (path/('0000000000751001.'+('json5' if newer else 'snbt'))).write_text(
        CHAPTER if newer else CHAPTER.replace(',\n','\n').replace('count: 3','count: 3L'))
    (work/'config/fml.toml').write_text('earlyWindowControl = false\n')
    (work/'options.txt').write_text('onboardAccessibility:false\nrenderDistance:3\nsimulationDistance:5\nmaxFps:15\nguiScale:2\n')

def play(cmd,work,repeat):
    control=Driver()
    args=cmd+['--username',NAME,'--uuid',ID,'--accessToken','0','--quickPlaySingleplayer','world']
    log=work/('replay.log' if repeat else 'client.log')
    with log.open("w") as out:
        process=subprocess.Popen(args,cwd=work,stdout=out,stderr=subprocess.STDOUT,
                env=dict(os.environ,LP_NUM_THREADS='1',ALSOFT_DRIVERS='null',LIBGL_ALWAYS_SOFTWARE='1'))
        try:
            def wait(needle,timeout):
                deadline=time.monotonic()+timeout
                while needle not in log.read_text(errors='replace'):
                    if process.poll() is not None or time.monotonic()>deadline:
                        raise RuntimeError(f"Missing {needle} in {log}")
                    time.sleep(.5)
            wait("WeftA joined the game",480)
            wait("received translation table",90)
            time.sleep(18)
            def confirmed(command, response):
                for attempt in range(2):
                    control.command(command)
                    try:
                        wait(response, 8)
                        return
                    except RuntimeError:
                        if attempt:
                            raise
            payment="questweft personal 751003 3 "+ORDER
            if not repeat:
                confirmed("setblock ~ ~-1 ~ barrel","Changed the block at")
                confirmed("questweft bind WeftA ~ ~-1 ~","Bound the selected location")
                confirmed("item replace entity WeftA weapon.mainhand with bread 8","Replaced a slot")
                confirmed(payment,"Your hand-in: 3 / 3")
            confirmed(payment,"Existing operation. No new payment attempted.")
            confirmed("questweft status 751003","Your hand-in: 3 / 3")
            control.key('F2')
            wait("Saved screenshot as",20)
            time.sleep(2)
            control.close()
            if process.wait(timeout=80):
                raise RuntimeError(log)
        finally:
            if process.poll() is None:
                try:
                    control.close()
                    process.wait(timeout=35)
                finally:
                    if process.poll() is None:
                        process.kill()
                        process.wait()
    print(work, "replay" if repeat else "first", "closed", flush=True)

if __name__=='__main__':
    profile, dedicated, output = map(Path,sys.argv[1:4])
    command=json.loads((profile/'command.json').read_text())
    output.mkdir(exist_ok=True)
    once = '--once' in sys.argv[4:]
    for name in [arg for arg in sys.argv[4:] if arg != '--once']:
        work=output/name
        stage(dedicated/name,work,'26.1.2' in command)
        play(command,work,False)
        if not once and name in ('all','refined_storage') and (name=='all' or '26.1.2' in command):
            shutil.copytree(work/'saves/world',work/'before-replay')
            play(command,work,True)
