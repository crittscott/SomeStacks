"""The checks. Each takes (tree, arch, result) and records failures and notes in the result.

A failure is a rule broken. A note is printed with --review: a line the check could not
judge (prose in a table, a call whose allowed callers are only described in words) or a
report (DS-5's line counts, which are reported and never fail).
"""
import fnmatch
import hashlib
import re
from collections import defaultdict
from pathlib import Path

from . import java
from .tree import unit_of_package, package_of_import, is_client_unit, unit_label

# Package prefixes of the loaders' APIs (survey path keys: F/ = net/minecraftforge,
# N/ = net/neoforged/neoforge, Fabric API under net/fabricmc; see survey/networking.md, storage.md).
LOADER_PREFIXES = ('net.minecraftforge.', 'net.neoforged.', 'net.fabricmc.')

# The Java packages of the libraries named in architecture.md §3. Names to packages; the lists
# of who may use them are read from the table. Sources: night-config (survey config.md PF-245;
# the renamed copy keeps `nightconfig` in its package, whatever prefix the build gives it),
# Gson (Minecraft's own library), and the claim mods (survey placement.md PF-46, protection.md:
# eu/pb4/common/protection, dev/ftb/mods/ftbchunks, xaero/pac).
LIBRARY_PACKAGES = {
    'night-config': ('com.electronwill.nightconfig', '.nightconfig'),
    'Gson': ('com.google.gson',),
    'Common Protection API': ('eu.pb4.common.protection',),
    'FTB Chunks': ('dev.ftb.mods.ftbchunks',),
    'OPAC': ('xaero.pac',),
}

# Types whose static fields are registration objects (AR-13 exempts them as a class).
REGISTRATION_TYPE = re.compile(
    r'^(?:[\w.]*\.)?(Block|BlockEntityType|SoundEvent|Item|KeyMapping|EntityType|MenuType|ParticleType|'
    r'RegistryObject|DeferredHolder|DeferredBlock|DeferredItem|DeferredRegister|Holder|Holder\.Reference|'
    r'ResourceKey|TagKey|CustomPacketPayload\.Type|PayloadType|StreamCodec|Type)(<.*>)?$')
MUTABLE_TYPE = re.compile(
    r'(\[\]|^(?:[\w.]*\.)?(Atomic\w+|List|ArrayList|LinkedList|Map|HashMap|LinkedHashMap|TreeMap|EnumMap|'
    r'WeakHashMap|IdentityHashMap|Set|HashSet|LinkedHashSet|TreeSet|EnumSet|Collection|Deque|ArrayDeque|'
    r'Queue|Concurrent\w+|CopyOnWrite\w+|StringBuilder|BitSet|ThreadLocal|\w+2\w+(Map|Set|List)|Object\w*Map|'
    r'Int\w*(List|Map|Set)|Long\w*(List|Map|Set))\b)')
IMMUTABLE_INIT = re.compile(r'\b(List|Set|Map)\.(of|copyOf)\b|Collections\.(unmodifiable|empty)|Immutable\w+\.')

# VO-5: abbreviations searched for, besides those principles.md VO-5 names. A word Minecraft or Java
# already uses in an API name (pos, min, max, nbt, id, uv, gui) is not in this list.
ABBREVIATIONS = {
    'idx', 'cnt', 'ctx', 'buf', 'tmp', 'msg', 'msgs', 'cfg', 'conf', 'btn', 'mgr', 'impl', 'util', 'utils',
    'str', 'obj', 'arr', 'dst', 'len', 'num', 'val', 'vals', 'pkt', 'evt', 'prev', 'cur', 'curr', 'calc',
    'elem', 'inst', 'attr', 'ret', 'res', 'desc', 'lvl', 'plr', 'stk', 'amt',
    'qty', 'dir', 'rand', 'cb', 'svc', 'ref', 'refs', 'loc', 'cmd', 'cmds', 'srv',
}

# ADR-7 §8: the vanilla names that resolve a model (survey client-names.md PF-194, PF-195).
RESOLVE_NAMES = ('getModel', 'updateForTopItem', 'getItemModelResolver', 'blockModelResolver', 'BlockModelResolver')
# ADR-6 §12: the data fixer (survey saving.md, the item data fixer fact).
DATA_FIXER_NAMES = ('DataFixers', 'getDataFixer', 'getFixerUpper')
# ADR-8 §10: Java calls that write or rename a file.
FILE_WRITE = re.compile(r'\bFiles\s*\.\s*(write|writeString|move|copy|newBufferedWriter|newOutputStream|createFile)\s*\(|'
                        r'\bnew\s+(FileOutputStream|FileWriter|RandomAccessFile|PrintWriter\s*\(\s*(new\s+File|"|\w+\s*\)))|'
                        r'\.renameTo\s*\(|\bFileChannel\s*\.\s*open\s*\(')
# ADR-8 §10: the loaders' config systems (survey config.md).
LOADER_CONFIG_NAMES = ('ForgeConfigSpec', 'ModConfigSpec', 'registerConfig')
# ADR-9 §17: the loaders' path-type hooks (survey block-queries.md PF-71).
PATH_TYPE_HOOKS = ('getBlockPathType', 'getAdjacentBlockPathType', 'LandPathTypeRegistry')


class Result:
    def __init__(self, name):
        self.name = name
        self.failures = []   # (where, line, rule, message)
        self.notes = []
        self.summary = ''
        self.checked = 0

    def fail(self, where, line, rule, msg):
        self.failures.append((where, line, rule, msg))

    def note(self, where, line, rule, msg):
        self.notes.append((where, line, rule, msg))


def code_files(tree):
    return [f for f in tree.files if f.area in ('core', 'shim', 'loader', 'loadershim') and f.unit]


def is_core(f, pkg=None):
    return f.unit and f.unit[0] == 'core' and (pkg is None or f.unit[1] == pkg)


def is_loader(f):
    return f.unit and f.unit[0] in ('loader', 'lshim')


def shim_name(unit):
    return unit[1].replace('client/', '') if unit and unit[0] == 'shim' else None


def arch_ref(arch, line):
    return f'architecture.md:{line}'


# ---------------------------------------------------------------- deps (DS-6, ADR-1 §11, ADR-5 §8)

def references(f, arch):
    """(line, package, name) of every import and of every fully qualified name in the code."""
    out = [(ln, package_of_import(n), n) for ln, n, _ in f.imports]
    for ln, q in java.qualified_names(f):
        if q.split('.')[0] in ('net', 'com', 'org', 'dev', 'eu', 'xaero', 'io', 'java', 'javax'):
            out.append((ln, package_of_import(q), q))
    return [r for r in out if r[1]]


