"""Launch a disposable offline Forge client from local launcher files, without the development classpath."""
import hashlib
import json
import os
from pathlib import Path
import sys
import uuid

if not __debug__ or len(sys.argv)!=6 or sys.platform!='linux':
    raise SystemExit('python3 -B client.py OFFLINE_INSTALL GAME_DIR CLIENT_JSON NAME LOOPBACK_PORT|local')
home,game,inputs=(Path(p).resolve() for p in sys.argv[1:4])
name,port=sys.argv[4:]
assert name in ('WeftA','WeftB') and (port=='local' or port.isdecimal() and 1024<int(port)<65536)
assert game.is_dir() and not (game/'launcher_accounts.json').exists()
version='1.16.5-forge-36.2.42'
forge=json.loads((home/'versions'/version/(version+'.json')).read_text())
vanilla=json.loads((home/'versions/1.16.5/1.16.5.json').read_text())
cfg=json.loads(inputs.read_text())
# Reuse only vanilla dependency files with hashes matching the Mojang manifest.
# Never add ForgeGradle's mapped game or mods to the installed client classpath.
cache={Path(x).name:Path(x) for x in cfg['cp'].split(os.pathsep)}
cp=[]
seen=set()
for entry in forge['libraries']+vanilla['libraries']:
    key=tuple(entry['name'].split(':')[:2])
    if key in seen or 'artifact' not in entry['downloads']:
        continue
    if entry.get('rules'):
        allowed=False
        for rule in entry['rules']:
            if rule.get('os',{}).get('name','linux')=='linux':
                allowed=rule['action']=='allow'
        if not allowed:
            continue
    artifact=entry['downloads']['artifact']
    p=home/'libraries'/artifact['path']
    if not p.is_file():
        p=cache.get(p.name,home/p.name)
    assert p.is_file() and hashlib.sha1(p.read_bytes()).hexdigest()==artifact['sha1'], p
    cp.append(str(p))
    seen.add(key)
env=cfg['env']
natives=Path(env['nativesDirectory'])
assets=Path(env['assetDirectory'])
assert (natives/'libglfw.so').exists() and (assets/'indexes/1.16.json').is_file()
forgejar=home/'libraries/net/minecraftforge/forge/1.16.5-36.2.42/forge-1.16.5-36.2.42-client.jar'
assert hashlib.sha1(forgejar.read_bytes()).hexdigest()=='427f13ce6f486c182c9693e94e907e2eb049773f'
print('Installed Forge libraries checked',len(cp),flush=True)
if os.environ.get('CHECK_ONLY'):
    sys.exit(0)
player=uuid.UUID(bytes=hashlib.md5(('OfflinePlayer:'+name).encode()).digest(),version=3)
java=str(Path(os.environ['JAVA8'])/'bin/java')
args=[java,'-XX:ActiveProcessorCount=2','-XX:TieredStopAtLevel=1','-Xmx1600m',
      '-Djava.library.path='+str(natives),'-Dhttp.proxyHost=127.0.0.1','-Dhttp.proxyPort=1',
      '-Dhttps.proxyHost=127.0.0.1','-Dhttps.proxyPort=1','-Dhttp.nonProxyHosts=127.*|localhost',
      '-cp',os.pathsep.join(cp),forge['mainClass'],*forge['arguments']['game'],
      '--username',name,'--uuid',str(player),'--accessToken','0','--version',version,
      '--gameDir',str(game),'--assetsDir',str(assets),'--assetIndex','1.16']
if port!='local':
    args.extend(['--server','127.0.0.1','--port',port])
args.extend(['--width','800','--height','480'])
context={k:os.environ[k] for k in ('PATH','HOME','DISPLAY','XAUTHORITY','LANG') if k in os.environ}
context.update(LIBGL_ALWAYS_SOFTWARE='1',LP_NUM_THREADS='1',ALSOFT_DRIVERS='null')
os.chdir(game)
os.execve(java,args,context)
