"""Prepare, validate and render per-finding assessment decisions. Runs no builds."""
import argparse
import hashlib
import html
import json
from pathlib import Path
import sys

import finding_baseline as B

ACCEPTED = {'retain', 'false-positive', 'already-reported'}
BLOCKING = {'pending', 'fix-required', 'evidence-needed'}


def sha(path):
    return hashlib.sha256(path.read_bytes()).hexdigest()


def inside(root, value):
    path = (root / value).resolve()
    if not path.is_relative_to(root):
        raise ValueError('Assessment paths must stay inside the checkout')
    return path


def private(root, value):
    path = inside(root, value)
    if not path.is_relative_to(root / '.validation'):
        raise ValueError('Decision/context/receipt files belong under .validation')
    return path


def read(path):
    return json.loads(path.read_text(encoding='utf-8-sig'))


def checked(root, binding):
    path = private(root, binding['path'])
    if sha(path).lower() != binding['hash'].lower():
        raise ValueError('Assessment evidence changed: ' + binding['path'])
    return path


def evidence(root, context_path, context_hash, change, attempt, fingerprint):
    context_path = private(root, context_path)
    if sha(context_path).lower() != context_hash.lower():
        raise ValueError('Assessment context changed')
    context = read(context_path)
    if (context.get('schema') != 1 or context.get('change') != change or
            context.get('attempt') != attempt or context.get('fingerprint') != fingerprint):
        raise ValueError('Assessment context does not match current change/attempt/fingerprint')
    baseline = B.read_baseline(checked(root, context['baseline']))
    stages, queue, ids = [], [], set()
    for item in context['artifacts']:
        data = read(checked(root, item))
        if (data.get('schema') != 2 or data.get('failed') is not False or data.get('nativeExitCode') != 0
                or data.get('run') != attempt or data.get('inputFingerprint') != fingerprint
                or data.get('stage') != item['stage']):
            raise ValueError('Assessment requires successful current Analyze evidence')
        if any(f['severity'] == 'error' for f in data['findings']):
            raise ValueError('Error findings cannot be approved')
        for f in data['findings']:
            if f['id'] in ids:
                raise ValueError('Duplicate finding ID in Analyze evidence')
            ids.add(f['id'])
        delta = B.compare(data, baseline)
        queue.extend(delta['new'] + delta['changed'])
        stages.append(data)
    if sorted(d['stage'] for d in stages) != ['analysis', 'compile']:
        raise ValueError('Assessment requires both distinct Analyze stages')
    return context, stages, queue


def draft(context, context_hash, queue):
    return dict(schema=1, change=context['change'], attempt=context['attempt'],
                fingerprint=context['fingerprint'], contextHash=context_hash.lower(),
                decisions=[dict(findingId=f['id'], disposition='pending', reason='') for f in queue])


def validate(document, context, context_hash, queue):
    if (document.get('schema') != 1 or any(document.get(k) != context[k] for k in ('change', 'attempt', 'fingerprint'))
            or document.get('contextHash', '').lower() != context_hash.lower()
            or not isinstance(document.get('decisions'), list)):
        raise ValueError('Decisions do not match the current assessment context')
    expected = {f['id'] for f in queue}; found = {}; problems = []
    for entry in document['decisions']:
        if not isinstance(entry, dict):
            raise ValueError('Each decision must be an object')
        key = entry.get('findingId')
        if not isinstance(key, str) or key not in expected:
            raise ValueError('Unknown finding decision: ' + str(key))
        if key in found:
            raise ValueError('Duplicate finding decision: ' + key)
        found[key] = entry
        disposition = entry.get('disposition')
        if not isinstance(disposition,str) or disposition not in ACCEPTED | BLOCKING:
            problems.append(key + ': unknown disposition')
        elif disposition in BLOCKING:
            problems.append(key + ': ' + disposition)
        if not isinstance(entry.get('reason'), str) or not entry['reason'].strip():
            problems.append(key + ': a plain-English reason is required')
        if disposition == 'already-reported' and (not isinstance(entry.get('reference'), str) or not entry['reference'].strip()):
            problems.append(key + ': already-reported requires a specific reference')
    missing = sorted(expected - found.keys())
    problems.extend(key + ': missing decision' for key in missing)
    if problems:
        raise ValueError('; '.join(problems[:8]) + (f'; {len(problems)-8} more problems' if len(problems)>8 else ''))
    return found


