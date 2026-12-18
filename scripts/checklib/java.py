"""A simple reader of Java source text. No compiler; what it can't see is listed in README.md.

It removes comments, blanks the contents of string and character literals, and then reads:
the package line, imports, type declarations (with modifiers and nesting depth), fields,
methods (with parameters and body span), and literals. Members are found by brace depth:
a statement directly inside a class body is a member.
"""
import bisect
import re
from dataclasses import dataclass, field

MODIFIERS = {'public', 'protected', 'private', 'static', 'final', 'abstract', 'native', 'synchronized',
             'transient', 'volatile', 'strictfp', 'default', 'sealed', 'non-sealed'}
KEYWORDS = {'if', 'for', 'while', 'switch', 'catch', 'synchronized', 'return', 'new', 'throw', 'else',
            'try', 'do', 'case', 'assert', 'super', 'this', 'yield'}
ANNOTATION = re.compile(r'@\s*(?!interface\b)[\w.]+(\s*\((?:[^()]|\([^()]*\))*\))?')
TYPE_HEADER = re.compile(r'(?<![\w.@])(class|interface|enum|record)\s+([A-Za-z_]\w*)')


@dataclass
class TypeDecl:
    name: str
    kind: str
    modifiers: set
    line: int
    top: bool
    header: str          # the declaration text up to its '{', annotations removed


@dataclass
class Field:
    name: str
    type: str
    modifiers: set
    init: str
    line: int
    owner: str
    owner_kind: str


@dataclass
class Method:
    name: str
    returns: str          # '' for constructors
    modifiers: set
    params: list          # [(type, name)]
    line: int
    owner: str
    annotations: str
    body: tuple = None    # (start, end) offsets in masked text, or None
    name_offset: int = 0


@dataclass
class JavaFile:
    path: object
    rel: str
    text: str
    code: str = ''        # comments removed, literals kept
    masked: str = ''      # comments removed, literal contents blanked
    package: str = None
    package_line: int = 0
    imports: list = field(default_factory=list)     # (line, name, static)
    types: list = field(default_factory=list)
    fields: list = field(default_factory=list)
    methods: list = field(default_factory=list)
    literals: list = field(default_factory=list)    # (line, value)
    # set by the tree scan
    area: str = ''
    client: bool = False
    loader: str = None
    concept: str = None
    variant: str = None
    root_dir: str = None   # the source root, relative to the tree
    unit: tuple = None     # unit of the declared package (see tree.unit_of_package)

    def line_of(self, offset):
        return bisect.bisect_right(self._starts, offset)

    def lines_matching(self, pattern, text=None):
        """(line, match) for each match of a regex in the masked text (or the given text)."""
        src = self.masked if text is None else text
        return [(self.line_of(m.start()), m) for m in re.finditer(pattern, src)]

    @property
    def classname(self):
        tops = [t for t in self.types if t.top]
        return tops[0].name if tops else self.rel.rsplit('/', 1)[-1][:-5]


def strip(text):
    """Return (code, masked, literals): comments replaced by spaces (newlines kept);
    in `masked` the contents of string, text-block and char literals are spaces too."""
    code, masked, literals = [], [], []
    i, n, line = 0, len(text), 1
    while i < n:
        c = text[i]
        nxt = text[i + 1] if i + 1 < n else ''
        if c == '/' and nxt == '/':
            j = text.find('\n', i)
            j = n if j < 0 else j
            pad = ' ' * (j - i)
            code.append(pad); masked.append(pad); i = j
        elif c == '/' and nxt == '*':
            j = text.find('*/', i + 2)
            j = n if j < 0 else j + 2
            pad = re.sub(r'[^\n]', ' ', text[i:j])
            code.append(pad); masked.append(pad); line += pad.count('\n'); i = j
        elif text.startswith('"""', i):
            j = text.find('"""', i + 3)
            j = n if j < 0 else j + 3
            lit = text[i:j]
            literals.append((line, lit[3:-3]))
            code.append(lit); masked.append('"""' + re.sub(r'[^\n]', ' ', lit[3:-3]) + '"""')
            line += lit.count('\n'); i = j
        elif c in '"\'':
            j = i + 1
            while j < n and text[j] != c and text[j] != '\n':
                j += 2 if text[j] == '\\' else 1
            j = min(j + 1, n)
            lit = text[i:j]
            if c == '"':
                literals.append((line, lit[1:-1]))
            code.append(lit); masked.append(c + ' ' * (len(lit) - 2) + c if len(lit) >= 2 else lit)
            i = j
        else:
            if c == '\n':
                line += 1
            code.append(c); masked.append(c); i += 1
    return ''.join(code), ''.join(masked), literals