def library_of(pkg):
    for lib, prefixes in LIBRARY_PACKAGES.items():
        for p in prefixes:
            if (p.startswith('.') and ('.' + pkg + '.').find(p + '.') >= 0) or pkg == p or pkg.startswith(p + '.'):
                return lib
    return None


def check_deps(tree, arch, r):
    files = code_files(tree)
    _check_order(arch, r)
    if not files:
        r.summary = 'nothing to check (no Java); the table and its cycle-check order agree' if not r.failures else ''
        return
    edges = defaultdict(set)
    edge_lines = {}
    count = 0
    lib_rows = {lib: (allowed, line) for lib, allowed, line in arch.libraries}
    for f in files:
        src = f.unit
        for ln, pkg, name in references(f, arch):
            tgt = unit_of_package(arch, pkg)
            if tgt == src:
                continue
            count += 1
            if is_client_unit(tgt) and not f.client:
                r.fail(f.rel, ln, 'DS-9, ADR-5 §8', f'imports client code ({name}) outside a client root')
                continue
            if tgt[0] == 'ext':
                p = tgt[1]
                if (p + '.').startswith(LOADER_PREFIXES) and src[0] in ('core', 'shim'):
                    r.fail(f.rel, ln, 'ADR-1 §11' if src[0] == 'core' else 'ADR-1 §8',
                           f'{"the core" if src[0] == "core" else "a core shim"} imports a loader class ({name})')
                lib = library_of(p)
                if lib in lib_rows:
                    allowed, line = lib_rows[lib]
                    if not (src[0] == 'core' and src[1] in allowed):
                        r.fail(f.rel, ln, f'DS-6 ({arch_ref(arch, line)})',
                               f'{unit_label(src)} uses {lib}; only {", ".join(allowed)} may')
                continue
            if src[0] == 'core':
                if src[1] not in arch.packages:
                    continue      # the tree check reports a package the table lacks
                if tgt[0] == 'core':
                    d = tgt[1]
                    edges[src[1]].add(d)
                    edge_lines.setdefault((src[1], d), (f.rel, ln))
                    if d not in arch.everyone_may_use and d not in arch.allowed.get(src[1], set()):
                        r.fail(f.rel, ln, 'DS-6', f'{src[1]} may not use {d or "the root package"} ({name})')
                elif tgt[0] == 'shim':
                    if not arch.core_shims_for_all:
                        r.fail(f.rel, ln, 'DS-6', f'{src[1]} may not use shim {tgt[1]}')
                else:
                    r.fail(f.rel, ln, 'ADR-1 §11', f'the core imports loader code ({name})')
            elif src[0] == 'shim':
                if tgt[0] == 'core':
                    r.fail(f.rel, ln, 'ADR-1 §6, §11', f'shim {src[1]} imports the core ({name})')
                elif tgt[0] == 'shim':
                    s, d = shim_name(src), shim_name(tgt)
                    if d != s and d not in arch.shim_extends.get(s, set()) and d not in arch.shim_uses.get(s, set()):
                        r.fail(f.rel, ln, 'ADR-1 §11, ADR-9 §5', f'shim {s} may not use shim {d}')
                else:
                    r.fail(f.rel, ln, 'ADR-1 §11', f'shim {src[1]} imports loader code ({name})')
            else:
                if tgt[0] in ('loader', 'lshim') and tgt[1] != src[1]:
                    r.fail(f.rel, ln, f'DS-6 ({arch_ref(arch, arch.loader_rule[0])})',
                           f'loader {src[1]} imports the tree of loader {tgt[1]} ({name})')
    _check_users(tree, arch, r, files)
    _check_only_calls(tree, arch, r, files)
    for cycle in _cycles(edges):
        a, b = cycle[0], cycle[1]
        where = edge_lines.get((a, b), ('?', 0))
        r.fail(where[0], where[1], 'DS-6', 'dependency cycle: ' + ' -> '.join(cycle + [cycle[0]]))
    r.checked = len(files)
    r.summary = f'{len(files)} files, {count} references to other units'


def _check_order(arch, r):
    """The table's allowed imports must all point to an earlier group of the cycle-check order."""
    index = {}
    for i, group in enumerate(arch.order):
        for p in group:
            index[p] = i
    for p in arch.allowed:
        if p not in index:
            r.fail('architecture.md', arch.order_line, 'DS-6', f'{p} is missing from the cycle-check order')
            continue
        for d in arch.allowed[p]:
            if d in index and index[d] >= index[p] and d not in arch.everyone_may_use:
                r.fail('architecture.md', arch.order_line, 'DS-6',
                       f'the table lets {p} use {d}, which is not earlier in the cycle-check order')


def _cycles(edges):
    index, low, stack, on, out, n = {}, {}, [], set(), [], [0]

    def visit(v):
        index[v] = low[v] = n[0]; n[0] += 1
        stack.append(v); on.add(v)
        for w in sorted(edges.get(v, ())):
            if w not in index:
                visit(w); low[v] = min(low[v], low[w])
            elif w in on:
                low[v] = min(low[v], index[w])
        if low[v] == index[v]:
            comp = []
            while True:
                w = stack.pop(); on.discard(w); comp.append(w)
                if w == v:
                    break
            if len(comp) > 1:
                out.append(sorted(comp))
    for v in sorted(edges):
        if v not in index:
            visit(v)
    return out


def class_refs(f, arch, cls, pkg):
    """Lines where file f names the core class `cls` of package `pkg`: in the same package by its
    name; elsewhere through an import of it (or of its package with *), or a qualified name."""
    full = f'{arch.root}.{pkg.replace("/", ".")}'
    if f.unit == ('core', pkg):
        return java.word_lines(f, cls)
    imported = any(n == f'{full}.{cls}' or n.startswith(f'{full}.{cls}.') or n == f'{full}.*'
                   for _, n, _ in f.imports)
    lines = []
    if imported:
        lines = [ln for ln in java.word_lines(f, cls)
                 if not any(ln == il and (n.startswith(f'{full}.{cls}') or n == f'{full}.*') for il, n, _ in f.imports)]
        lines += [il for il, n, _ in f.imports if n == f'{full}.{cls}' or n.startswith(f'{full}.{cls}.')]
    lines += [ln for ln, q in java.qualified_names(f) if q == f'{full}.{cls}']
    implementing = set()
    for t in f.types:
        if re.search(r'\b(implements|extends)\b[^{]*\b' + cls + r'\b', t.header):
            implementing.update(range(t.line, t.line + 4))
            implementing.update(il for il, n, _ in f.imports if n == f'{full}.{cls}')
    return sorted(set(ln for ln in lines if ln not in implementing))


