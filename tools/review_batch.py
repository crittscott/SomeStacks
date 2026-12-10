"""Helpers for /fix-review, which fixes a batch of periodic-review findings in one change.

Subcommands (run from the checkout; every path is an argument):

  lanes TRIAGE OUTDIR [--hold FILE ...] [--lanes N]
      Read the triage table, group findings that share any file, and pack the groups into
      N lanes (default 2) whose file sets do not overlap. A group larger than an even share
      is split so the two halves share as few files as possible; each shared ("cut") file is
      owned by one lane, and the other lane reports its edits there instead of making them.
      Held files link no findings and belong to no lane: the coordinator edits them last.
      Writes OUTDIR/partition.md and OUTDIR/partition.json.

  slice PATCH PARTITION OUTDIR [--assign LANE=PATH ...] [--prefix NAME]
      Split a runner patch (change.patch or since-review.patch) into one patch per lane,
      plus held.patch and unassigned.patch. Unchanged context lines that are only comments
      are dropped, so a slice is for reading, not applying. --assign gives a lane a file the
      partition did not list, such as one the lane created or renamed.

  findings RUNDIR
      Summarize the run's *-finding-new.json files by tool, rule and file, one line per
      group, so assessment rules can be written without reading the full JSON.

  assess RUNDIR RULES
      Fill RUNDIR/assessment-decisions.json from a rules file. Writes nothing and exits 1
      when any decision matches no rule.

Triage table: a Markdown table with columns id | verdict | files | fix. The verdict starts
with confirmed, rejected or needs-owner; files are separated by semicolons.

Rules file: a JSON list, first match wins. Each rule has "match" (any of "tool", "rule",
"task", "message" as substrings, and "file" as an fnmatch pattern tried on each finding
location's path and file name), "disposition" (retain, false-positive or already-reported),
"reason", and for already-reported a "reference".
"""
from __future__ import annotations

import argparse
import fnmatch
import json
import math
import random
import re
import sys
from collections import Counter
from pathlib import Path

VERDICTS = ('confirmed', 'rejected', 'needs-owner')
DISPOSITIONS = ('retain', 'false-positive', 'already-reported')


def read_triage(path: Path) -> list[dict]:
    rows = []
    for line in path.read_text(encoding='utf-8').splitlines():
        if not line.strip().startswith('|'):
            continue
        cells = [c.strip() for c in line.strip().strip('|').split('|')]
        if len(cells) < 4 or cells[0].lower() in ('id', '') or set(cells[0]) <= set('-: '):
            continue
        verdict = cells[1].lower()
        kind = next((v for v in VERDICTS if verdict.startswith(v)), None)
        if kind is None:
            raise SystemExit(f'{cells[0]}: verdict must start with one of {", ".join(VERDICTS)}: {cells[1]}')
        files = [f.strip().strip('`').replace('\\', '/') for f in cells[2].split(';') if f.strip()]
        rows.append({'id': cells[0], 'verdict': kind, 'files': files, 'fix': ' | '.join(cells[3:])})
    ids = Counter(r['id'] for r in rows)
    dupes = [i for i, n in ids.items() if n > 1]
    if dupes:
        raise SystemExit('duplicate ids in triage: ' + ', '.join(dupes))
    return rows


def components(rows: list[dict], held: set[str]) -> list[list[dict]]:
    parent: dict[str, str] = {}

    def find(x: str) -> str:
        parent.setdefault(x, x)
        while parent[x] != x:
            parent[x] = parent[parent[x]]
            x = parent[x]
        return x

    for r in rows:
        find('F:' + r['id'])
        for f in r['files']:
            if f not in held:
                parent[find('F:' + r['id'])] = find('P:' + f)
    groups: dict[str, list[dict]] = {}
    for r in rows:
        groups.setdefault(find('F:' + r['id']), []).append(r)
    return sorted(groups.values(), key=lambda g: (-len(g), g[0]['id']))


def lane_files(rows: list[dict], held: set[str]) -> set[str]:
    return {f for r in rows for f in r['files'] if f not in held}