def split_top(s, sep=','):
    """Split on `sep` outside <>, () and []."""
    out, depth, cur = [], 0, []
    for ch in s:
        if ch in '<([':
            depth += 1
        elif ch in '>)]':
            depth -= 1
        if ch == sep and depth == 0:
            out.append(''.join(cur)); cur = []
        else:
            cur.append(ch)
    if ''.join(cur).strip():
        out.append(''.join(cur))
    return out


def normalise(s):
    s = ANNOTATION.sub(' ', s)
    s = ' '.join(s.split())
    s = re.sub(r'\s*([<>,\[\]])\s*', r'\1', s)
    s = re.sub(r'\s*\.\.\.\s*', '... ', s)
    s = re.sub(r'>(?=[\w])', '> ', s)
    s = re.sub(r'\](?=[\w])', '] ', s)
    s = re.sub(r'\b(' + '|'.join(sorted(MODIFIERS)) + r')<', r'\1 <', s)
    return s.strip()


def parse(path, rel):
    text = path.read_text(encoding='utf-8', errors='replace')
    jf = JavaFile(path=path, rel=rel, text=text)
    jf.code, jf.masked, jf.literals = strip(text)
    jf._starts = [0] + [m.end() for m in re.finditer('\n', jf.masked)]
    m = re.search(r'^\s*package\s+([\w.]+)\s*;', jf.masked, re.M)
    if m:
        jf.package = m.group(1)
        jf.package_line = jf.line_of(m.start(1))
    for m in re.finditer(r'^\s*import\s+(static\s+)?([\w.]+(?:\.\*)?)\s*;', jf.masked, re.M):
        jf.imports.append((jf.line_of(m.start(2)), m.group(2), bool(m.group(1))))
    _members(jf)
    return jf


def _members(jf):
    s = jf.masked
    header_braces = {}
    for m in TYPE_HEADER.finditer(s):
        b = s.find('{', m.end())
        if b >= 0:
            header_braces.setdefault(b, (m.group(1), m.group(2), m.start()))
    stack = []            # entries: ('class', name, kind) or ('block', method_index or None)
    seg_start = 0
    pending_method = None
    i, n = 0, len(s)
    while i < n:
        ch = s[i]
        if ch not in ';{}':
            i += 1
            continue
        in_class = bool(stack) and stack[-1][0] == 'class'
        chunk = s[seg_start:i]
        if ch == '{':
            if i in header_braces:
                kind, name, hstart = header_braces[i]
                head = normalise(s[seg_start:i])
                words = head.split(f'{kind} {name}')[0].split()
                mods = {w for w in words if w in MODIFIERS}
                if not stack:
                    top = True
                else:
                    top = False
                if kind == 'interface' and '@interface' in s[max(0, hstart - 1):hstart + 1]:
                    kind = 'annotation'
                jf.types.append(TypeDecl(name, kind, mods, jf.line_of(hstart), top, head))
                stack.append(('class', name, kind))
            elif in_class:
                idx = _member(jf, chunk, seg_start, '{', stack[-1])
                stack.append(('block', idx))
            else:
                stack.append(('block', None))
        elif ch == '}':
            if stack:
                top = stack.pop()
                if top[0] == 'block' and top[1] is not None:
                    jf.methods[top[1]].body = (jf.methods[top[1]].body[0], i)
        elif ch == ';' and in_class:
            _member(jf, chunk, seg_start, ';', stack[-1])
        seg_start = i + 1
        i += 1