def _check_users(tree, arch, r, files):
    for target, pkgs, kinds, classes, line, text in arch.users:
        rule = f'DS-6 ({arch_ref(arch, line)})'
        if target in arch.packages:
            for f in files:
                if f.unit == ('core', target):
                    continue
                for ln, pkg, name in references(f, arch):
                    if unit_of_package(arch, pkg) != ('core', target):
                        continue
                    ok = ((is_loader(f) and 'loader code' in kinds) or (f.client and 'client code' in kinds)
                          or (is_core(f) and f.unit[1] in pkgs))
                    if not ok:
                        r.fail(f.rel, ln, rule, f'{unit_label(f.unit)} may not use {target}')
            continue
        pkg = arch.package_of_class(target)
        if pkg is None:
            continue
        # "users of `GestureTable` (through `Gesture`)": the first column says who reaches it.
        first_cell = arch.doc.lines[line - 1].split('|')[1]
        via = re.search(r'\(through `(\w+)`\)', first_cell)
        for f in files:
            if f.classname == target:
                continue
            lines = class_refs(f, arch, target, pkg)
            if not lines:
                continue
            if via:
                if f.classname != via.group(1):
                    for ln in lines:
                        r.fail(f.rel, ln, rule, f'{target} is reached only through {via.group(1)}')
                continue
            ok = f.classname in classes or (is_core(f) and f.unit[1] in pkgs)
            if not ok:
                for ln in lines:
                    r.fail(f.rel, ln, rule, f'{f.classname} may not use {target}')
            elif is_core(f) and (target, f.unit[1]) in arch.user_prose:
                for ln in lines:
                    r.note(f.rel, ln, rule, f'{f.classname} uses {target}: {f.unit[1]} may use it '
                           f'"{arch.user_prose[(target, f.unit[1])]}"')
        if via:
            for f in files:
                if f.classname == via.group(1) or f.unit == ('core', pkg) and f.classname == target:
                    continue
                lines = class_refs(f, arch, via.group(1), pkg)
                for ln in lines:
                    r.note(f.rel, ln, rule, f'{f.classname} uses {via.group(1)}; if it reaches {target}, it must be '
                           f'one of: {text}')


def _check_only_calls(tree, arch, r, files):
    for caller, names, line in arch.only_calls:
        rule = f'ADR-3 §13 ({arch_ref(arch, line)})'
        methods = []
        for n in names:
            if n[0].islower():
                methods.append(n)
                continue
            # an interface named here: its methods with parameters are the calls (its name method has none)
            decl = [f for f in files if f.classname == n]
            if not decl:
                if files:
                    r.note('-', 0, rule, f'{n} is not in the tree yet; calls to it are not checked')
                continue
            for m in decl[0].methods:
                if m.params and 'static' not in m.modifiers:
                    methods.append(m.name)
        for f in files:
            if f.classname == caller:
                continue
            implementing = any(re.search(r'\bimplements\b[^{]*\b' + n + r'\b', t.header) for t in f.types for n in names)
            for m in methods:
                for ln in java.calls(f, m):
                    if implementing and any(x.name == m and x.line == ln for x in f.methods):
                        continue
                    r.fail(f.rel, ln, rule, f'only {caller} calls {m}')


# ---------------------------------------------------------------- tree (ADR-1 §8, §11, ADR-2 §12, DS-8, DS-9)

def check_tree(tree, arch, r):
    files = tree.files
    if not files:
        r.summary = 'nothing to check (no Java)'
        return
    for f in files:
        if f.area == 'version':
            r.fail(f.rel, 1, 'ADR-1 §11', 'version/ holds no Java')
            continue
        if f.area == 'gradle':
            r.note(f.rel, 1, 'ADR-1 §8', 'Java under gradle/ is build logic and is not checked')
            continue
        if f.area == 'other':
            r.fail(f.rel, 1, 'ADR-1 §8', 'Java file outside core/, shim/ and loader/')
            continue
        if f.loader and f.loader not in arch.loaders:
            r.fail(f.rel, 1, 'ADR-1 §8', f'loader directory "{f.loader}" is not one of {", ".join(arch.loaders)}')
        if f.root_dir is None:
            r.fail(f.rel, 1, 'ADR-1 §8', 'not under java/ or client/java/ of a code directory')
            continue
        if not f.package:
            r.fail(f.rel, 1, 'ADR-1 §8', 'no package line')
            continue
        below = f.rel[len(f.root_dir) + 1:].rsplit('/', 1)[0] if '/' in f.rel[len(f.root_dir) + 1:] else ''
        if below != f.package.replace('.', '/'):
            r.fail(f.rel, f.package_line, 'ADR-1 §8', f'package {f.package} does not match its directory {below}')
        expected = tree.expected_package_prefix(f)
        kind = {'core': 'core', 'shim': 'shim', 'loader': 'loader', 'loadershim': 'lshim'}[f.area]
        if f.area != 'core' and f.unit[0] == 'core':
            r.fail(f.rel, f.package_line, 'ADR-2 §12, ADR-1 §8', f'declares the core package {f.package} outside core/')
            continue
        if f.unit[0] != kind or not (f.package == expected or f.package.startswith(expected + '.')):
            r.fail(f.rel, f.package_line, 'ADR-1 §8', f'package {f.package} does not belong here; expected {expected}')
            continue
        if f.client != is_client_unit(f.unit):
            r.fail(f.rel, f.package_line, 'DS-9', 'client package outside a client root, or the reverse')
        _check_concept(tree, arch, r, f)
    _check_duplicates(tree, arch, r)
    _check_variants(tree, arch, r)
    r.checked = len(files)
    r.summary = f'{len(files)} files'


LOADER_CLASS_PREFIX = {'fabric': 'Fabric', 'forge': 'Forge', 'neoforge': 'NeoForge'}