def bisect(group: list[dict], held: set[str]) -> tuple[list[dict], list[dict]]:
    """Split a group in two near-equal halves sharing as few files as possible (seeded, repeatable)."""
    ids = [r['id'] for r in group]
    files = {r['id']: set(r['files']) - held for r in group}
    half = len(ids) / 2
    slack = max(1, len(ids) // 8)

    def cut(a: set[str]) -> int:
        fa = set().union(*(files[i] for i in a))
        fb = set().union(*(files[i] for i in ids if i not in a))
        return len(fa & fb)

    rng = random.Random(1)
    best: tuple[int, set[str]] | None = None
    for _ in range(200):
        a = set(rng.sample(ids, len(ids) // 2))
        improved = True
        while improved:
            improved = False
            for i in ids:
                b = a ^ {i}
                if b and len(b) < len(ids) and abs(len(b) - half) <= slack and cut(b) < cut(a):
                    a, improved = b, True
        score = cut(a)
        if best is None or score < best[0] or (score == best[0] and sorted(a) < sorted(best[1])):
            best = (score, a)
    a = best[1]
    return [r for r in group if r['id'] in a], [r for r in group if r['id'] not in a]


def plan_lanes(rows: list[dict], held: set[str], count: int) -> list[dict]:
    work = [r for r in rows if r['verdict'] == 'confirmed']
    lanes = [{'name': chr(ord('A') + i), 'rows': [], 'owns_cut': set(), 'reports': {}} for i in range(count)]
    if not work:
        return lanes
    share = math.ceil(len(work) / count)
    pieces: list[list[dict]] = []
    pairs: list[tuple[list[dict], list[dict]]] = []
    for group in components(work, held):
        if count > 1 and len(group) > share and len(group) > 1:
            pairs.append(bisect(group, held))
        else:
            pieces.append(group)
    # Each split group's halves go to the two lightest lanes; the first half owns the cut files.
    for first, second in pairs:
        order = sorted(lanes, key=lambda l: (len(l['rows']), l['name']))
        a, b = order[0], order[1]
        a['rows'] += first
        b['rows'] += second
        shared = lane_files(first, held) & lane_files(second, held)
        a['owns_cut'] |= shared
        for r in second:
            hits = sorted(set(r['files']) & shared)
            if hits:
                b['reports'][r['id']] = hits
    for group in pieces:
        min(lanes, key=lambda l: (len(l['rows']), l['name']))['rows'] += group
    return lanes


def write_partition(lanes: list[dict], rows: list[dict], held: set[str], outdir: Path) -> None:
    outdir.mkdir(parents=True, exist_ok=True)
    rejected = [r['id'] for r in rows if r['verdict'] == 'rejected']
    data = {'held': sorted(held), 'rejected': rejected, 'lanes': []}
    lines = ['# Partition', '']
    confirmed = sum(r['verdict'] == 'confirmed' for r in rows)
    lines.append(f'{confirmed} confirmed, {len(rejected)} rejected' + (f' ({", ".join(rejected)})' if rejected else '') + '.')
    lines += ['', 'Held for the coordinator (edited last, from lane reports): ' + (', '.join(sorted(held)) or 'none') + '.', '']
    for lane in lanes:
        if not lane['rows']:
            continue
        reported = {f for fs in lane['reports'].values() for f in fs}
        files = sorted(lane_files(lane['rows'], held) - reported)
        ids = [r['id'] for r in lane['rows']]
        data['lanes'].append({'name': lane['name'], 'findings': ids, 'files': files,
                              'ownsCut': sorted(lane['owns_cut']), 'reports': lane['reports']})
        lines += [f'## Lane {lane["name"]}: {len(ids)} findings, {len(files)} files', '',
                  'Findings: ' + ', '.join(ids), '', 'Files: ' + '; '.join(files), '']
        if lane['owns_cut']:
            lines += ['Owns files another lane also needs: ' + '; '.join(sorted(lane['owns_cut'])), '']
        for fid, fs in lane['reports'].items():
            lines += [f'Reports (does not make) its {fid} edits to: ' + '; '.join(fs), '']
    (outdir/'partition.md').write_text('\n'.join(lines), encoding='utf-8')
    (outdir/'partition.json').write_text(json.dumps(data, indent=2) + '\n', encoding='utf-8')


def cmd_lanes(args) -> int:
    rows = read_triage(Path(args.triage))
    held = {h.replace('\\', '/') for h in args.hold}
    pending = [r['id'] for r in rows if r['verdict'] == 'needs-owner']
    if pending:
        print('Resolve these with the owner and update their verdicts first: ' + ', '.join(pending))
        return 1
    lanes = plan_lanes(rows, held, args.lanes)
    write_partition(lanes, rows, held, Path(args.outdir))
    for lane in lanes:
        if lane['rows']:
            print(f'Lane {lane["name"]}: {len(lane["rows"])} findings' + (f', reports to cut files for {len(lane["reports"])}' if lane['reports'] else ''))
    print('Wrote', Path(args.outdir)/'partition.md')
    return 0


COMMENT_CONTEXT = re.compile(r'^ \s*(//|/\*|\*)')


def patch_sections(text: str) -> list[tuple[str, str]]:
    out = []
    for section in re.split(r'(?m)^(?=--- )', text):
        if not section.startswith('--- '):
            continue
        head = section.split('\n', 2)
        before = head[0][4:].strip()
        after = head[1][4:].strip() if len(head) > 1 and head[1].startswith('+++ ') else before
        side = after if after != '/dev/null' else before
        path = side.split('/', 1)[1] if side.startswith(('before/', 'after/', 'a/', 'b/')) else side
        out.append((path, section))
    return out


def cmd_slice(args) -> int:
    part = json.loads(Path(args.partition).read_text(encoding='utf-8'))
    owner: dict[str, str] = {}
    for lane in part['lanes']:
        for f in lane['files']:
            owner[f] = lane['name']
    for item in args.assign:
        name, _, path = item.partition('=')
        owner[path.replace('\\', '/')] = name
    held = set(part['held'])
    buckets: dict[str, list[str]] = {lane['name']: [] for lane in part['lanes']}
    buckets.update(held=[], unassigned=[])
    unassigned = []
    for path, section in patch_sections(Path(args.patch).read_text(encoding='utf-8', errors='replace')):
        body = '\n'.join(l for l in section.split('\n') if not COMMENT_CONTEXT.match(l))
        if path in owner:
            buckets[owner[path]].append(body)
        elif path in held:
            buckets['held'].append(body)
        else:
            buckets['unassigned'].append(body)
            unassigned.append(path)
    outdir = Path(args.outdir)
    outdir.mkdir(parents=True, exist_ok=True)
    for name, parts in buckets.items():
        target = outdir/f'{args.prefix}{name}.patch'
        target.write_text('\n'.join(parts), encoding='utf-8', newline='\n')
        print(f'{target.name}: {len(parts)} files, {sum(map(len, parts))} chars')
    if unassigned:
        print('Unassigned (give each a lane with --assign LANE=PATH): ' + '; '.join(unassigned))
    return 0


def load_findings(rundir: Path) -> dict[str, dict]:
    items = {}
    for f in sorted(rundir.glob('*-finding-new.json')):
        for item in json.loads(f.read_text(encoding='utf-8')):
            items[item['id']] = item
    return items


def paths_of(item: dict) -> list[str]:
    paths = [loc.get('file') for loc in item.get('locations') or [] if loc.get('file')]
    if not paths and item.get('file'):
        paths = [item['file']]
    return [p.replace('\\', '/') for p in paths]


def cmd_findings(args) -> int:
    rundir = Path(args.rundir)
    items = load_findings(rundir)
    decisions_path = rundir/'assessment-decisions.json'
    wanted = None
    if decisions_path.is_file():
        wanted = {d['findingId'] for d in json.loads(decisions_path.read_text(encoding='utf-8'))['decisions']}
    groups = Counter()
    for item in items.values():
        if wanted is not None and item['id'] not in wanted:
            continue
        names = ', '.join(sorted({p.rsplit('/', 1)[-1] for p in paths_of(item)}))
        groups[(item.get('tool'), item.get('rule'), item.get('task'), names)] += 1
    for (tool, rule, task, names), n in sorted(groups.items(), key=lambda kv: (str(kv[0][0]), str(kv[0][1]), kv[0][3])):
        print(f'{n} | {tool} | {rule} | {task} | {names}')
    print(f'{sum(groups.values())} findings in {len(groups)} groups')
    return 0


def matches(rule: dict, item: dict) -> bool:
    m = rule.get('match', {})
    for key in ('tool', 'rule', 'task', 'message'):
        if key in m and m[key] not in str(item.get(key) or ''):
            return False
    if 'file' in m:
        pattern = m['file']
        if not any(fnmatch.fnmatch(p, pattern) or fnmatch.fnmatch(p.rsplit('/', 1)[-1], pattern) for p in paths_of(item)):
            return False
    return True


def cmd_assess(args) -> int:
    rundir = Path(args.rundir)
    rules = json.loads(Path(args.rules).read_text(encoding='utf-8'))
    for i, rule in enumerate(rules):
        if rule.get('disposition') not in DISPOSITIONS or not str(rule.get('reason', '')).strip():
            raise SystemExit(f'rule {i}: needs a disposition ({", ".join(DISPOSITIONS)}) and a reason')
        if rule['disposition'] == 'already-reported' and not str(rule.get('reference', '')).strip():
            raise SystemExit(f'rule {i}: already-reported needs a reference')
    items = load_findings(rundir)
    path = rundir/'assessment-decisions.json'
    doc = json.loads(path.read_text(encoding='utf-8'))
    unmatched, used = [], Counter()
    for d in doc['decisions']:
        item = items.get(d['findingId'])
        rule_index = next((i for i, r in enumerate(rules) if item and matches(r, item)), None)
        if rule_index is None:
            unmatched.append(d['findingId'] if not item else f"{item['id']} {item.get('tool')} {item.get('rule')} {', '.join(paths_of(item))}")
            continue
        rule = rules[rule_index]
        used[rule_index] += 1
        d['disposition'] = rule['disposition']
        d['reason'] = rule['reason']
        if 'reference' in rule:
            d['reference'] = rule['reference']
    if unmatched:
        print('No rule matches these findings; nothing written:')
        print('\n'.join(unmatched))
        return 1
    path.write_text(json.dumps(doc, indent=2) + '\n', encoding='utf-8', newline='\n')
    for i, rule in enumerate(rules):
        print(f'rule {i}: {used[i]} decisions' + ('  (unused)' if not used[i] else ''))
    print(f'filled {len(doc["decisions"])} decisions')
    return 0


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description=__doc__.split('\n', 1)[0])
    sub = parser.add_subparsers(dest='command', required=True)
    p = sub.add_parser('lanes')
    p.add_argument('triage')
    p.add_argument('outdir')
    p.add_argument('--hold', nargs='*', default=[])
    p.add_argument('--lanes', type=int, default=2)
    p.set_defaults(func=cmd_lanes)
    p = sub.add_parser('slice')
    p.add_argument('patch')
    p.add_argument('partition')
    p.add_argument('outdir')
    p.add_argument('--assign', action='append', default=[])
    p.add_argument('--prefix', default='review-')
    p.set_defaults(func=cmd_slice)
    p = sub.add_parser('findings')
    p.add_argument('rundir')
    p.set_defaults(func=cmd_findings)
    p = sub.add_parser('assess')
    p.add_argument('rundir')
    p.add_argument('rules')
    p.set_defaults(func=cmd_assess)
    args = parser.parse_args(argv)
    if getattr(args, 'lanes', 1) < 1:
        parser.error('--lanes must be at least 1')
    return args.func(args)


if __name__ == '__main__':
    sys.exit(main())
