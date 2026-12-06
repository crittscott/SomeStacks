"""Deterministic finding identities, coverage-aware deltas and explicit acceptance.

Collection/comparison never changes an accepted baseline. Only the runner's Assess
path invokes acceptance; an absent compiler warning is never proof of resolution.
"""
import argparse
from bisect import bisect_left
import collections
import hashlib
import json
from pathlib import Path
import re


TOKENS = re.compile(r'//[^\n]*|/\*.*?\*/|"""[\s\S]*?"""|"(?:\\.|[^"\\])*"|\'(?:\\.|[^\'\\])*\'|[\w$]+|[^\s]', re.S)


def digest(value):
    return hashlib.sha256(json.dumps(value, sort_keys=True, ensure_ascii=False).encode()).hexdigest()


def scope(finding):
    return json.dumps([finding.get(k) for k in ('tool', 'module', 'sourceSet', 'task', 'mode')], separators=(',', ':'))


def tokens(text):
    return [m for m in TOKENS.finditer(text) if not m[0].startswith(('//', '/*'))]


def identify(data, root):
    cache = {}
    # Compile-unit coverage remains unknown, but changing the checker/toolchain or
    # its project configuration must not inherit an old warning's acceptance.
    compiler_inputs = {}
    props = root / 'gradle/platform.properties'
    if props.is_file():
        compiler_inputs['platform'] = sorted(line.strip() for line in props.read_text(encoding='utf-8-sig').splitlines()
                                              if '=' in line and 'version' in line.split('=', 1)[0])
    for name in ['build.gradle', 'mod.gradle']:
        for path in [root / name] + sorted(root.glob('*/' + name)):
            compiler_inputs[path.relative_to(root).as_posix()] = [t[0] for t in tokens(path.read_text(encoding='utf-8-sig'))] if path.is_file() else []
    compiler_configuration = digest(compiler_inputs)
    configs = {scope(c): c.get('configuration') for c in data['coverage']}
    for f in data['findings']:
        anchor, source_digest = None, None
        if f.get('file') and f.get('line'):
            path = (root / f['file']).resolve()
            if path.is_relative_to(root) and path.is_file():
                if path not in cache:
                    text = path.read_text(encoding='utf-8-sig')
                    ts = tokens(text)
                    cache[path] = text, ts, [t.start() for t in ts], digest([t[0] for t in ts])
                text, ts, starts, source_digest = cache[path]
                lines = text.splitlines(keepends=True)
                if 0 < f['line'] <= len(lines):
                    pos = bisect_left(starts, sum(map(len, lines[:f['line'] - 1])))
                    anchor = [t[0] for t in ts[max(0, pos - 8):pos + 24]]
        if f['tool'] == 'cpd' and f['kind'] == 'warning':
            anchor = [t[0] for t in tokens(f.get('fragment', ''))]
            places = sorted(p['file'] for p in f['locations'])
            identity = [scope(f), f['rule'], places, anchor]
            # CPD's line counts change under formatting; literals/identifiers remain
            # significant even in approximate mode so changed examples get reviewed.
            content = [f['severity'], f.get('toolVersion'), configs.get(scope(f))]
            trackable = bool(anchor)
        else:
            identity = [scope(f), f['rule'], f.get('file'), anchor]
            if not f.get('file'):
                identity.append(f['message'])
            configuration = compiler_configuration if f['tool'] == 'javac' else configs.get(scope(f))
            content = [f['message'], f['severity'], f.get('toolVersion'), configuration, source_digest]
            trackable = not f.get('file') or anchor is not None
        f['baselineKey'] = digest(identity)
        f['baselineContent'] = digest(content)
        f['baselineScope'] = scope(f)
        if f['tool'] in ('pmd', 'cpd'):
            trackable = trackable and bool(configs.get(scope(f)))
        f['baselineTrackable'] = trackable and f['severity'] != 'error'
    data['schema'] = 2
    return data


def read_baseline(path):
    if path is None or not path.is_file():
        return None
    data = json.loads(path.read_text(encoding='utf-8-sig'))
    if data is None:
        return None
    if not isinstance(data, dict) or data.get('schema') != 1 or not isinstance(data.get('stages'), dict):
        raise ValueError('Invalid structured finding baseline schema/stages')
    if any(not isinstance(data.get(k), str) or not data[k] for k in ('attempt', 'change', 'fingerprint')):
        raise ValueError('Invalid structured finding baseline provenance')
    for entries in data['stages'].values():
        if not isinstance(entries, list):
            raise ValueError('Invalid structured finding baseline entries')
        for entry in entries:
            if not isinstance(entry, dict) or type(entry.get('count')) is not int or entry['count'] < 1:
                raise ValueError('Invalid structured finding baseline count')
            f = entry.get('finding', {})
            if any(not isinstance(f.get(k), str) for k in ('baselineKey', 'baselineContent', 'baselineScope')):
                raise ValueError('Invalid structured finding baseline identity')
    return data