def _check_concept(tree, arch, r, f):
    u = f.unit
    segs = f.package.split('.')
    if u[0] == 'core':
        if u[1] not in arch.packages:
            r.fail(f.rel, f.package_line, 'DS-1, GV-2', f'package {u[1] or "<root>"} is not in architecture.md §2.2 or §2.3')
        else:
            depth = len(segs) - len(arch.root.split('.')) - (2 if u[1].startswith('client/') else 1)
            if depth > 0:
                r.fail(f.rel, f.package_line, 'DS-2, GV-2', f'subpackage {f.package} is not in architecture.md §2.2 or §2.3')
    elif u[0] == 'shim':
        name = shim_name(u)
        client = u[1].startswith('client/')
        if name not in (arch.client_shims if client else arch.shims):
            other = name in (arch.shims if client else arch.client_shims)
            r.fail(f.rel, f.package_line, 'DS-9, ADR-9 §7.3' if other else 'ADR-1 §11',
                   f'shim {name} is {"a " + ("non-client" if client else "client") + " shim" if other else "not in architecture.md §2.4"}')
        if f.concept and f.concept.replace('client/', '') != name:
            r.fail(f.rel, f.package_line, 'ADR-1 §8', f'shim directory {f.concept} declares package of shim {name}')
    else:
        concept = u[2]
        allowed = set(arch.loader_concepts) | {c for c in arch.packages if not c.startswith('client/')}
        allowed |= {'mixin', 'client/mixin'}
        if concept in ('', 'client/'):
            # DS-8's one exception (architecture.md §2.5): the loader's entry classes.
            prefix = LOADER_CLASS_PREFIX.get(u[1], u[1])
            entry = prefix + ('ClientEntry' if concept == 'client/' else 'Entry')
            if u[0] != 'loader' or f.classname != entry:
                r.fail(f.rel, f.package_line, 'DS-8',
                       f'only {entry} may be in the loader tree root; other classes belong under the concept they serve')
        elif concept not in allowed:
            r.fail(f.rel, f.package_line, 'DS-8', f'concept {concept} is not in architecture.md §2.2 or §2.5')
        if u[0] == 'lshim' and f.concept:
            base = f.concept.split('/')
            if base[0] == 'client':
                base = base[1:]
            if base and base[0] != concept.replace('client/', ''):
                r.fail(f.rel, f.package_line, 'ADR-1 §8', f'loader shim directory {f.concept} declares concept {concept}')


def _check_duplicates(tree, arch, r):
    core = defaultdict(list)
    for f in tree.files:
        if f.area == 'core':
            for t in f.types:
                if t.top:
                    core[t.name].append(f)
    for f in tree.files:
        if f.area == 'shim':
            for t in f.types:
                if t.top and t.name in core:
                    r.fail(f.rel, t.line, 'ADR-1 §11', f'class {t.name} exists both in the core and in a shim '
                           f'({core[t.name][0].rel})')


def _check_variants(tree, arch, r):
    groups = defaultdict(lambda: defaultdict(dict))   # (area, loader, concept) -> variant -> class -> file
    for f in tree.files:
        if f.area in ('shim', 'loadershim') and f.variant and f.root_dir:
            for t in f.types:
                if t.top:
                    groups[(f.area, f.loader, f.concept)][f.variant][t.name] = f
    for key, variants in groups.items():
        shared = variants.get('shared', {})
        named = {v: c for v, c in variants.items() if v != 'shared'}
        for v, classes in named.items():
            for name, f in classes.items():
                if name in shared:
                    r.fail(f.rel, 1, 'ADR-1 §6', f'{name} is in both shared/ and variant {v}')
        if len(named) < 2:
            continue
        all_names = set().union(*[set(c) for c in named.values()])
        for v, classes in sorted(named.items()):
            for missing in sorted(all_names - set(classes)):
                other = next(c[missing] for c in named.values() if missing in c)
                r.fail(other.rel, 1, 'architecture.md §2.4', f'class {missing} is not in variant {v} of shim {key[2]}')
        for name in sorted(set.intersection(*[set(c) for c in named.values()])):
            sigs = {}
            for v, classes in named.items():
                f = classes[name]
                sigs[v] = {(m.name, len(m.params)) for m in f.methods
                           if m.owner == name and 'private' not in m.modifiers and '@Override' not in m.annotations}
            base_v = sorted(sigs)[0]
            for v, s in sigs.items():
                for diff in sorted(s ^ sigs[base_v]):
                    f = named[v][name] if diff in s else named[base_v][name]
                    r.fail(f.rel, 1, 'architecture.md §2.4',
                           f'{name}.{diff[0]} ({diff[1]} parameters) is not in every variant of shim {key[2]}')


# ---------------------------------------------------------------- public (DS-2)

def check_public(tree, arch, r):
    files = [f for f in code_files(tree) if is_core(f) and f.unit[1] in arch.packages and f.area == 'core']
    if not files:
        r.summary = 'nothing to check (no core classes)'
        return
    unnamed_used = defaultdict(list)
    for f in files:
        d = arch.packages[f.unit[1]]
        for t in f.types:
            if not t.top or 'public' not in t.modifiers:
                continue
            if d['every_public'] or t.name == d['governing'] or t.name in d['public']:
                continue
            if d['unnamed_public']:
                unnamed_used[f.unit[1]].append((f, t))
                continue
            r.fail(f.rel, t.line, 'DS-2', f'{t.name} is public but is not one of the public classes of '
                   f'{f.unit[1]} in architecture.md:{d["line"]}')
    for pkg, items in unnamed_used.items():
        d = arch.packages[pkg]
        for i, (f, t) in enumerate(items):
            if i < len(d['unnamed_public']):
                r.note(f.rel, t.line, 'DS-2', f'{t.name} is public; the table names it only in prose: '
                       f'{"; ".join(d["unnamed_public"])}')
            else:
                r.fail(f.rel, t.line, 'DS-2', f'{t.name} is public; {pkg} has more public classes than '
                       f'architecture.md:{d["line"]} lists')
    r.checked = len(files)
    r.summary = f'{len(files)} core classes'


# ---------------------------------------------------------------- size (DS-5, reported only)

def counted_lines(f):
    n = 0
    for line in f.masked.splitlines():
        s = line.strip()
        if not s or re.match(r'(import|package)\s', s):
            continue
        n += 1
    return n


