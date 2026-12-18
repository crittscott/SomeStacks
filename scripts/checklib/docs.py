"""Reading the lists the checks need from the Markdown documents (principles DO-3).

Every list a check uses is read here from the table or line that holds it in
docs/architecture.md (or, for VO-5, docs/principles.md). Nothing here holds a copy
of a list. Where a cell is prose, the parser keeps what it could read and records
the cell's text in `Arch.notes`, which `check.py --tables` prints.
"""
import re
from pathlib import Path

TICK = re.compile(r'`([^`]+)`')


class DocError(Exception):
    pass


class Doc:
    def __init__(self, path):
        self.path = Path(path)
        self.name = self.path.name
        self.lines = self.path.read_text(encoding='utf-8').splitlines()

    def section(self, number):
        """(line number, text) pairs of the section headed by `number` ('3', '2.2'),
        up to the next heading of the same or a higher level."""
        pat = re.compile(r'^(#+)\s+' + re.escape(number) + r'\.?\s')
        for i, line in enumerate(self.lines):
            m = pat.match(line)
            if m:
                level = len(m.group(1))
                out = []
                for j in range(i + 1, len(self.lines)):
                    h = re.match(r'^(#+)\s', self.lines[j])
                    if h and len(h.group(1)) <= level:
                        break
                    out.append((j + 1, self.lines[j]))
                return out
        raise DocError(f'{self.name}: no section {number}')


def tables(section):
    """The Markdown tables of a section: a list of {'header': [...], 'rows': [(line, [cells])]}."""
    result, current = [], None
    for lineno, text in section:
        s = text.strip()
        if s.startswith('|'):
            cells = [c.strip() for c in s.strip('|').split('|')]
            if current is None:
                current = {'header': cells, 'rows': []}
                result.append(current)
            elif all(re.fullmatch(r':?-+:?', c) for c in cells if c):
                continue
            else:
                current['rows'].append((lineno, cells))
        else:
            current = None
    return result


def table_with(section, first_header):
    for t in tables(section):
        if t['header'] and t['header'][0].lower() == first_header.lower():
            return t
    raise DocError(f'no table whose first column is "{first_header}"')


def ticks(text):
    return TICK.findall(text)


def unit_name(name):
    """`client/policy` and `pile` are written as in the architecture document."""
    return name.strip()


