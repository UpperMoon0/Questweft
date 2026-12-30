"""Run the client-side processors in NeoForge's install_profile.json using cached game inputs."""
import hashlib
import json
from pathlib import Path
import shutil
import subprocess
import sys
import zipfile

def coordinate(name):
    name, _, ext = name.partition('@')
    group, key, version, *suffix = name.split(':')
    return Path(group.replace('.', '/'), key, version, '-'.join([key,version,*suffix])+'.'+(ext or 'jar'))

def verify(file, sha):
    if hashlib.sha1(file.read_bytes()).hexdigest()!=sha:
        raise ValueError("Wrong cached artifact " + str(file))

def setup(base, root, java, cache):
    with zipfile.ZipFile(base/'installer.jar') as installer:
        profile=json.loads(installer.read('install_profile.json'))
        neo=json.loads(installer.read('version.json'))
        root.mkdir()
        (root/'client.lzma').write_bytes(installer.read('data/client.lzma'))
    libs=root/'libraries'
    shutil.copytree(base/'libraries', libs)
    version=profile['minecraft']
    assets=cache/'neoformruntime/assets'
    game=cache/('neoformruntime/artifacts/minecraft_'+version)
    manifest=json.loads(Path(str(game)+'_version_manifest.json').read_text())
    client=root/(version+'.jar')
    shutil.copyfile(Path(str(game)+'_client.jar'),client)
    verify(client,manifest['downloads']['client']['sha1'])
    def value(s):
        if s.startswith('['):
            return str(libs/coordinate(s[1:-1]))
        return s
    tokens={k:value(v['client']) for k,v in profile['data'].items()}
    tokens.update(BINPATCH=str(root/'client.lzma'),ROOT=str(root),SIDE='client', MINECRAFT_JAR=str(client))
    def expand(s):
        for k,v in tokens.items():
            s=s.replace('{'+k+'}',v)
        return value(s)
    for p in profile['processors']:
        if 'client' not in p.get('sides',['client']):
            continue
        if 'DOWNLOAD_MOJMAPS' in p['args']:
            dest=Path(tokens['MOJMAPS'])
            dest.parent.mkdir(parents=True,exist_ok=True)
            shutil.copyfile(Path(str(game)+'_client_mappings.txt'),dest)
            verify(dest,manifest['downloads']['client_mappings']['sha1'])
            continue
        jar=libs/coordinate(p['jar'])
        with zipfile.ZipFile(jar) as tool:
            main=next(x.split(': ',1)[1] for x in tool.read('META-INF/MANIFEST.MF').decode().splitlines()
                      if x.startswith('Main-Class: '))
        cp=':'.join(str(libs/coordinate(n)) for n in [p['jar']]+p['classpath'])
        subprocess.run([java,'-Xmx1550m','-XX:ActiveProcessorCount=1','-XX:TieredStopAtLevel=1',
                        '-cp',cp,main,*map(expand,p['args'])],cwd=root,check=True)
    jars={}
    for entry in neo['libraries']+manifest['libraries']:
        if not all((rule.get('os',{}).get('name','linux')=='linux')==(rule['action']=='allow')
                   for rule in entry.get('rules',[])):
            continue
        item=entry['downloads']['artifact']
        lib=libs/item['path']
        parts=entry['name'].split(':')
        key=tuple(parts[:2]+parts[3:])
        if key in jars:
            continue
        if not lib.exists():
            src=cache/'modules-2/files-2.1'/Path(*parts[:3])/item['sha1']/lib.name
            if not src.exists():
                src=root.parent/'client-libraries'/lib.name
            lib.parent.mkdir(parents=True,exist_ok=True)
            shutil.copyfile(src,lib)
        verify(lib,item['sha1'])
        jars[key]=str(lib)
    vm=[arg.replace('${library_directory}',str(libs)).replace('${classpath_separator}',':')
        .replace('${version_name}',version) for arg in neo['arguments']['jvm']]
    args=[java,'-Xmx2300m','-XX:ActiveProcessorCount=1','-XX:TieredStopAtLevel=1',*vm,
          '-cp',':'.join([*jars.values(),str(client)]),neo['mainClass'],*neo['arguments']['game'],
          '--version',version,'--assetsDir',str(assets),'--assetIndex',manifest['assetIndex']['id'],
          '--gameDir','.', '--width','960','--height','540']
    (root/'command.json').write_text(json.dumps(args))

if __name__=='__main__':
    setup(Path(sys.argv[1]).resolve(),Path(sys.argv[2]).resolve(),sys.argv[3],Path.home()/'.gradle/caches')