def check_size(tree, arch, r):
    files = code_files(tree)
    if not files:
        r.summary = 'nothing to check (no Java)'
        return
    reasons = set()
    for _, names in arch.ds5_reasons:
        reasons.update(names)
    biggest = (0, None)
    over = 0
    packages = defaultdict(list)
    for f in files:
        n = counted_lines(f)
        r.note(f.rel, 1, 'DS-5', f'{f.classname}: {n} lines')
        biggest = max(biggest, (n, f.rel))
        if n > arch.ds5_lines:
            over += 1
            why = ' (reason in architecture.md)' if f.classname in reasons else ''
            r.note(f.rel, 1, 'DS-5 report', f'{f.classname} has {n} lines, over {arch.ds5_lines}{why}')
        key = (unit_label(f.unit), f.variant)
        packages[key].append(f)
    for (label, variant), fs in packages.items():
        if variant and variant != 'shared':
            fs = fs + packages.get((label, 'shared'), [])
        if len(fs) > arch.ds5_classes:
            name = label.split(' ')[-1]
            why = ' (reason in architecture.md)' if name in reasons else ''
            over += 1
            r.note(fs[0].rel.rsplit('/', 1)[0], 0, 'DS-5 report',
                   f'{label}{" " + variant if variant else ""} has {len(fs)} classes, more than {arch.ds5_classes}{why}')
    r.checked = len(files)
    r.summary = (f'{len(files)} classes, largest {biggest[0]} lines; {over} over a trigger'
                 + (' (listed below)' if over else ''))


# ---------------------------------------------------------------- abbreviations (VO-5)

def words(identifier):
    return re.findall(r'[A-Z]+(?=[A-Z][a-z])|[A-Z]?[a-z]+|[A-Z]+|\d+', identifier)


def check_abbreviations(tree, arch, r):
    files = code_files(tree)
    if not files:
        r.summary = 'nothing to check (no Java)'
        return
    # The words VO-5 names are matched as written (`BE` in `StackBE`, `Idx` in `slotIdx`), or as a
    # whole name in lower case (`be`); the script's own list is matched in any case. Overrides keep
    # Minecraft's names (VO-2) and are not searched.
    named = set(arch.vo5_out) - set(arch.vo5_allowed)
    named_lower = {w.lower() for w in named}
    own = ABBREVIATIONS - {w.lower() for w in arch.vo5_allowed}
    overrides = set()
    n = 0
    for f in files:
        overrides = {(m.line, m.name) for m in f.methods if '@Override' in m.annotations}
        for ln, name, what in java.declared_names(f):
            if (ln, name) in overrides:
                continue
            n += 1
            ws = words(name)
            bad = [w for w in ws if w in named or w.lower() in own or (w[0].isupper() and w.lower() in named_lower
                                                                       and w.upper() == w and len(ws) > 1)]
            if name.lower() in named_lower and name == name.lower():
                bad.append(name)
            if bad:
                r.fail(f.rel, ln, 'VO-5', f'{what} {name}: abbreviation {", ".join(bad)}')
    r.checked = len(files)
    r.summary = f'{n} declared names'


# ---------------------------------------------------------------- stack-type tests (AR-5)

def check_stacktype(tree, arch, r):
    files = code_files(tree)
    if not files:
        r.summary = 'nothing to check (no Java)'
        return
    d = arch.packages['stacktype']
    types = [d['governing']] + [p for p in d['parts'] if p.endswith('Type') and p != d['governing']]
    gov = d['governing']
    constants = []
    for f in files:
        if f.classname == gov and is_core(f, 'stacktype'):
            constants += [x.name for x in f.fields if 'static' in x.modifiers and x.type.split('<')[0] == gov]
    # AR-5: "outside the type definitions and rendering"
    allowed = {('core', 'stacktype'), ('core', 'client/appearance')}
    pats = [r'\binstanceof\s+(' + '|'.join(types) + r')\b',
            r'\b(' + '|'.join(types[1:]) + r')\s*\.\s*class\b' if len(types) > 1 else None,
            r'switch\s*\([^)]*\b(' + '|'.join(types) + r'|stackType|getStackType|type\s*\(\))[^)]*\)']
    if constants:
        c = '|'.join(constants)
        pats += [r'[=!]=\s*(' + gov + r'\s*\.\s*)?(' + c + r')\b', r'\b(' + gov + r'\s*\.\s*)?(' + c + r')\s*[=!]=',
                 r'\bequals\s*\(\s*(' + gov + r'\s*\.\s*)?(' + c + r')\b', r'\b(' + c + r')\s*\.\s*equals\s*\(',
                 r'\bcase\s+(' + gov + r'\s*\.\s*)?(' + c + r')\b']
    for f in files:
        if f.unit[:2] in allowed:
            continue
        for p in pats:
            if p:
                for ln, m in f.lines_matching(p):
                    r.fail(f.rel, ln, 'AR-5', f'tests the stack type: {m.group(0).strip()}')
    r.checked = len(files)
    r.summary = f'{len(files)} files; stack types {", ".join(types)}; constants {", ".join(constants) or "none yet"}'


# ---------------------------------------------------------------- static fields (AR-13, AR-11, ADR-9 §17)

def check_static(tree, arch, r):
    files = code_files(tree)
    if not files:
        r.summary = 'nothing to check (no Java)'
        return
    allowance = defaultdict(int)
    for desc, loc, line in arch.static_fields:
        allowance[loc] += 1
    found = defaultdict(list)
    n = 0
    for f in files:
        for x in f.fields:
            if 'static' not in x.modifiers:
                continue
            n += 1
            if re.search(r'(?<![\w.])Scope(?![\w.])', x.type) and x.owner != 'Scope':
                r.fail(f.rel, x.line, 'AR-13, ADR-9 §17', f'static field {x.name} holds a Scope')
            final = 'final' in x.modifiers
            mutable = not final or (MUTABLE_TYPE.search(x.type) and not IMMUTABLE_INIT.search(x.init))
            if not mutable or REGISTRATION_TYPE.match(x.type):
                continue
            loc = None
            if x.owner in allowance:
                loc = x.owner
            elif is_core(f) and f.unit[1] in allowance:
                loc = f.unit[1]
            found[loc].append((f, x))
    for loc, items in found.items():
        if loc is None:
            for f, x in items:
                r.fail(f.rel, x.line, 'AR-13', f'static mutable field {x.name} ({x.type}) is not on the list of '
                       f'architecture.md §6')
            continue
        for f, x in items[allowance[loc]:]:
            r.fail(f.rel, x.line, 'AR-13', f'static mutable field {x.name}: {loc} may hold {allowance[loc]} '
                   f'(architecture.md §6) and holds {len(items)}')
        for f, x in items[:allowance[loc]]:
            r.note(f.rel, x.line, 'AR-13', f'static mutable field {x.name} counted against {loc}\'s allowance')
    for f in files:
        if not f.client:
            continue
        # server objects: the types the scope table names, variables declared with them, and the
        # usual calls that return a server
        typed = r'\b(' + '|'.join(sorted(arch.server_objects)) + r')\b(?:<[^>]*>)?\s+(\w+)'
        server = sorted(arch.server_objects) + ['getServer', 'getSingleplayerServer']
        server += sorted({m.group(2) for _, m in f.lines_matching(typed)})
        for ln, m in f.lines_matching(r'\bScope\s*\.\s*\w+\s*\(([^;]*)'):
            args = m.group(1)
            hit = [s for s in server if re.search(r'\b' + s + r'\b', args)]
            if hit:
                r.fail(f.rel, ln, 'ADR-9 §17, AR-11', f'client code passes a server object ({", ".join(hit)}) to Scope')
    r.checked = len(files)
    r.summary = f'{n} static fields'


