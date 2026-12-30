"""Check local Markdown and draft-branch links across the five sibling checkouts offline."""
import re
import subprocess
from functools import cache
from pathlib import Path
from urllib.parse import unquote, urlsplit

from catalog import MODULES, ROOT


LINK = re.compile(
    r'''\]\(\s*<?([^\s>)]+)|^ {0,3}\[[^\]]+\]:\s*<?([^\s>]+)|'''
    r'''<(?:a|img)\b[^>]*?\b(?:src|href)=["']([^"']+)["']|'''
    r'''(?<![\w(])(?:https://github\.com/UpperMoon0/Questweft[^\s>\])]*)''', re.I)
DRAFT = re.compile(r'/UpperMoon0/([^/]+)/(?:blob|tree|raw)/feat/initial-implementation(?:/(.*))?$')


@cache
def lines(path):
    """Ignore fenced code, retaining original line numbers."""
    result = []
    fence = ''
    for number, line in enumerate(path.read_text(encoding='utf8').splitlines(), 1):
        if fence:
            if re.fullmatch(r' {0,3}' + fence + fence[0] + r'*\s*', line):
                fence = ''
        elif opening := re.match(r' {0,3}(`{3,}|~{3,})', line):
            fence = opening[1]
        else:
            result.append((number, line))
    return result


@cache
def anchors(path):
    ids = set()
    for _, line in lines(path):
        ids.update(re.findall(r'''<a\b[^>]*?\b(?:name|id)=["']([^"']+)''', line, re.I))
        if heading := re.match(r' {0,3}#{1,6}\s+(.+)', line):
            text = re.sub(r'\[([^\]]+)\]\([^)]+\)', r'\1', heading[1])
            text = re.sub(r'\s+#+\s*$', '', text).strip().lower()
            base = re.sub(r'[^\w -]', '', text).replace(' ', '-')
            slug = base
            i = 0
            while slug in ids:
                i += 1
                slug = f'{base}-{i}'
            ids.add(slug)
    return ids


def resolve(repo, source, url):
    parts = urlsplit(url)
    path = unquote(parts.path)
    if parts.netloc.lower() == 'github.com' and (draft := DRAFT.fullmatch(path)):
        repo = ROOT / draft[1]
        if repo.name not in MODULES:
            raise ValueError('unknown repository')
        target = repo / (draft[2] or '')
    elif parts.scheme or parts.netloc:
        return None
    elif path.startswith('/'):
        target = repo / path.lstrip('/')
    else:
        target = source.parent / path if path else source
    target = target.resolve()
    if not target.is_relative_to(repo) or not target.exists():
        raise ValueError('missing or outside repository')
    if parts.fragment:
        if target.is_dir():
            target = target / 'README.md'
        if target.suffix.lower() == '.md' and not re.fullmatch(r'L\d+(-L\d+)?', parts.fragment):
            if not target.is_file() or unquote(parts.fragment) not in anchors(target):
                raise ValueError('missing anchor')
    return target


def main():
    files = checked = errors = 0
    for name in MODULES:
        repo = ROOT / name
        paths = subprocess.check_output(
            ['git', '-C', repo, 'ls-files', '-z', '--cached', '--others', '--exclude-standard',
             '*.md', '*.MD']).decode().split('\0')
        for path in paths:
            if not path or {'build', '.gradle', 'run', 'node_modules'}.intersection(Path(path).parts):
                continue
            source = repo / path
            files += 1
            for number, line in lines(source):
                for match in LINK.finditer(re.sub(r'`[^`]*`', '', line)):
                    url = next(filter(None, match.groups()), match[0].rstrip('.,'))
                    try:
                        if resolve(repo, source, url):
                            checked += 1
                    except ValueError as error:
                        print(f'{name}/{path}:{number}: {error}: {url}')
                        errors += 1
    print(f'{files} Markdown files, {checked} valid local or draft links, {errors} errors')
    return int(bool(errors))


if __name__ == '__main__':
    raise SystemExit(main())