def _member(jf, chunk, offset, end, owner):
    """Record a field or method from the text of one member; return the method's index if it has a body."""
    raw = chunk
    s = normalise(raw)
    if not s:
        return None
    first = offset + len(raw) - len(raw.lstrip())
    line = jf.line_of(first)
    owner_name, owner_kind = owner[1], owner[2]
    eq = _top_index(s, '=')
    par = s.find('(')
    annotations = ' '.join(m.group(0) for m in ANNOTATION.finditer(raw))
    if par >= 0 and (eq < 0 or par < eq):
        pre = s[:par].split()
        if not pre:
            return None
        name = pre[-1]
        rest = pre[:-1]
        mods = {w for w in rest if w in MODIFIERS}
        others = [w for w in rest if w not in MODIFIERS and not w.startswith('<')]
        if not re.fullmatch(r'[A-Za-z_]\w*', name) or name in KEYWORDS:
            return None
        if not others and name != owner_name:
            return None   # enum constant with arguments, or a call
        close = _close_paren(s, par)
        params = []
        for p in split_top(s[par + 1:close]):
            words = [w for w in p.replace('...', '[] ').split() if w != 'final']
            if len(words) >= 2:
                params.append((' '.join(words[:-1]), words[-1]))
        meth = Method(name, ' '.join(others), mods, params, line, owner_name, annotations)
        nm = re.search(r'\b' + re.escape(name) + r'\s*\(', raw)
        meth.name_offset = offset + (nm.start() if nm else 0)
        if end == '{':
            meth.body = (offset + len(raw), None)
        jf.methods.append(meth)
        return len(jf.methods) - 1 if end == '{' else None
    decl = s[:eq] if eq >= 0 else s
    init = s[eq + 1:] if eq >= 0 else ''
    if end == '{' and eq < 0:
        return None      # initializer block, compact constructor, or similar
    words = decl.split()
    if len(words) < 2:
        if owner_kind == 'enum':
            return None
        return None
    mods = {w for w in words if w in MODIFIERS}
    others = [w for w in words if w not in MODIFIERS]
    if len(others) < 2:
        return None
    names = others[-1].split(',')
    ftype = ' '.join(others[:-1])
    if owner_kind in ('interface', 'annotation'):
        mods |= {'static', 'final', 'public'}
    for nm in names:
        if re.fullmatch(r'[A-Za-z_]\w*', nm):
            jf.fields.append(Field(nm, ftype, mods, init, line, owner_name, owner_kind))
    return None


def _top_index(s, ch):
    depth = 0
    for i, c in enumerate(s):
        if c in '<([':
            depth += 1
        elif c in '>)]':
            depth -= 1
        elif c == ch and depth == 0:
            if ch == '=' and (s[i + 1:i + 2] == '=' or s[i - 1:i] in '!<>='):
                continue
            return i
    return -1


def _close_paren(s, start):
    depth = 0
    for i in range(start, len(s)):
        if s[i] == '(':
            depth += 1
        elif s[i] == ')':
            depth -= 1
            if depth == 0:
                return i
    return len(s)


# -- searches used by several checks

def calls(jf, name):
    """Lines where `name(` is called (not where a method of that name is declared)."""
    decl = {m.name_offset for m in jf.methods if m.name == name}
    out = []
    for m in re.finditer(r'(?<![\w$])' + re.escape(name) + r'\s*\(', jf.masked):
        if m.start() in decl:
            continue
        out.append(jf.line_of(m.start()))
    return out


def word_lines(jf, word):
    """Lines where `word` appears as a whole identifier, outside comments and literals."""
    return [jf.line_of(m.start()) for m in re.finditer(r'(?<![\w$])' + re.escape(word) + r'(?![\w$])', jf.masked)]


def qualified_names(jf):
    """(line, name) for each fully qualified name written in the code body (outside import lines)."""
    out = []
    for m in re.finditer(r'(?<![\w.$])([a-z]\w*(?:\.[a-z_]\w*)+\.[A-Z]\w*)', jf.masked):
        ln = jf.line_of(m.start())
        line_text = jf.masked[jf._starts[ln - 1]:jf._starts[ln] if ln < len(jf._starts) else None]
        if re.match(r'\s*(import|package)\b', line_text):
            continue
        out.append((ln, m.group(1)))
    return out


def declared_names(jf):
    """(line, name, what) for identifiers the file declares: types, methods, fields,
    parameters, local variables, catch and lambda parameters."""
    out = [(t.line, t.name, 'type') for t in jf.types]
    out += [(m.line, m.name, 'method') for m in jf.methods]
    out += [(f.line, f.name, 'field') for f in jf.fields]
    for m in jf.methods:
        out += [(m.line, p[1], 'parameter') for p in m.params]
    pat = (r'(?<![\w.$])(?:[A-Z][\w.]*(?:<[^;(){}=]*?>)?(?:\[\])*|int|long|short|byte|char|boolean|float|'
           r'double|var)\s+([a-z_]\w*)\s*(?=[=;:,)])')
    for ln, m in jf.lines_matching(pat):
        out.append((ln, m.group(1), 'variable'))
    for ln, m in jf.lines_matching(r'(?<![\w$])([a-z_]\w*)\s*->'):
        out.append((ln, m.group(1), 'lambda parameter'))
    for ln, m in jf.lines_matching(r'\(([\w\s,]*)\)\s*->'):
        for nm in m.group(1).split(','):
            if nm.strip():
                out.append((ln, nm.strip().split()[-1], 'lambda parameter'))
    seen, uniq = set(), []
    for item in out:
        if (item[0], item[1]) not in seen:
            seen.add((item[0], item[1]))
            uniq.append(item)
    return uniq


def body_text(jf, method):
    if not method.body or method.body[1] is None:
        return ''
    return jf.masked[method.body[0]:method.body[1]]