# ---------------------------------------------------------------- call lists (RV-4, AR-1, AR-3; ADR-2 §12)

def allowed_here(f, packages):
    if is_core(f) and f.unit[1] in packages:
        return True
    if f.unit[0] == 'shim' and 'shim:' + shim_name(f.unit) in packages:
        return True
    return False


def check_calls(tree, arch, r):
    files = code_files(tree)
    if not files:
        r.summary = 'nothing to check (no Java)'
        return
    n = 0
    for row in arch.call_rows:
        rule = f'RV-4 ({arch_ref(arch, row["line"])})'
        if row['overrides']:
            for name in row['methods']:
                owners = set()
                for f in files:
                    for m in f.methods:
                        if m.name != name or '@Override' not in m.annotations:
                            continue
                        if name == 'canBeReplaced' and not any('Fluid' in p[0] for p in m.params):
                            continue
                        n += 1
                        owners.add((unit_label(f.unit), m.owner))
                        if not allowed_here(f, row['packages']):
                            r.fail(f.rel, m.line, rule + ', AR-18', f'{name} is overridden outside '
                                   f'{", ".join(sorted(row["packages"]))}')
                if len(owners) > 1:
                    r.fail('-', 0, rule + ', ADR-9 §17', f'{name} is overridden in more than one class: '
                           + ', '.join(f'{a}.{b}' for a, b in sorted(owners)))
            continue
        for f in files:
            sites = [(ln, m) for m in row['methods'] for ln in java.calls(f, m)]
            sites += [(ln, x) for x in row['fields'] for ln in java.word_lines(f, x)]
            for ln, name in sites:
                n += 1
                if row['none']:
                    r.fail(f.rel, ln, rule + ', AR-3', f'{name} is not called for stacks')
                elif allowed_here(f, row['packages']):
                    r.note(f.rel, ln, rule, f'{name} in {unit_label(f.unit)}: allowed callers "{row["allowed_text"]}"')
                elif row['mapped']:
                    r.fail(f.rel, ln, rule + ', AR-3', f'{name} is called outside {", ".join(sorted(row["packages"]))}')
                else:
                    r.note(f.rel, ln, rule, f'{name} in {unit_label(f.unit)}: check against "{row["allowed_text"]}"')
    r.checked = len(files)
    r.summary = f'{n} call sites of the §9.1 names (allowed ones listed with --review)'


# ---------------------------------------------------------------- the ADRs' script and search lines

def check_adr2(tree, arch, r):
    """ADR-2 §12: `Contents` has only final fields, and no method returns its array or a stored stack.
    (Its other script lines are in the tree and calls checks.)"""
    gov = arch.packages['contents']['governing']
    files = [f for f in code_files(tree) if is_core(f, 'contents') and f.classname == gov]
    if not files:
        r.summary = f'nothing to check ({gov} not in the tree yet)'
        return
    for f in files:
        held = {x.name: x.type for x in f.fields if x.owner == gov}
        for x in f.fields:
            if x.owner == gov and 'final' not in x.modifiers:
                r.fail(f.rel, x.line, 'ADR-2 §12', f'{gov}.{x.name} is not final')
        for m in f.methods:
            if m.owner != gov or 'private' in m.modifiers:
                continue
            if '[]' in m.returns:
                r.fail(f.rel, m.line, 'ADR-2 §12', f'{gov}.{m.name} returns an array')
            for mm in re.finditer(r'\breturn\s+(?:this\s*\.\s*)?(\w+)\s*(\[[^;]*\])?\s*;', java.body_text(f, m)):
                t = held.get(mm.group(1), '')
                if ('[]' in t and not mm.group(2)) or (mm.group(2) and '[]' in t) or 'ItemStack' in t:
                    r.fail(f.rel, m.line, 'ADR-2 §12', f'{gov}.{m.name} returns its field {mm.group(1)} '
                           f'{mm.group(2) or ""} unchanged')
    r.checked = len(files)
    r.summary = f'{gov}: checked'


def check_adr3(tree, arch, r):
    """ADR-3 §13: events sent from one class per loader; a claim mod's package only in its own shims.
    (Only `Protection` calls ...: the deps check.)"""
    files = code_files(tree)
    if not files:
        r.summary = 'nothing to check (no Java)'
        return
    senders = defaultdict(set)
    for event, loaders, pattern, line in arch.events:
        for f in files:
            for ln, m in f.lines_matching(pattern):
                key = f.loader or 'core'
                senders[key].add((f.rel, f.classname))
                r.note(f.rel, ln, 'ADR-3 §13', f'sends the {event} event ({m.group(0).strip()})')
    for loader, classes in senders.items():
        if len(classes) > 1:
            for rel, cls in sorted(classes):
                r.fail(rel, 1, 'ADR-3 §13', f'{loader}: place, break and click events are sent from '
                       f'{len(classes)} classes, not one')
    claim_prefixes = {name: LIBRARY_PACKAGES.get(name, ()) for name in arch.claim_mods}
    for name, prefixes in claim_prefixes.items():
        if not prefixes:
            r.note('-', 0, 'ADR-3 §13', f'claim mod {name}: its package is not known to the script')
    by_package = defaultdict(set)
    for f in files:
        texts = [(ln, n) for ln, n, _ in f.imports] + java.qualified_names(f) + [(ln, v) for ln, v in f.literals]
        for ln, text in texts:
            for name, prefixes in claim_prefixes.items():
                if any(p in text for p in prefixes):
                    ok = f.unit[0] == 'lshim' and f.unit[2] == 'protection' and \
                        len(f.package.split('.')) > len(f.package.split('.shim.protection')[0].split('.')) + 2
                    if not ok:
                        r.fail(f.rel, ln, f'ADR-3 §13, DS-6 ({arch_ref(arch, arch.claim_mod_rule_line)})',
                               f'names the claim mod {name} ({text}) outside its own loader shim')
                    else:
                        by_package[f.package].add(name)
    for pkg, names in by_package.items():
        if len(names) > 1:
            r.fail(pkg, 0, 'ADR-3 §13', f'one shim package names several claim mods: {", ".join(sorted(names))}')
    r.checked = len(files)
    r.summary = f'{sum(len(c) for c in senders.values())} event-sending classes'