class Arch:
    """What the checks read from architecture.md and principles.md."""

    def __init__(self, docs_dir):
        docs_dir = Path(docs_dir)
        self.doc = Doc(docs_dir / 'architecture.md')
        self.principles = Doc(docs_dir / 'principles.md')
        self.notes = []          # (source, text) of what was read, for --tables
        self.unread = []         # (source, text) of cells read only in part
        self._read_layout()
        self._read_packages()
        self._read_shims()
        self._read_loaders()
        self._read_deps()
        self._read_static()
        self._read_calls()
        self._read_vo5()
        self._read_ds5()

    # -- helpers
    def where(self, line):
        return f'architecture.md:{line}'

    def note(self, line, text):
        self.notes.append((self.where(line) if isinstance(line, int) else line, text))

    def partial(self, line, text):
        src = self.where(line) if isinstance(line, int) else line
        self.unread.append((src, text))
        self.notes.append((src, 'NOT FULLY READ: ' + text))

    # -- §2.1
    def _read_layout(self):
        sec = self.doc.section('2.1')
        self.root = None
        for lineno, text in sec:
            if "root package" in text:
                for t in ticks(text):
                    if re.fullmatch(r'[a-z]\w*(\.[a-z]\w*)+', t):
                        self.root = t
                        self.note(lineno, f'root package: {t}')
        if not self.root:
            raise DocError('architecture.md §2.1: root package not found')
        self.loaders = []
        for lineno, cells in table_with(sec, 'Tree')['rows']:
            if cells[0].startswith('a loader (') and not self.loaders:
                self.loaders = ticks(cells[0])
                self.note(lineno, f'loaders: {", ".join(self.loaders)}')
        if not self.loaders:
            raise DocError('architecture.md §2.1: loader names not found')

    # -- §2.2, §2.3
    def _read_packages(self):
        self.packages = {}       # 'pile' or 'client/pile' -> dict
        self.ds5_reasons = []    # (line, names)
        self.message_classes = []
        for number in ('2.2', '2.3'):
            sec = self.doc.section(number)
            t = table_with(sec, 'Package')
            h = [c.lower() for c in t['header']]
            gi = next(i for i, c in enumerate(h) if c.startswith('governing'))
            pi = next(i for i, c in enumerate(h) if c.startswith('parts'))
            ui = next(i for i, c in enumerate(h) if c.startswith('public'))
            for lineno, cells in t['rows']:
                name = ticks(cells[0])[0]
                gov = ticks(cells[gi])
                governing = gov[0] if gov else None
                named, unnamed, every = self._public_cell(cells[ui])
                parts_cell = cells[pi]
                parts = [x for x in ticks(parts_cell) if re.fullmatch(r'[A-Z]\w*(\.\w+)*', x)]
                for m in re.finditer(r'`(\w+)`\s*\(a `Message`\)', parts_cell):
                    self.message_classes.append(m.group(1))
                self.packages[name] = {
                    'line': lineno, 'governing': governing, 'public': named,
                    'unnamed_public': unnamed, 'every_public': every,
                    'parts_cell': parts_cell, 'parts': parts, 'client': name.startswith('client/'),
                }
                self.note(lineno, f'package {name}: governing {governing}; public besides it: '
                          f'{"every class" if every else ", ".join(named) or "none"}'
                          + (f'; {len(unnamed)} not named: {"; ".join(unnamed)}' if unnamed else ''))
                if unnamed:
                    self.partial(lineno, f'package {name}, public cell names {len(unnamed)} class(es) only in prose: '
                                 + '; '.join(unnamed))
            for lineno, text in sec:
                if 'DS-5 reason' in text:
                    names = ticks(text.split('DS-5 reason')[0])
                    self.ds5_reasons.append((lineno, names))
                    self.note(lineno, f'DS-5 reason given for: {", ".join(names)}')
        self.message_classes = sorted(set(self.message_classes))
        self.note('architecture.md §2.2', f'message classes (marked "a `Message`"): {", ".join(self.message_classes)}')
        self.core_packages = [p for p in self.packages if not p.startswith('client/')]
        self.client_packages = [p for p in self.packages if p.startswith('client/')]

    def _public_cell(self, cell):
        text = cell.replace('**', '')
        if text.strip().lower() == 'none':
            return [], [], False
        if 'every class' in text:
            return [], [], True
        named, unnamed = [], []
        text = re.sub(r'\([^)]*\)', '', text)
        for clause in re.split(r';|,| and ', text):
            clause = clause.strip()
            if not clause:
                continue
            names = [n for n in ticks(clause) if re.fullmatch(r'[A-Z]\w*', n)]
            if names:
                named.extend(names)
            else:
                c = re.sub(r'\([^)]*\)', '', clause).strip()
                if c and c.lower() != 'none':
                    unnamed.append(c)
        return named, unnamed, False

    # -- §2.4
    def _read_shims(self):
        sec = self.doc.section('2.4')
        ts = tables(sec)
        self.shims = []
        self.client_shims = []
        self.shim_cells = {}     # shim -> text of its row (holds, source)
        for t in ts:
            if t['header'][0] != 'Shim':
                continue
            # The first table (with a Description column) holds the non-client shims; the table
            # under "**Client shims** (client roots only ...)" holds the client shims.
            start = t['rows'][0][0] if t['rows'] else 0
            heading = [text for n, text in sec if n < start and text.strip().startswith('**')]
            client = bool(heading) and 'client' in heading[-1].lower()
            for lineno, cells in t['rows']:
                name = ticks(cells[0])[0]
                (self.client_shims if client else self.shims).append(name)
                self.shim_cells[name] = ' | '.join(cells[1:])
        self.note('architecture.md §2.4', f'non-client shims: {", ".join(self.shims)}')
        self.note('architecture.md §2.4', f'client shims: {", ".join(self.client_shims)}')
        # chains: "- Block: `Block` → `blockconstruction` → ..."
        self.shim_extends = {}   # shim -> shim it extends
        self.chains = []
        for lineno, text in sec:
            m = re.match(r'\s*-\s*(Block|Block entity):\s*(.*)', text)
            if m and '→' in m.group(2):
                chain = [ticks(p)[0] for p in m.group(2).split('→') if ticks(p)]
                self.chains.append((m.group(1), chain))
                for prev, cur in zip(chain, chain[1:]):
                    if cur in self.shims and prev in self.shims:
                        self.shim_extends.setdefault(cur, set()).add(prev)
                self.note(lineno, f'{m.group(1)} chain: {" -> ".join(chain)}')

    # -- §2.5
    def _read_loaders(self):
        sec = self.doc.section('2.5')
        t = table_with(sec, 'Concept')
        self.loader_concepts = []
        for lineno, cells in t['rows']:
            self.loader_concepts.extend(ticks(cells[0]))
        self.note('architecture.md §2.5', f'loader tree concepts: {", ".join(self.loader_concepts)}')
        t = table_with(sec, 'Loader')
        self.loader_shims = []
        for lineno, cells in t['rows']:
            names = ticks(cells[1])
            self.loader_shims.append((cells[0], names, cells[1]))
            if not names or re.search(r'\beach\b', cells[1]):
                self.partial(lineno, f'loader shim cell is prose: "{cells[1]}" (read as: any loader concept)')

    # -- §3
    def _read_deps(self):
        sec = self.doc.section('3')
        t = table_with(sec, 'Package')
        self.allowed = {}             # package -> set of packages
        self.everyone_may_use = set()
        self.core_shims_for_all = False
        self.client_shims_for_client = False
        self.shim_uses = {}           # shim -> extra shims
        self.libraries = []           # (name, allowed packages, line)
        self.claim_mods = []          # names
        self.claim_mod_rule_line = None
        self.loader_rule = None
        self.users = []               # (target, packages, kinds, classes, line, text)
        self.user_prose = {}          # (target, package) -> the prose that limits that package's use
        self.only_calls = []          # (caller class, [names], line)
        self.core_declaring_line = None
        all_core = self.core_packages
        for lineno, cells in t['rows']:
            first, rest = cells[0], cells[1]
            names = ticks(first)
            low = first.lower()
            if names and not low.startswith('users of') and not low.startswith('a claim') and all(
                    n in self.packages for n in names):
                if rest.strip() in ('—', '-', ''):
                    allowed = set()
                elif 'and what it may use' in rest:
                    base = ticks(rest)[0]
                    allowed = {base} | self.allowed.get(base, set())
                elif rest.startswith('every core package except'):
                    allowed = set(all_core) - set(ticks(rest))
                else:
                    allowed = set(ticks(rest))
                for n in names:
                    self.allowed[n] = set(allowed) - {n}
                    self.note(lineno, f'{n} may use: {", ".join(sorted(self.allowed[n])) or "nothing"}')
            elif low.startswith('every package'):
                self.everyone_may_use = set(ticks(rest))
                self.core_shims_for_all = 'any core shim' in rest
                self.client_shims_for_client = 'client shims' in rest
                self.note(lineno, f'every package may use: {", ".join(self.everyone_may_use)}; any core shim: '
                          f'{self.core_shims_for_all}; client packages also client shims: {self.client_shims_for_client}')
                self.partial(lineno, f'"every package" row read as: scope for every package (but see ADR-1 §6: '
                             f'a shim never imports the core, which the shim rule applies); "{rest}"')
            elif low.startswith('a shim'):
                for clause in rest.split(';'):
                    if 'shim it extends' in clause:
                        continue
                    m = re.match(r'(.*?)\b(?:also\s+)?uses?\b(.*)', clause)
                    if m:
                        for src in ticks(m.group(1)):
                            self.shim_uses.setdefault(src, set()).update(ticks(m.group(2)))
                self.note(lineno, 'a shim may use the shim it extends (chains of §2.4) and: ' +
                          '; '.join(f'{k} -> {", ".join(sorted(v))}' for k, v in sorted(self.shim_uses.items())))
            elif low.startswith('a claim mod'):
                inner = re.search(r'\(([^)]*)\)', first)
                self.claim_mods = [x.strip() for x in inner.group(1).split(',')] if inner else []
                self.claim_mod_rule_line = lineno
                self.note(lineno, f'claim mods whose API only their own loader shim may use: {", ".join(self.claim_mods)}')
            elif low.startswith('loader code'):
                self.loader_rule = (lineno, rest)
                self.note(lineno, f'loader code and loader shims may use: {rest} (read as: every core package, '
                          'core client packages from client roots, every core shim, and their own loader tree)')
            elif low.startswith('users of'):
                target = names[0]
                sentences = re.split(r'(?<=\.)\s+(?=Only )', rest)
                first_s = sentences[0]
                pk = [n for n in ticks(first_s) if n in self.packages]
                cl = [n for n in ticks(first_s) if re.fullmatch(r'[A-Z]\w*', n)]
                kinds = [k for k in ('loader code', 'client code') if k in first_s]
                self.users.append((target, pk, kinds, cl, lineno, rest))
                # prose attached to one package's clause, e.g. "and `command`, only to empty ..."
                self.user_prose = getattr(self, 'user_prose', {})
                for clause in first_s.split(';'):
                    prose = re.sub(r'`[^`]*`|\band\b|[,.]', ' ', clause).strip()
                    for n in ticks(clause):
                        if prose and n in self.packages:
                            self.user_prose[(target, n)] = ' '.join(prose.split())
                self.note(lineno, f'users of {target}: packages {pk}, classes {cl}, kinds {kinds}')
                leftover = re.sub(r'`[^`]*`', '', first_s)
                leftover = re.sub(r'loader code|client code|\band\b|\bonly\b|[,;.]', ' ', leftover).strip()
                if leftover:
                    self.partial(lineno, f'users of {target}: prose not read: "{leftover}"')
                for s in sentences[1:]:
                    m = re.match(r'Only `(\w+)` calls (.*)', s)
                    if m:
                        self.only_calls.append((m.group(1), ticks(m.group(2)), lineno))
                        self.note(lineno, f'only {m.group(1)} calls: {", ".join(ticks(m.group(2)))}')
            elif low.startswith('declaring a core package'):
                self.core_declaring_line = lineno
                self.note(lineno, 'declaring a core package: the core only')
            elif re.match(r'[\w-]+', first) and ('only' in rest):
                lib = re.match(r'([\w-]+)', first).group(1)
                self.libraries.append((lib, ticks(rest), lineno))
                self.note(lineno, f'library {lib}: only {", ".join(ticks(rest))}')
            else:
                self.partial(lineno, f'row not read: {first} | {rest}')
        # the cycle-check order
        self.order = []
        for lineno, text in sec:
            if 'Cycle check' in text:
                body = text.split('In the order', 1)[1].split(', every allowed import')[0]
                self.order = [ticks(g) for g in body.split('→')]
                self.order_line = lineno
                self.note(lineno, 'cycle-check order: ' + ' -> '.join('/'.join(g) for g in self.order))

    # -- §6
    def _read_static(self):
        sec = self.doc.section('6')
        t = table_with(sec, 'Field')
        h = [c.lower() for c in t['header']]
        di = h.index('declared in')
        self.static_fields = []   # (description, location, line)
        for lineno, cells in t['rows']:
            loc = ticks(cells[di])
            self.static_fields.append((cells[0], loc[0] if loc else None, lineno))
            self.note(lineno, f'static field "{cells[0]}" declared in {loc[0] if loc else "?"}')
        t = table_with(sec, 'Scope')
        self.server_objects = set()
        for lineno, cells in t['rows']:
            if cells[0] in ('server', 'level', 'connection'):
                self.server_objects.update(n for n in ticks(cells[-1]) if re.fullmatch(r'[A-Z]\w*', n))
        self.note('architecture.md §6', f'server objects (scopes server, level, connection, "Found from"): '
                  f'{", ".join(sorted(self.server_objects))}')

    # -- §9
    def _read_calls(self):
        sec = self.doc.section('9.1')
        t = table_with(sec, 'Call')
        self.call_rows = []    # dict(line, names, fields, overrides, allowed_text, packages, classes, mapped, none)
        for lineno, cells in t['rows']:
            call, allowed = cells[0], cells[2]
            methods, fields = [], []
            for tok in ticks(call):
                tok = tok.split('(')[0]
                last = tok.split('.')[-1]
                if re.fullmatch(r'[A-Z][A-Z0-9_]+', last):
                    fields.append(last)
                elif re.fullmatch(r'[a-z]\w*', last):
                    methods.append(last)
            if allowed.strip().lower() == 'the same' and self.call_rows:
                allowed = self.call_rows[-1]['allowed_text']
            overrides = 'overridden' in allowed
            row = {'line': lineno, 'methods': methods, 'fields': fields, 'overrides': overrides,
                   'allowed_text': allowed, 'none': allowed.strip().lower() == 'none'}
            row['packages'], row['mapped'] = self._map_callers(allowed)
            self.call_rows.append(row)
            self.note(lineno, f'calls {", ".join(methods + fields)}: allowed in '
                      f'{", ".join(sorted(row["packages"])) if not row["none"] else "nowhere"}'
                      + ('' if row['mapped'] else ' (some callers are prose; call sites are listed for review)'))
            if not row['mapped'] and not row['none']:
                self.partial(lineno, f'allowed callers of {", ".join(methods + fields)} are partly prose: "{allowed}"')
        sec = self.doc.section('9.4')
        t = table_with(sec, 'Event')
        self.events = []       # (event, loader text, pattern, line)
        for lineno, cells in t['rows']:
            event, loaders, call = cells[0], cells[1], cells[2]
            tok = ticks(call)[0] if ticks(call) else ''
            head = tok.split('(')[0]
            if '.invoker()' in tok:
                pattern = re.escape(tok.split('(')[0].replace('.invoker', '')) + r'\s*\.\s*invoker\s*\('
            elif re.fullmatch(r'[\w.]*\.[A-Z][A-Z0-9_]+', head):
                pattern = re.escape(head) + r'\s*\.\s*invoker\s*\('
            elif '(' in tok:
                pattern = r'\b' + re.escape(head.split('.')[-1]) + r'\s*\('
            else:
                pattern = r'\bnew\s+' + re.escape(head) + r'\s*\('
            extra = [t2 for t2 in ticks(call)[1:] if re.fullmatch(r'[A-Z]\w*', t2)]
            for e in extra:
                pattern += r'|\bnew\s+' + re.escape(e) + r'\s*\('
            self.events.append((event, loaders, pattern, lineno))
            self.note(lineno, f'event "{event}" ({loaders}) sent where the code matches /{pattern}/')

    def _map_callers(self, allowed):
        """Packages named by the allowed-callers cell. A clause is mapped when it names a
        package or class in backticks, says "publish step" (the part of `pile`, §2.2), or cites
        an ADR section that exactly one package's parts cell also cites."""
        pk, mapped = set(), True
        if allowed.strip().lower() == 'none':
            return pk, True
        for clause in allowed.split(';'):
            got = set()
            for n in ticks(clause):
                if n in self.packages:
                    got.add(n)
                elif n in self.shims or n in self.client_shims:
                    got.add('shim:' + n)
                else:
                    for p, d in self.packages.items():
                        if n == d['governing'] or n in d['public'] or n in d['parts']:
                            got.add(p)
            for p, d in self.packages.items():
                if 'publish step' in clause and 'publish step' in d['parts_cell']:
                    got.add(p)
            for cite in re.findall(r'ADR-\d+ §[\d.]+', clause):
                owners = [p for p, d in self.packages.items() if cite in d['parts_cell']]
                if len(owners) == 1:
                    got.add(owners[0])
            if 'shim' in clause:
                for s in re.findall(r'shim `(\w+)`', clause):
                    got.add('shim:' + s)
            if not got:
                mapped = False
            pk |= got
        return pk, mapped

    # -- principles VO-5
    def _read_vo5(self):
        self.vo5_allowed, self.vo5_out = [], []
        for i, text in enumerate(self.principles.lines, 1):
            if text.lstrip().startswith('- **VO-5'):
                inner = re.search(r'\(([^)]*)\)', text)
                self.vo5_allowed = ticks(inner.group(1)) if inner else []
                after = text[inner.end():] if inner else text
                self.vo5_out = ticks(after)
                self.notes.append((f'principles.md:{i}', f'VO-5 allowed: {", ".join(self.vo5_allowed)}; '
                                   f'named as out: {", ".join(self.vo5_out)}'))
        if not self.vo5_out:
            raise DocError('principles.md: VO-5 line not found')

    def _read_ds5(self):
        self.ds5_lines = self.ds5_classes = None
        lines = self.principles.lines
        for i, text in enumerate(lines):
            if text.lstrip().startswith('- **DS-5'):
                block = ' '.join(lines[i:i + 4])
                m1 = re.search(r'over \*\*(\d+)\*\* lines', block)
                m2 = re.search(r'more than \*\*(\d+)\*\* classes', block)
                if m1 and m2:
                    self.ds5_lines, self.ds5_classes = int(m1.group(1)), int(m2.group(1))
                    self.notes.append((f'principles.md:{i + 1}', f'DS-5 triggers: a class over {self.ds5_lines} '
                                       f'lines, a package with more than {self.ds5_classes} classes'))
        if self.ds5_lines is None:
            raise DocError('principles.md: DS-5 numbers not found')

    def shims_whose_row_mentions(self, phrase):
        return [n for n, cell in self.shim_cells.items() if phrase in cell]

    def part_described_as(self, phrase):
        """The class named in backticks just before `(phrase` in a parts cell, e.g. `SafeFile` (writes and renames ...)."""
        for p, d in self.packages.items():
            m = re.search(r'`(\w+)`\s*\(' + re.escape(phrase), d['parts_cell'])
            if m:
                return m.group(1), p
        return None, None

    # -- lookups
    def package_of_class(self, cls):
        for p, d in self.packages.items():
            if cls == d['governing'] or cls in d['public'] or cls in d['parts']:
                return p
        return None
