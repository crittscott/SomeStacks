"""Inventory source Javadoc defects separately from nonblocking ordinary Finish."""
import argparse
import hashlib
import json
from pathlib import Path
import re
import sys

LIMIT = 2147483647


def read(path):
    return json.loads(path.read_text(encoding='utf-8-sig'))


def write(path, value):
    path.write_text(json.dumps(value, indent=2, ensure_ascii=False)+'\n', encoding='utf-8')


def sha(path):
    return hashlib.sha256(path.read_bytes()).hexdigest()


def expected_tasks(root):
    text = (root/'gradle/platform.properties').read_text(encoding='utf-8-sig')
    match = re.search(r'^\s*enabled_platforms\s*=\s*([^\r\n]+)', text, re.M)
    if not match:
        raise ValueError('Missing enabled_platforms; documentation coverage is unknown')
    loaders = match[1].strip().split(',')
    if len(set(loaders))!=len(loaders) or not set(loaders) <= {'fabric','forge','neoforge'} or not all(loaders):
        raise ValueError('Unrecognized loader selection; documentation coverage is unknown')
    return {':common:javadoc'} | {f':{x}:{task}' for x in loaders for task in ('javadoc','gametestJavadoc')}


def inventory(root, artifact, log):
    data = read(artifact)
    if data.get('schema')!=2 or data.get('stage')!='docs' or data.get('failed') is not False or data.get('nativeExitCode')!=0:
        raise ValueError('Documentation did not complete successfully')
    text = re.sub(r'\x1b\[[0-9;]*m', '', log.read_text(encoding='utf-8-sig'))
    expected = expected_tasks(root)
    covered, declared, task = {}, {}, None
    for line in text.splitlines():
        header=re.match(r'^> Task (:\S+)(.*)',line)
        if header:
            task=header[1]
            if task in expected:covered[task]=header[2].strip()
        count=re.fullmatch(r'(\d+) warnings?',line.strip())
        if count and task in expected:
            declared[task]=declared.get(task,0)+int(count[1])
    if set(covered)!=expected or any(s not in ('','NO-SOURCE') for s in covered.values()):
        raise ValueError('Fresh Javadoc coverage required for every enabled production/GameTest task')
    if any(int(n)>=LIMIT for n in re.findall(r'^(\d+) warnings?\s*$',text,re.M)):
        raise ValueError('Javadoc reached its reporting limit; inventory is incomplete')
    groups, metadata, prerequisites = {}, [], []
    observed={task:0 for task in expected}
    for f in data['findings']:
        if f['severity']=='error' or f['kind']=='report-error':
            raise ValueError('Documentation evidence contains errors')
        if f['kind']!='warning':
            continue
        if f.get('task') in observed:observed[f['task']]+=1
        if f.get('task') not in expected:
            # Keep prerequisite compiler/runtime diagnostics visible, outside the Javadoc count.
            if not re.fullmatch(r':(?:[^:]+:)*compile(?:[A-Z][A-Za-z0-9]*)?Java',f.get('task') or ''):
                raise ValueError('Warning from unknown documentation/prerequisite scope: '+str(f.get('task'))+'; '+f['message'])
            prerequisites.append(f)
        elif not f.get('file') and f['message']=='unknown enum constant EnvType.CLIENT':
            metadata.append(f)
        else:
            name=f.get('file')
            source = None
            if name:
                path=(root/name).resolve()
                if not path.is_relative_to(root) or path.suffix!='.java' or not path.is_file():
                    raise ValueError('Javadoc warning source is unavailable: '+name)
                source=sha(path)
            # One source position/message is one issue, regardless of loader documentation scopes.
            key=json.dumps([name,f.get('line'),f['message']],ensure_ascii=False)
            item=groups.setdefault(key,dict(id=hashlib.sha256(key.encode()).hexdigest()[:24],
                file=name,line=f.get('line'),message=f['message'],sourceHash=source,observations=[]))
            item['observations'].append(dict(task=f.get('task'),findingId=f['id'],evidence=f.get('evidence')))
    if any(observed[task]!=declared.get(task,0) for task in expected):
        raise ValueError('Javadoc warning totals and parsed evidence disagree; inventory is incomplete')
    return dict(schema=1,inputFingerprint=data['inputFingerprint'],run=data['run'],
        coverage=covered,issues=sorted(groups.values(),key=lambda x:(x['file'] or '',x['line'] or 0,x['message'])),
        uniqueIssues=len(groups),warningObservations=sum(len(x['observations']) for x in groups.values()),
        annotationMetadata=metadata,prerequisiteDiagnostics=prerequisites,
        authority='Javadoc cleanup evidence only; no source review, baseline acceptance or Finish approval')


def prepare(root, artifact, log, output):
    result=inventory(root,artifact,log)
    write(output,result)
    latest=dict(schema=1,fingerprint=result['inputFingerprint'],
        artifacts={str(p.resolve()):sha(p) for p in (artifact,log,output)})
    write(root/'.validation/javadoc-latest.json',latest)
    return result


def check(root, fingerprint):
    latest=read(root/'.validation/javadoc-latest.json')
    if latest['schema']!=1 or latest['fingerprint']!=fingerprint:
        raise ValueError('Javadoc inventory is stale; run Javadoc for the current inputs')
    for name,digest in latest['artifacts'].items():
        path=Path(name).resolve()
        if not path.is_relative_to(root/'.validation') or sha(path)!=digest:
            raise ValueError('Javadoc evidence changed; run Javadoc again')
    paths=[Path(p) for p in latest['artifacts']]
    artifact=next(p for p in paths if p.name=='docs-findings.json')
    log=next(p for p in paths if p.name=='docs.log')
    result=inventory(root,artifact,log)
    if result['uniqueIssues']:
        raise ValueError(f"{result['uniqueIssues']} source Javadoc issues remain; inspect inventory.json")
    return result


def main():
    p=argparse.ArgumentParser(description=__doc__)
    p.add_argument('action',choices=['prepare','check'])
    p.add_argument('--root',type=Path,required=True)
    p.add_argument('--artifact',type=Path)
    p.add_argument('--log',type=Path)
    p.add_argument('--output',type=Path)
    p.add_argument('--fingerprint',required=True)
    a=p.parse_args();root=a.root.resolve()
    if a.action=='prepare':
        if not all((a.artifact,a.log,a.output)):p.error('prepare requires artifact, log and output')
        for path in (a.artifact,a.log,a.output):
            if not path.resolve().is_relative_to(root/'.validation'):raise ValueError('Audit evidence must stay under .validation')
        if read(a.artifact)['inputFingerprint']!=a.fingerprint:raise ValueError('Evidence fingerprint mismatch')
        result=prepare(root,a.artifact,a.log,a.output)
    else:result=check(root,a.fingerprint)
    print(json.dumps({k:result[k] for k in ['run','uniqueIssues','warningObservations']}))


if __name__=='__main__':
    try:main()
    except (ValueError,OSError,KeyError,TypeError,StopIteration) as e:
        print('FAIL: '+str(e),file=sys.stderr);raise SystemExit(1)