def check_adr4(tree, arch, r):
    """ADR-4 §12: no loader code names a torch, a mode or a stack type. (GestureTable's callers:
    the deps check.)"""
    files = [f for f in code_files(tree) if is_loader(f)]
    if not files:
        r.summary = 'nothing to check (no loader code)'
        return
    d = arch.packages['stacktype']
    types = [p for p in d['parts'] if p.endswith('Type') and p != d['governing']]
    modes = [n for p in arch.packages.values() for n in p['public'] if n.endswith('Mode')]
    gov = d['governing']
    pats = [(r'\b\w*TORCH\w*\b', 'a torch'),
            (r'\b(' + '|'.join(modes) + r')\b', 'a mode') if modes else None,
            (r'\b(' + '|'.join(types) + r')\b', 'a stack type') if types else None,
            (r'\b' + gov + r'\s*\.\s*[A-Z][A-Z0-9_]+\b', 'a stack type')]
    for f in files:
        for p in pats:
            if p:
                for ln, m in f.lines_matching(p[0]):
                    r.fail(f.rel, ln, 'ADR-4 §12', f'loader code names {p[1]}: {m.group(0)}')
    r.checked = len(files)
    r.summary = f'{len(files)} loader files'


def check_adr5(tree, arch, r):
    """ADR-5 §12: loader code names no single message. (Client imports and ClientSide: the deps
    check; the fingerprint: the protocol check.)"""
    files = [f for f in code_files(tree) if is_loader(f)]
    if not files:
        r.summary = 'nothing to check (no loader code)'
        return
    for f in files:
        for cls in arch.message_classes:
            for ln in java.word_lines(f, cls):
                r.fail(f.rel, ln, 'ADR-5 §12', f'loader code names the message {cls}')
    r.checked = len(files)
    r.summary = f'{len(files)} loader files; messages {", ".join(arch.message_classes)}'


KEY_CALL = re.compile(r'\.(?:put|get|contains|remove|read|store|child|list|getList|getCompound)\w*\s*\(\s*"([^"]+)"')


def check_adr6(tree, arch, r):
    """ADR-6 §12: only `saving` and the two shims name a saved key; only the item data shim calls the data fixer."""
    files = code_files(tree)
    if not files:
        r.summary = 'nothing to check (no Java)'
        return
    save_shims = arch.shims_whose_row_mentions('ADR-6')
    fixer_shims = arch.shims_whose_row_mentions('data fixer')

    def saving_unit(f):
        return is_core(f, 'saving') or shim_name(f.unit) in save_shims
    keys = set()
    for f in files:
        if saving_unit(f):
            keys.update(m.group(1) for m in KEY_CALL.finditer(f.code))
    for f in files:
        if not saving_unit(f):
            for ln, v in f.literals:
                if v in keys:
                    r.fail(f.rel, ln, 'ADR-6 §12', f'names the saved key "{v}" outside saving and shims '
                           f'{", ".join(save_shims)}')
        if shim_name(f.unit) not in fixer_shims:
            for name in DATA_FIXER_NAMES:
                for ln in java.word_lines(f, name):
                    r.fail(f.rel, ln, 'ADR-6 §12', f'{name}: only shim {", ".join(fixer_shims)} calls the data fixer')
    r.checked = len(files)
    r.summary = f'{len(keys)} saved keys found in saving and shims {", ".join(save_shims)}'


def check_adr7(tree, arch, r):
    """ADR-7 §8: no model is resolved outside a rebuild, a trial or a measurement. The script sees
    only where the vanilla resolve calls are; the callers of the resolving shim are listed for review."""
    files = code_files(tree)
    if not files:
        r.summary = 'nothing to check (no Java)'
        return
    resolvers = arch.shims_whose_row_mentions('resolving')
    for f in files:
        if shim_name(f.unit) in resolvers:
            continue
        for name in RESOLVE_NAMES:
            for ln in java.word_lines(f, name):
                r.fail(f.rel, ln, 'ADR-7 §8', f'{name} resolves a model outside shim {", ".join(resolvers)}')
    for f in files:
        if f.unit[0] == 'shim':
            continue
        for ln, pkg, name in references(f, arch):
            u = unit_of_package(arch, pkg)
            if u and u[0] == 'shim' and shim_name(u) in resolvers:
                r.note(f.rel, ln, 'ADR-7 §8', f'uses shim {shim_name(u)}: check that it resolves only in a '
                       'rebuild, a trial or a measurement')
    r.checked = len(files)
    r.summary = f'{len(files)} files; resolving shim {", ".join(resolvers)}'


def check_adr8(tree, arch, r):
    """ADR-8 §10: only `SafeFile` writes or renames the mod's files; nothing calls a loader's config system."""
    files = code_files(tree)
    if not files:
        r.summary = 'nothing to check (no Java)'
        return
    safe, pkg = arch.part_described_as('writes and renames')
    for f in files:
        if not (f.classname == safe and is_core(f, pkg)):
            for ln, m in f.lines_matching(FILE_WRITE):
                r.fail(f.rel, ln, 'ADR-8 §10', f'writes or renames a file ({m.group(0).strip()}) outside {safe}')
        for name in LOADER_CONFIG_NAMES:
            for ln in java.word_lines(f, name):
                r.fail(f.rel, ln, 'ADR-8 §10', f'{name}: the mod does not use a loader\'s config system')
    r.checked = len(files)
    r.summary = f'{len(files)} files; file writer {safe}'


def check_adr9(tree, arch, r):
    """ADR-9 §17 searches: admission is called only from deposit; no loader path-type hook.
    (Overridden once each: the calls check. DS-6 and AR-13: the deps, public and static checks.)"""
    files = code_files(tree)
    if not files:
        r.summary = 'nothing to check (no Java)'
        return
    for f in files:
        for ln, m in f.lines_matching(r'(?<![\w$])(admi[st]\w*)\s*\('):
            if any(x.name == m.group(1) and x.line == ln for x in f.methods):
                continue
            if is_core(f, 'stacktype'):
                continue
            if is_core(f, 'pile'):
                r.note(f.rel, ln, 'ADR-9 §17', f'{m.group(1)} called in pile: check that it is the deposit operation')
            else:
                r.fail(f.rel, ln, 'ADR-9 §17, §11.5', f'{m.group(1)}: admission is asked only by deposit, in pile')
        for name in PATH_TYPE_HOOKS:
            for ln in java.word_lines(f, name):
                r.fail(f.rel, ln, 'ADR-9 §17', f'{name}: no loader path-type hook exists')
    r.checked = len(files)
    r.summary = f'{len(files)} files'


