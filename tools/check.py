"""Compare ./check's compiler, PMD and CPD results with the committed baseline and print only new findings.

A finding is identified without its line number, so edits elsewhere in a file do not make it new:
PMD and compiler findings by tool, rule, file and the text of the flagged line; a CPD group by the
files it spans. Counts matter: a second identical finding on an identical line is new.
Exit status: 0 when nothing new blocks, 1 when something does, 2 when the inputs are unusable.
"""
import argparse
import collections
import fnmatch
import json
from pathlib import Path
import re
import sys
import xml.etree.ElementTree as ET

COMPILER = re.compile(r'^(?P<path>(?:[A-Za-z]:)?[^:\n]*\.java):(?P<line>\d+): (?P<kind>warning|error): '
                      r'(?:\[(?P<code>[^\]]+)\] )?(?P<message>.*)$')


def local(tag):
    return tag.rsplit('}', 1)[-1]


def relative(path, root):
    try:
        return Path(path).resolve().relative_to(root).as_posix()
    except ValueError:
        return Path(path).as_posix()


def line_text(root, path, line):
    try:
        lines = (root/path).read_text(encoding='utf-8', errors='replace').splitlines()
        return ' '.join(lines[line - 1].split()) if 0 < line <= len(lines) else ''
    except OSError:
        return ''


def finding(tool, rule, path, line, message, blocking, root):
    key = [tool, rule, path, line_text(root, path, line)]
    return dict(key=key, where=f'{path}:{line}', rule=rule, message=message, blocking=blocking)


def read_pmd(reports, root):
    found = []
    for report in sorted(reports.glob('pmd-*.xml')):
        tree = ET.parse(report)
        for element in tree.iter():
            if local(element.tag) == 'error':
                raise ValueError(f'PMD could not analyze {element.get("filename")}: {element.get("msg")}')
            if local(element.tag) != 'file':
                continue
            path = relative(element.get('name'), root)
            for violation in element:
                if local(violation.tag) != 'violation':
                    continue
                line = int(violation.get('beginline'))
                blocking = int(violation.get('priority', '3')) <= 2
                message = ' '.join((violation.text or '').split())
                found.append(finding('pmd', violation.get('rule'), path, line, message, blocking, root))
    return found


def read_cpd(reports, root):
    report = reports/'cpd.xml'
    if not report.exists():
        return []
    found = []
    for duplication in ET.parse(report).iter():
        if local(duplication.tag) != 'duplication':
            continue
        places = [(relative(f.get('path'), root), int(f.get('line')))
                  for f in duplication if local(f.tag) == 'file']
        paths = sorted(p for p, _ in places)
        where = ', '.join(f'{p}:{n}' for p, n in sorted(places))
        message = f'{duplication.get("lines")}-line duplicate ({duplication.get("tokens")} tokens)'
        found.append(dict(key=['cpd', 'Duplicate', *paths], where=where, rule='Duplicate', message=message,
                          blocking=True, paths=paths))
    return found


def read_compiler(log, root):
    warnings, errors = [], []
    seen = set()
    for raw in log.read_text(encoding='utf-8', errors='replace').splitlines():
        match = COMPILER.match(raw.strip())
        if not match:
            continue
        path = relative(match['path'], root)
        line = int(match['line'])
        rule = match['code'] or 'javac'
        if (path, line, rule, match['message']) in seen:
            continue  # Gradle can repeat a compiler line in its failure summary.
        seen.add((path, line, rule, match['message']))
        if match['kind'] == 'error':
            errors.append(f'{path}:{line} {match["message"]}')
        else:
            warnings.append(finding('javac', rule, path, line, match['message'], True, root))
    return warnings, errors


def read_exclusions(path):
    rules = []
    if path.exists():
        for raw in path.read_text(encoding='utf-8').splitlines():
            parts = raw.split('#', 1)[0].split()
            if parts:
                rules.append((parts[0], set(parts[1:])))
    return rules