def render(context, stages, queue, decisions):
    def cell(value):
        return html.escape(' '.join(str(value).split())).replace('|', '&#124;')
    counts = {name: sum(d['findingComparison']['counts'][name] for d in stages)
              for name in ('new', 'changed', 'known', 'resolved', 'notObserved')}
    lines = ['# Diagnostic assessment', '',
             f"Change `{context['change']}`; Analyze `{context['attempt']}`; fingerprint `{context['fingerprint']}`.", '',
             'Finding counts: ' + json.dumps(counts, sort_keys=True) + '.', '',
             'Every current new/changed finding has a nonblocking disposition and a reason. Known findings retain prior acceptance. Not-observed compiler findings do not establish resolution or complete compilation coverage.', '',
             '| Finding | Tool / location | Diagnostic | Disposition | Reason in plain English |',
             '| --- | --- | --- | --- | --- |']
    for f in queue:
        d = decisions[f['id']]
        location = f.get('file') or '; '.join(x['file']+':'+str(x['line']) for x in f.get('locations', [])) or f.get('task') or 'tooling'
        if f.get('file') and f.get('line'): location += ':' + str(f['line'])
        reason = d['reason'] + (' Reference: ' + d['reference'] if d.get('reference') else '')
        lines.append('| `'+cell(f['id'])+'` | '+cell(f['tool']+'/'+str(f.get('rule'))+' '+location)+' | '+cell(f['message'])+' | '+cell(d['disposition'])+' | '+cell(reason)+' |')
    lines += ['', 'The structured decisions and hashed evidence are the assessment record. This check enforces completeness and binding; whether a disposition is correct remains a review judgment.', '', 'Verdict: Accepted', '']
    return '\n'.join(lines)


def atomic(path, text):
    temporary = path.with_name(path.name + '.tmp')
    temporary.write_text(text, encoding='utf-8', newline='\n')
    temporary.replace(path)


def assess(root, context_path, context_hash, decisions_path, report_path, receipt_path, change, attempt, fingerprint):
    context_path = private(root, context_path)
    context, stages, queue = evidence(root, context_path, context_hash, change, attempt, fingerprint)
    decisions_path = private(root, decisions_path)
    document = read(decisions_path); decisions = validate(document, context, context_hash, queue)
    report_path = inside(root, report_path); receipt_path = private(root, receipt_path)
    if report_path.parent != root or not report_path.name.startswith('review-') or report_path.suffix != '.md':
        raise ValueError('Generated assessment reports must be root-level review-*.md files')
    # No output or approval is changed until all decisions and evidence validate.
    report = render(context, stages, queue, decisions)
    receipt = dict(schema=1, change=change, attempt=attempt, fingerprint=fingerprint,
                   verdict='Accepted', decisionCount=len(queue),
                   context=dict(path=Path(context_path).resolve().relative_to(root).as_posix(), hash=context_hash.lower()),
                   decisions=dict(path=decisions_path.relative_to(root).as_posix(), hash=sha(decisions_path)),
                   report=dict(path=report_path.relative_to(root).as_posix(), hash=hashlib.sha256(report.encode('utf-8')).hexdigest()))
    atomic(report_path, report)
    atomic(receipt_path, json.dumps(receipt, indent=2)+'\n')
    return receipt


def verify_receipt(root, receipt_path, receipt_hash, change, attempt, fingerprint):
    receipt_path = private(root, receipt_path)
    if sha(receipt_path).lower() != receipt_hash.lower():
        raise ValueError('Assessment receipt changed')
    receipt = read(receipt_path)
    if (receipt.get('schema') != 1 or receipt.get('verdict') != 'Accepted' or
            any(receipt.get(k) != v for k,v in [('change',change),('attempt',attempt),('fingerprint',fingerprint)])):
        raise ValueError('Assessment receipt does not match current analysis')
    context_path = checked(root, receipt['context'])
    context, stages, queue = evidence(root, context_path, receipt['context']['hash'], change, attempt, fingerprint)
    decisions_path = checked(root, receipt['decisions'])
    decisions = validate(read(decisions_path), context, receipt['context']['hash'], queue)
    report_path = inside(root, receipt['report']['path'])
    if sha(report_path) != receipt['report']['hash'].lower() or report_path.read_text(encoding='utf-8') != render(context, stages, queue, decisions):
        raise ValueError('Generated assessment report changed')
    return context, stages


def main():
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument('action', choices=['prepare','assess'])
    for name in ['root','context','context-hash','change','attempt','fingerprint','decisions']:
        parser.add_argument('--'+name, required=True)
    parser.add_argument('--report', default='review-Analysis.md')
    parser.add_argument('--receipt')
    args=parser.parse_args();root=Path(args.root).resolve()
    context, stages, queue=evidence(root, args.context, args.context_hash, args.change, args.attempt, args.fingerprint)
    decisions=private(root,args.decisions)
    if args.action=='prepare':
        # Preserve decisions on recovery/reuse; this never approves an existing file.
        if not decisions.exists():
            with decisions.open('x',encoding='utf-8') as out:
                json.dump(draft(context,args.context_hash,queue),out,indent=2);out.write('\n')
        print(f'Assessment draft: {decisions}; {len(queue)} new/changed findings')
    else:
        if not args.receipt:raise ValueError('Assessment requires a receipt output')
        assess(root,args.context,args.context_hash,args.decisions,args.report,args.receipt,args.change,args.attempt,args.fingerprint)
        print(f'Accepted {len(queue)} finding decisions; generated {args.report}')


if __name__=='__main__':
    try:main()
    except (ValueError,OSError,KeyError,TypeError,AttributeError) as error:
        print('FAIL: '+str(error),file=sys.stderr);raise SystemExit(1)
