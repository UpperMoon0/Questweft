"""Run the 22 workshop chapters through the actual pinned FTB readers."""
import os
from pathlib import Path
import subprocess
from tempfile import TemporaryDirectory
from zipfile import ZipFile

from catalog import MODULES, ROOT, TARGETS, catalog

TOOLS = Path(__file__).resolve().parent


def run(target, game, temp):
    port = ROOT / 'Questweft' / target
    launcher = 17 if target == 'forge-1.16.5' else game
    env = dict(os.environ, JAVA_HOME=os.environ[f'JAVA_HOME_{launcher}'])
    cp = temp / 'runtime.txt'
    wrapper = './gradlew' if (port / 'gradlew').is_file() else '../gradlew'
    subprocess.run([wrapper, '-q', '-I', TOOLS / 'chapter-reader.init.gradle',
                    '-PchapterClasspathFile=' + str(cp), 'chapterReaderClasspath'],
                   cwd=port, env=env, check=True)
    libraries = cp.read_text().split(os.pathsep)
    if game == 25:
        # FTB Library ships the JSON5 reader as a nested library.
        library, = [p for p in libraries if Path(p).name.startswith('ftb-library-neoforge-26.')]
        with ZipFile(library) as jar:
            nested, = [n for n in jar.namelist() if n.startswith('META-INF/jarjar/json5-java-')]
            dest = temp / 'json5.jar'
            dest.write_bytes(jar.read(nested))
            libraries.append(str(dest))
    files = []
    for module in MODULES:
        if catalog(module, target) is None:
            continue
        examples = ROOT / module / 'examples'
        pattern = {'forge-1.12.2': 'legacy/**/*.snbt', 'neoforge-26.1.2': 'json5/*.json5'}
        files.extend(sorted(examples.glob(pattern.get(target, 'snbt/*.snbt'))))
    java = Path(os.environ[f'JAVA_HOME_{game}']) / 'bin/java'
    subprocess.run([java, '-cp', os.pathsep.join([str(temp), *libraries]), 'ChapterReader',
                    target, *files], cwd=temp, check=True)


if __name__ == '__main__':
    subprocess.run(['python3', '-B', TOOLS / 'check-chapters.py'], check=True)
    with TemporaryDirectory() as directory:
        tmp = Path(directory)
        javac = Path(os.environ['JAVA_HOME_8']) / 'bin/javac'
        subprocess.run([javac, '-d', tmp, TOOLS / 'ChapterReader.java'], check=True)
        for port, jdk in zip(TARGETS, [8, 8, 17, 21, 25], strict=True):
            run(port, jdk, tmp)