def excluded(item, exclusions):
    paths = item.get('paths') or [item['key'][2]]
    def covered(path):
        return any(fnmatch.fnmatch(path, glob) and (not names or item['rule'] in names) for glob, names in exclusions)
    return all(covered(p) for p in paths)


def load_baseline(path):
    if not path.exists():
        return collections.Counter()
    data = json.loads(path.read_text(encoding='utf-8'))
    return collections.Counter({json.dumps(e['key']): e['count'] for e in data['findings']})


def write_baseline(path, items, previous):
    counts = collections.Counter(json.dumps(i['key']) for i in items)
    # Unchanged compiler units are not recompiled and print nothing, so known compiler warnings are kept.
    for key, count in previous.items():
        if json.loads(key)[0] == 'javac':
            counts[key] = max(counts[key], count)
    entries = [dict(key=json.loads(k), count=n) for k, n in sorted(counts.items())]
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(dict(schema=1, findings=entries), indent=1, ensure_ascii=False) + '\n', encoding='utf-8')
    return sum(counts.values())


def new_findings(items, baseline):
    remaining = collections.Counter(baseline)
    fresh = []
    for item in sorted(items, key=lambda i: i['where']):
        key = json.dumps(item['key'])
        if remaining[key] > 0:
            remaining[key] -= 1
        else:
            fresh.append(item)
    return fresh


def main(argv=None):
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument('--root', required=True)
    parser.add_argument('--log', required=True, help='Gradle output of the modkitCheck run')
    parser.add_argument('--reports', help='default: <root>/build/reports/check')
    parser.add_argument('--baseline', help='default: <root>/config/check-baseline.json')
    parser.add_argument('--exclusions', help='default: <root>/config/check-exclusions.txt')
    parser.add_argument('--gradle-exit', type=int, default=0)
    parser.add_argument('--update-baseline', action='store_true')
    args = parser.parse_args(argv)
    root = Path(args.root).resolve()
    reports = Path(args.reports) if args.reports else root/'build/reports/check'
    baseline_path = Path(args.baseline) if args.baseline else root/'config/check-baseline.json'
    exclusions = read_exclusions(Path(args.exclusions) if args.exclusions else root/'config/check-exclusions.txt')

    try:
        warnings, errors = read_compiler(Path(args.log), root)
        items = warnings + read_pmd(reports, root) + read_cpd(reports, root)
    except (OSError, ValueError, ET.ParseError) as error:
        print(f'check: cannot read results: {error}')
        return 2
    if errors:
        print(f'check: compilation failed ({len(errors)} errors)')
        for error in errors:
            print(f'ERROR {error}')
        return 1
    if args.gradle_exit != 0:
        print(f'check: Gradle failed with exit code {args.gradle_exit} and no compiler error was recognized; see {args.log}')
        return 2
    items = [i for i in items if not excluded(i, exclusions)]
    baseline = load_baseline(baseline_path)

    if args.update_baseline:
        total = write_baseline(baseline_path, items, baseline)
        print(f'check: baseline written with {total} known findings: {relative(baseline_path, root)}')
        return 0

    if not baseline_path.exists():
        counts = collections.Counter(i['rule'] for i in items)
        print(f'check: no baseline yet; {len(items)} current findings. The owner accepts the current state with ./check -UpdateBaseline.')
        for rule, count in counts.most_common():
            print(f'  {rule}: {count}')
        return 1
    fresh = new_findings(items, baseline)
    blocking = [i for i in fresh if i['blocking']]
    advisory = [i for i in fresh if not i['blocking']]
    if not fresh:
        print(f'check: clean, no new findings ({sum(baseline.values())} known in the baseline)')
        return 0
    print(f'check: {len(blocking)} new blocking, {len(advisory)} new advisory')
    for item in blocking:
        print(f'BLOCK {item["where"]} {item["rule"]}: {item["message"]}')
    for item in advisory:
        print(f'note  {item["where"]} {item["rule"]}: {item["message"]}')
    return 1 if blocking else 0


if __name__ == '__main__':
    sys.exit(main())
