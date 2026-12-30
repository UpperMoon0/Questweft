"""Stage five release binaries once, then build the 17 standalone Maven consumers."""
import argparse
import hashlib
import json
import os
from pathlib import Path
import shutil
import subprocess
import xml.etree.ElementTree as ET

from catalog import MODULES, ROOT, TARGETS, catalog

TOOLS = Path(__file__).resolve().parent
VERSION = '0.0.1'


def digest(path):
    return hashlib.sha256(path.read_bytes()).hexdigest()


def build(port, *options):
    jdk = {'forge-1.12.2': '8', 'forge-1.16.5': '17', 'forge-1.20.1': '17',
           'neoforge-1.21.1': '21', 'neoforge-26.1.2': '25'}[port.name]
    env = dict(os.environ)
    if 'JAVA_HOME_' + jdk in env:
        env['JAVA_HOME'] = env['JAVA_HOME_' + jdk]
    wrapper = './gradlew' if (port / 'gradlew').exists() else '../gradlew'
    subprocess.run([wrapper, '--console=plain', 'clean', 'build', 'generatePomFileForModPublication',
                    *options], cwd=port, env=env, check=True)


def stage_core(port, stage):
    artifact = 'questweft-' + port.name
    target = stage / 'dev/nstut/questweft' / artifact / VERSION
    target.mkdir(parents=True)
    pom = port / 'build/publications/mod/pom-default.xml'
    root = ET.parse(pom)
    if [root.findtext('{*}' + key) for key in ('groupId', 'artifactId', 'version')] != [
            'dev.nstut.questweft', artifact, VERSION]:
        raise ValueError(f'Incorrect publication {pom}')
    stem = f'{artifact}-{VERSION}'
    jar = port / 'build/libs' / (stem + '.jar')
    for file, suffix in ((jar, '.jar'), (pom, '.pom')):
        staged = target / (stem + suffix)
        shutil.copyfile(file, staged)
        if digest(staged) != digest(file):
            raise ValueError(f'Changed in staging: {file}')
        (target / (staged.name + '.sha256')).write_text(digest(file) + '\n')
    return digest(jar)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('stage', type=Path, help='new, isolated Maven directory')
    parser.add_argument('--existing-core', action='store_true', help='use already built Core jars and generated POMs')
    args = parser.parse_args()
    stage = args.stage.resolve()
    stage.mkdir(parents=True)
    evidence = {'checkouts': {}, 'sha256': {}, 'reused_core': args.existing_core}
    for repo in MODULES:
        evidence['checkouts'][repo] = {
            'head': subprocess.check_output(['git', 'rev-parse', 'HEAD'], cwd=ROOT / repo, text=True).strip(),
            'tracked_changes': bool(subprocess.check_output(
                ['git', 'status', '--porcelain', '--untracked-files=no'], cwd=ROOT / repo))
        }
    for target in TARGETS:
        port = ROOT / 'Questweft' / target
        if not args.existing_core:
            build(port)
        evidence['sha256'][target] = stage_core(port, stage)
    (stage / 'inputs.json').write_text(json.dumps(evidence, indent=2) + '\n')
    for repo in MODULES:
        if repo == 'Questweft':
            continue
        for target in TARGETS:
            if catalog(repo, target) is None:
                continue
            build(ROOT / repo / target, '-I', str(TOOLS / 'consumer.init.gradle'), 'verifyCoreRuntime',
                  '-PquestweftMaven=' + stage.as_uri(), '-Pcore_version=' + VERSION,
                  '-PexpectedCoreSha256=' + evidence['sha256'][target])
    subprocess.run(['python3', str(TOOLS / 'check-release.py'), str(ROOT), '--maven', str(stage)], check=True)


if __name__ == '__main__':
    main()
