"""Finding the Java files of the source tree and placing each in its tree (ADR-1 §8).

Layout read here:
    core/{java,client/java}/...
    shim/<shim path>/<variant>/{java,client/java}/...           variant: shared or a version name
    loader/<loader>/{java,client/java}/...
    loader/<loader>/shim/<shim path>/<variant>/{java,client/java}/...
A shim path is one directory (`itemrender`) or several (`client/itemrender`,
`protection/<claim mod>`), as gradle/variants.gradle finds shims.
"""
import os
import re
from pathlib import Path

from . import java

SKIP_DIRS = {'build', '.gradle', 'out', 'bin', 'run', 'runs', '.idea', 'scripts', 'docs', '.git', 'node_modules'}
VERSION = re.compile(r'\d+(\.\d+)+')


class Tree:
    def __init__(self, root, arch):
        self.root = Path(root)
        self.arch = arch
        self.files = []
        self.layout = []      # (rel, rule, message) for files whose place can't be read
        for dirpath, dirnames, filenames in os.walk(self.root):
            dirnames[:] = sorted(d for d in dirnames if d not in SKIP_DIRS)
            for fn in sorted(filenames):
                if fn.endswith('.java'):
                    p = Path(dirpath) / fn
                    rel = p.relative_to(self.root).as_posix()
                    jf = java.parse(p, rel)
                    self._place(jf)
                    jf.unit = unit_of_package(arch, jf.package) if jf.package else None
                    self.files.append(jf)

    def _place(self, jf):
        parts = jf.rel.split('/')
        jf.area = 'other'
        if parts[0] == 'version':
            jf.area = 'version'
            return
        if parts[0] == 'gradle':
            jf.area = 'gradle'
            return
        if parts[0] == 'core':
            jf.area = 'core'
            self._root_dir(jf, parts, 1)
        elif parts[0] == 'shim':
            jf.area = 'shim'
            self._shim(jf, parts, 1)
        elif parts[0] == 'loader' and len(parts) > 2:
            jf.loader = parts[1]
            if parts[2] == 'shim':
                jf.area = 'loadershim'
                self._shim(jf, parts, 3)
            else:
                jf.area = 'loader'
                self._root_dir(jf, parts, 2)

    def _root_dir(self, jf, parts, i):
        if parts[i:i + 1] == ['java']:
            jf.root_dir = '/'.join(parts[:i + 1])
        elif parts[i:i + 2] == ['client', 'java']:
            jf.root_dir = '/'.join(parts[:i + 2])
            jf.client = True

    def _shim(self, jf, parts, i):
        j = i
        while j < len(parts) - 1 and not (parts[j] == 'shared' or VERSION.fullmatch(parts[j])):
            j += 1
        if j >= len(parts) - 1:
            return
        jf.concept = '/'.join(parts[i:j])
        jf.variant = parts[j]
        if jf.concept.startswith('client/'):
            jf.client = True
        self._root_dir(jf, parts, j + 1)

    def expected_package_prefix(self, jf):
        """The package the file's place requires, or None when the place itself is wrong."""
        root = self.arch.root
        if jf.root_dir is None:
            return None
        if jf.area == 'core':
            return root + ('.client' if jf.client else '')
        if jf.area == 'loader':
            return f'{root}.{jf.loader}' + ('.client' if jf.client else '')
        if jf.area in ('shim', 'loadershim'):
            base = f'{root}.shim' if jf.area == 'shim' else f'{root}.{jf.loader}.shim'
            path = jf.concept.split('/')
            if jf.root_dir.endswith('client/java') and path[0] != 'client':
                path = ['client'] + path
            return base + '.' + '.'.join(path)
        return None


def unit_of_package(arch, pkg):
    """The unit a package belongs to:
    ('core', 'pile' | 'client/pile' | '')   core and its client tree
    ('shim', 'itemrender' | 'client/itemrender')
    ('loader', loader, 'pile' | 'client/gesture' | 'mixin' | '')
    ('lshim', loader, 'protection' | 'client/network')
    ('ext', package)                         anything outside the mod
    """
    root = arch.root
    if pkg is None:
        return None
    if pkg != root and not pkg.startswith(root + '.'):
        return ('ext', pkg)
    rest = pkg[len(root) + 1:].split('.') if pkg != root else []
    if not rest:
        return ('core', '')
    if rest[0] == 'shim':
        r = rest[1:]
        if r[:1] == ['client']:
            return ('shim', 'client/' + (r[1] if len(r) > 1 else ''))
        return ('shim', r[0] if r else '')
    if rest[0] in arch.loaders:
        loader, r = rest[0], rest[1:]
        if r[:1] == ['shim']:
            r = r[1:]
            if r[:1] == ['client']:
                return ('lshim', loader, 'client/' + (r[1] if len(r) > 1 else ''))
            return ('lshim', loader, r[0] if r else '')
        if r[:1] == ['client']:
            return ('loader', loader, 'client/' + (r[1] if len(r) > 1 else ''))
        return ('loader', loader, r[0] if r else '')
    if rest[0] == 'client':
        return ('core', 'client/' + (rest[1] if len(rest) > 1 else ''))
    return ('core', rest[0])


def package_of_import(name):
    """The package of an imported name: the segments before the first one that starts with a capital."""
    segs = name.split('.')
    out = []
    for s in segs:
        if s == '*' or (s and s[0].isupper()):
            break
        out.append(s)
    return '.'.join(out)


def is_client_unit(unit):
    if unit is None:
        return False
    if unit[0] == 'ext':
        segs = unit[1].split('.')
        # Client-only external packages: any package with a `client` segment (Minecraft's
        # net.minecraft.client, the loaders' client packages), and com.mojang.blaze3d (survey
        # client-names.md cites its classes among the client names).
        return 'client' in segs or unit[1].startswith('com.mojang.blaze3d')
    return unit[-1].startswith('client/') or unit[-1] == 'client'


def unit_label(unit):
    if unit is None:
        return '?'
    if unit[0] == 'core':
        return unit[1] or '<root>'
    if unit[0] == 'shim':
        return 'shim ' + unit[1]
    if unit[0] == 'loader':
        return f'loader {unit[1]}' + (f' {unit[2]}' if unit[2] else '')
    if unit[0] == 'lshim':
        return f'loader {unit[1]} shim {unit[2]}'
    return unit[1]