def compare(data, baseline):
    old = (baseline or {}).get('stages', {}).get(data['stage'], [])
    remaining = [dict(finding=e['finding'], count=e['count']) for e in old]
    result = dict(schema=1, baselineAttempt=baseline.get('attempt') if baseline else None,
                  new=[], changed=[], known=[], resolved=[], notObserved=[])
    by_key = collections.defaultdict(list)
    for entry in remaining:
        by_key[entry['finding']['baselineKey']].append(entry)
    pending = []
    # Reserve exact matches before pairing changed content. Otherwise report ordering
    # could steal a later known occurrence and falsely turn it into a change.
    for f in data['findings']:
        candidates = by_key[f['baselineKey']] if f['baselineTrackable'] else []
        exact = next((e for e in candidates if e['count'] and
                      e['finding']['baselineContent'] == f['baselineContent']), None)
        if exact:
            exact['count'] -= 1
            result['known'].append(f['id'])
            f['baselineStatus'] = 'known'
        else:
            pending.append(f)
    for f in pending:
        prior = next((e for e in by_key[f['baselineKey']] if e['count']), None) if f['baselineTrackable'] else None
        if prior:
            prior['count'] -= 1
            result['changed'].append(f)
            f['baselineStatus'] = 'changed'
        else:
            result['new'].append(f)
            f['baselineStatus'] = 'new'
    # Only complete, fresh analyzer reports are authoritative about absence.
    # Failed stages cannot establish resolutions, even for otherwise valid reports.
    covered = {scope(c) for c in data['coverage'] if c['tool'] in ('pmd', 'cpd') and
               c['status'] in ('reported', 'no-sources') and c.get('configuration')} if not data['failed'] else set()
    for entry in remaining:
        if entry['count']:
            name = 'resolved' if entry['finding']['baselineScope'] in covered else 'notObserved'
            result[name].append(entry)
    result['counts'] = {k: len(result[k]) if k in ('new', 'changed', 'known') else
                        sum(e['count'] for e in result[k]) for k in ('new', 'changed', 'known', 'resolved', 'notObserved')}
    data['findingComparison'] = result
    data['analyzerBaselineComparison'] = 'performed' if baseline else 'unavailable'
    return result


def accept(baseline, stages, *, attempt, change, fingerprint):
    merged = dict((baseline or {}).get('stages', {}))
    seen = set()
    for data in stages:
        if (data.get('schema') != 2 or data.get('failed') is not False or data.get('nativeExitCode') != 0
                or data.get('run') != attempt or data.get('stage') not in ('compile', 'analysis')
                or data.get('inputFingerprint') != fingerprint or data['stage'] in seen):
            raise ValueError('Only distinct successful current Analyze stage artifacts may be accepted')
        seen.add(data['stage'])
        if any(f['severity'] == 'error' for f in data['findings']):
            raise ValueError('Cannot accept error findings')
        delta = compare(data, baseline)
        entries = {}
        for f in data['findings']:
            if not f['baselineTrackable']:
                continue
            key = f['baselineKey'], f['baselineContent']
            entry = entries.setdefault(key, dict(finding=f, count=0))
            entry['count'] += 1
        for old in delta['notObserved']:
            f = old['finding']; key = f['baselineKey'], f['baselineContent']
            entry = entries.setdefault(key, dict(finding=f, count=0))
            entry['count'] += old['count']
        merged[data['stage']] = list(entries.values())
    if seen != {'compile', 'analysis'}:
        raise ValueError('Acceptance requires both successful Analyze stages')
    return dict(schema=1, attempt=attempt, change=change, fingerprint=fingerprint, stages=merged)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--baseline', type=Path, required=True)
    parser.add_argument('--artifact', type=Path, action='append', required=True)
    for name in ('attempt', 'change', 'fingerprint'):
        parser.add_argument('--' + name, required=True)
    parser.add_argument('--root', type=Path, required=True)
    parser.add_argument('--assessment-receipt', type=Path, required=True)
    parser.add_argument('--assessment-receipt-hash', required=True)
    args = parser.parse_args()
    baseline = read_baseline(args.baseline)
    from assessment import verify_receipt
    context, stages = verify_receipt(args.root.resolve(), args.assessment_receipt, args.assessment_receipt_hash,
                                     args.change, args.attempt, args.fingerprint)
    if {p.resolve() for p in args.artifact} != {(args.root / b['path']).resolve() for b in context['artifacts']}:
        raise ValueError('Baseline inputs differ from the approved evidence')
    updated = accept(baseline, stages, attempt=args.attempt, change=args.change, fingerprint=args.fingerprint)
    temporary = args.baseline.with_suffix('.tmp')
    temporary.write_text(json.dumps(updated, ensure_ascii=False, indent=2) + '\n', encoding='utf-8')
    temporary.replace(args.baseline)
    print('Accepted structured finding baseline: ' + args.attempt)


if __name__ == '__main__':
    main()