# ---------------------------------------------------------------- protocol fingerprint (ADR-5 §7)

def read_protocol(path):
    spec = {'version': None, 'constant': None, 'files': [], 'fingerprint': None, 'reasons': []}
    for i, line in enumerate(Path(path).read_text(encoding='utf-8').splitlines(), 1):
        s = line.strip()
        if not s or s.startswith('#'):
            continue
        word, _, rest = s.partition(' ')
        rest = rest.strip()
        if word == 'version':
            spec['version'] = int(rest)
        elif word == 'constant':
            spec['constant'] = rest
        elif word == 'file':
            spec['files'].append(rest)
        elif word == 'fingerprint':
            spec['fingerprint'] = rest
            spec['fingerprint_line'] = i
        elif word == 'reason':
            spec['reasons'].append(rest)
    return spec


def protocol_files(root, patterns):
    out = set()
    for p in Path(root).rglob('*.java'):
        rel = p.relative_to(root).as_posix()
        if any(fnmatch.fnmatch(rel, pat) for pat in patterns):
            out.add(rel)
    return sorted(out)


def fingerprint(root, rels):
    h = hashlib.sha256()
    for rel in rels:
        text = (Path(root) / rel).read_text(encoding='utf-8', errors='replace')
        code, _, _ = java.strip(text)
        h.update(rel.encode())
        h.update(re.sub(r'\s+', '', code).encode())
    return h.hexdigest()[:16]


def check_protocol(tree, arch, r, protocol_path):
    spec = read_protocol(protocol_path)
    rels = protocol_files(tree.root, spec['files'])
    name = Path(protocol_path).name
    if not rels:
        if spec['fingerprint'] not in (None, 'none'):
            r.fail(name, spec.get('fingerprint_line', 0), 'ADR-5 §7', 'a fingerprint is recorded but no file matches')
        r.summary = 'nothing to check (no file that defines the protocol exists yet)'
        return
    now = fingerprint(tree.root, rels)
    recorded = (spec['fingerprint'] or 'none').split()
    expected = f'{spec["version"]} {len(spec["reasons"])} {now}'
    if recorded == ['none']:
        r.fail(name, spec.get('fingerprint_line', 0), 'ADR-5 §7',
               f'no fingerprint recorded for {len(rels)} files; run check.py --update-protocol')
    elif recorded[-1] != now:
        r.fail(name, spec.get('fingerprint_line', 0), 'ADR-5 §7',
               'the files that define the protocol changed: raise the version or add a reason line, '
               'then run check.py --update-protocol')
    if spec['constant'] and '.' in spec['constant']:
        cls, fld = spec['constant'].rsplit('.', 1)
        hits = [(f, x) for f in tree.files for x in f.fields if f.classname == cls and x.name == fld]
        if not hits:
            r.fail(name, 0, 'ADR-5 §7', f'the constant {spec["constant"]} is not in the tree')
        else:
            f, x = hits[0]
            if x.init.strip() != str(spec['version']):
                r.fail(f.rel, x.line, 'ADR-5 §7', f'{spec["constant"]} is {x.init.strip()}, the protocol file says '
                       f'{spec["version"]}')
    for rel in rels:
        r.note(rel, 0, 'ADR-5 §7', 'part of the protocol fingerprint')
    r.checked = len(rels)
    r.summary = f'{len(rels)} files fingerprinted, protocol version {spec["version"]}'
    r.expected_line = expected


def update_protocol(root, protocol_path):
    """Rewrite the fingerprint line. Refused when the files changed but neither the version was
    raised nor a reason line added since the fingerprint was recorded."""
    spec = read_protocol(protocol_path)
    rels = protocol_files(root, spec['files'])
    now = fingerprint(root, rels) if rels else None
    old = (spec['fingerprint'] or 'none').split()
    if now is None:
        new = 'none'
    else:
        if len(old) == 3 and old[2] != now:
            old_version, old_reasons = int(old[0]), int(old[1])
            if spec['version'] <= old_version and len(spec['reasons']) <= old_reasons:
                return False, ('the files changed: raise the version or add a "reason" line first '
                               f'(recorded: version {old_version}, {old_reasons} reasons)')
        new = f'{spec["version"]} {len(spec["reasons"])} {now}'
    lines = Path(protocol_path).read_text(encoding='utf-8').splitlines()
    for i, line in enumerate(lines):
        if line.strip().startswith('fingerprint'):
            lines[i] = f'fingerprint {new}'
    Path(protocol_path).write_text('\n'.join(lines) + '\n', encoding='utf-8')
    return True, f'fingerprint {new} ({len(rels)} files)'


CHECKS = {
    'deps': (check_deps, 'DS-6, DS-9, ADR-1 §11, ADR-5 §8/§12, ADR-3 §13, ADR-4 §12, ADR-9 §17: §3 table, cycles'),
    'tree': (check_tree, 'ADR-1 §8/§11, ADR-2 §12, DS-1, DS-8, DS-9: each class in its tree'),
    'public': (check_public, 'DS-2, ADR-9 §4.1/§17: public classes of the allowed kinds'),
    'size': (check_size, 'DS-5: line and class counts (reported, never a failure)'),
    'abbrev': (check_abbreviations, 'VO-5: abbreviations'),
    'stacktype': (check_stacktype, 'AR-5: tests of the stack type'),
    'static': (check_static, 'AR-13, AR-11, ADR-9 §17: static fields'),
    'calls': (check_calls, 'RV-4, AR-1, AR-3, ADR-2 §12, ADR-9 §17: call lists of architecture.md §9.1'),
    'adr2': (check_adr2, 'ADR-2 §12: Contents'),
    'adr3': (check_adr3, 'ADR-3 §13: events, claim mods'),
    'adr4': (check_adr4, 'ADR-4 §12: loader code'),
    'adr5': (check_adr5, 'ADR-5 §12: messages in loader code'),
    'adr6': (check_adr6, 'ADR-6 §12: saved keys, data fixer'),
    'adr7': (check_adr7, 'ADR-7 §8: model resolving'),
    'adr8': (check_adr8, 'ADR-8 §10: file writes, loader config'),
    'adr9': (check_adr9, 'ADR-9 §17: admission, path-type hooks'),
    'protocol': (None, 'ADR-5 §7: protocol version fingerprint'),
}
