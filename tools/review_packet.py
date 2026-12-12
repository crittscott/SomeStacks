"""Capture actual review inputs and produce hash-bound review packets. No Git/builds."""
import argparse
import difflib
import hashlib
import html
import json
from pathlib import Path
import sys

POLICIES = ['CLAUDE.md','AGENTS.md','dev/mod/mod-notes.md','dev/code-conventions.md','dev/mod/mod-conventions.md',
            'dev/code-review-decisions.md','dev/mod/mod-review-decisions.md','dev/change-workflow.md',
            '.claude/skills/change/SKILL.md','dev/mod/orientation-code.md','dev/mod/orientation-build.md',
            'dev/mod/orientation-player.md','dev/platform-notes.md','dev/mod/mod-platform-notes.md']


def sha(data):return hashlib.sha256(data).hexdigest().upper()
def encoded(data):return (json.dumps(data,ensure_ascii=False,sort_keys=True,indent=2)+'\n').encode('utf-8')
def read(path):return json.loads(path.read_text(encoding='utf-8-sig'))


def inside(root,value,private=False):
    path=(root/value).resolve()
    if not path.is_relative_to(root) or (private and not path.is_relative_to(root/'.validation')):
        raise ValueError('Review evidence must stay inside its checkout scope: '+str(value))
    return path


def binding(root,path):return dict(path=path.relative_to(root).as_posix(),hash=sha(path.read_bytes()))


def checked(root,entry):
    path=inside(root,entry['path'],True)
    if sha(path.read_bytes())!=entry['hash'].upper():raise ValueError('Review evidence changed: '+entry['path'])
    return path


def store(root,data):
    digest=sha(data);path=root/'.validation/review-objects'/digest
    path.parent.mkdir(parents=True,exist_ok=True)
    if path.exists():
        if path.read_bytes()!=data:raise ValueError('Corrupt review object: '+digest)
    else:
        with path.open('xb') as out:out.write(data)
    return binding(root,path)


def fingerprint(files):
    return sha('\n'.join(e['Path']+':'+e['Hash'].upper() for e in files).encode('utf-8'))


def capture(root,files,change,expected=None,before_dirs=(),partial=False):
    fp=fingerprint(files)
    if expected and fp!=expected.upper():raise ValueError('Input manifest fingerprint mismatch')
    entries=[];seen=set()
    for item in files:
        name=item['Path']
        if Path(name).is_absolute() or '..' in Path(name).parts:raise ValueError('Review inputs must be checkout-relative')
        path=inside(root,name)
        if path==root or path.is_relative_to(root/'.validation') or name in seen:
            raise ValueError('Invalid/duplicate review input path: '+name)
        seen.add(name);digest=item['Hash'].upper();obj=root/'.validation/review-objects'/digest
        content=None
        if obj.is_file():
            content=obj.read_bytes()
            if sha(content)!=digest:raise ValueError('Corrupt review object: '+digest)
        else:
            candidates=[path]
            for directory in before_dirs:
                directory=Path(directory).resolve();candidate=(directory/name).resolve()
                if not candidate.is_relative_to(directory):raise ValueError('Before input escapes its directory')
                candidates.append(candidate)
            for candidate in candidates:
                if candidate.is_file():
                    data=candidate.read_bytes()
                    if sha(data)==digest:content=data;break
        entry=dict(path=name,hash=digest,object=store(root,content) if content is not None else None)
        if content is None and not partial:raise ValueError('Missing exact before bytes: '+name)
        entries.append(entry)
    snapshot=dict(schema=1,change=change,fingerprint=fp,files=entries)
    return store(root,encoded(snapshot)),snapshot


def load_snapshot(root,entry):
    data=read(checked(root,entry))
    if data.get('schema')!=1:raise ValueError('Unsupported review snapshot schema')
    seen=set()
    for f in data['files']:
        inside(root,f['path'])
        if f['path'] in seen:raise ValueError('Duplicate snapshot path')
        seen.add(f['path'])
        if f['object']:
            path=checked(root,f['object'])
            if sha(path.read_bytes())!=f['hash'].upper():raise ValueError('Snapshot content hash mismatch')
    if fingerprint([dict(Path=f['path'],Hash=f['hash']) for f in data['files']])!=data['fingerprint']:
        raise ValueError('Snapshot fingerprint mismatch')
    return data


def compare(root,before,after):
    old={f['path']:f for f in before['files']};new={f['path']:f for f in after['files']}
    changes=[];patch=[];missing=[]
    for name in sorted(old.keys()|new.keys()):
        a=old.get(name);b=new.get(name)
        if a and b and a['hash']==b['hash']:continue
        if a and not a['object']:
            missing.append(name);changes.append(dict(path=name,status='before-unavailable'));continue
        if b and not b['object']:raise ValueError('Current source evidence is incomplete: '+name)
        left=checked(root,a['object']).read_bytes() if a else b''
        right=checked(root,b['object']).read_bytes() if b else b''
        status='added' if a is None else 'removed' if b is None else 'changed'
        text=True
        try:
            l=left.decode('utf-8');r=right.decode('utf-8')
            if '\0' in l+r:raise UnicodeError('binary')
            lines=list(difflib.unified_diff(l.splitlines(keepends=True),r.splitlines(keepends=True),
                                          fromfile='before/'+name if a else '/dev/null',tofile='after/'+name if b else '/dev/null'))
            for line in lines:
                patch.append(line if line.endswith('\n') else line+'\n\\ No newline at end of file\n')
        except UnicodeError:
            text=False;patch.append('Binary change '+name+' '+(a['hash'] if a else '-')+' -> '+(b['hash'] if b else '-')+'\n')
        changes.append(dict(path=name,status=status,text=text,beforeHash=a['hash'] if a else None,afterHash=b['hash'] if b else None))
    return changes,''.join(patch),missing


def build(root,record,current_files,before_dirs=(),plan_path=None):
    current_binding,current=capture(root,current_files,record['id'],record['format']['fingerprint'])
    if record.get('reviewBase') and not before_dirs:
        base_binding=record['reviewBase'];base=load_snapshot(root,base_binding)
    else:
        base_binding,base=capture(root,record['baseline'],record['id'],before_dirs=before_dirs,partial=True)
    if base['change']!=record['id']:raise ValueError('Review base belongs to another change')
    changes,patch,missing=compare(root,base,current)
    plan=None;plan_binding=None;references=[];files={f['path']:f for f in current['files']}
    if plan_path:
        plan_path=inside(root,plan_path,True);plan=read(plan_path);plan_binding=binding(root,plan_path)
        if plan.get('schema')!=1 or plan.get('change')!=record['id'] or not isinstance(plan.get('references'),list):
            raise ValueError('Review plan does not match this change')
        for ref in plan['references']:
            if ref.get('path') not in files or not isinstance(ref.get('reason'),str) or not ref['reason'].strip():
                raise ValueError('Every declared reference needs a current input path and reason')
            data=checked(root,files[ref['path']]['object']).read_text(encoding='utf-8-sig').splitlines()
            start=ref.get('startLine',1);end=ref.get('endLine',min(len(data),start+79))
            if type(start)!=int or type(end)!=int or start<1 or end<start or end>len(data):
                raise ValueError('Invalid declared reference range')
            references.append(dict(path=ref['path'],startLine=start,endLine=end,reason=ref['reason'],
                                   excerpt='\n'.join(data[start-1:end]),object=files[ref['path']]['object']))
    prior=record.get('review') or record.get('priorReview');prior_packet=None;prior_report=None;delta=None;delta_changes=None
    if prior:
        if prior.get('packet'):
            previous=read(checked(root,prior['packet']))
            prior_packet=prior['packet'];old_current=load_snapshot(root,previous['current'])
            if old_current['fingerprint']!=prior['fingerprint']:raise ValueError('Prior review snapshot fingerprint mismatch')
            delta_changes,delta,gaps=compare(root,old_current,current)
            if gaps:raise ValueError('Prior reviewed source bytes are unavailable')
        if prior.get('reportSnapshot'):
            checked(root,prior['reportSnapshot']);prior_report=dict(snapshot=prior['reportSnapshot'],recordedHash=prior['report']['hash'],matchesRecorded=prior['reportSnapshot']['hash'].upper()==prior['report']['hash'].upper())
        elif prior.get('report'):
            path=inside(root,prior['report']['path'])
            if path.is_file():
                obj=store(root,path.read_bytes());prior_report=dict(snapshot=obj,recordedHash=prior['report']['hash'],matchesRecorded=obj['hash']==prior['report']['hash'].upper())
    evidence=[]
    for attempt in record.get('attempts',[])[-1:]:
        for stage in attempt.get('stages',[]):
            for key in ['log','diagnostics','findings','brief','newFindings','findingDelta']:
                if not stage.get(key):continue
                path=inside(root,stage[key],True)
                evidence.append(dict(attempt=attempt['id'],stage=stage['name'],kind=key,
                                     inputFingerprint=attempt['fingerprint'],current=attempt['fingerprint']==current['fingerprint'],
                                     snapshot=store(root,path.read_bytes()) if path.is_file() else None))
    manifest=dict(schema=1,change=record['id'],fingerprint=current['fingerprint'],scope=record['scope'],ownership=record['ownership'],
                  base=base_binding,current=current_binding,changes=changes,missingBefore=missing,complete=not missing,
                  priorPacket=prior_packet,priorReport=prior_report,deltaChanges=delta_changes,plan=plan_binding,references=references,
                  policies=[files[n] for n in POLICIES if n in files],evidence=evidence)
    folder=root/'.validation/review-packets'/sha(encoded(manifest))[:24];folder.mkdir(parents=True,exist_ok=True)
    outputs={'change.patch':patch.encode('utf-8')}
    if delta is not None:outputs['since-review.patch']=delta.encode('utf-8')
    def cell(s):return html.escape(' '.join(str(s).split())).replace('|','&#124;')
    lines=['# Focused review packet','',('COMPLETE' if not missing else 'INCOMPLETE: missing exact before evidence'),
           'Change `'+record['id']+'`; fingerprint `'+current['fingerprint']+'`.','',
           'Scope: '+cell(record['scope']),'','Ownership record: '+cell(record['ownership']),'',
           f'{len(changes)} changed inputs; {len(delta_changes) if delta_changes is not None else "unknown"} changes since prior packet-backed review.','',
           'Read change.patch for the complete available change. since-review.patch is present only with a verified prior snapshot. A legacy review is retained as evidence, not reconstructed into an invented delta.','',
           '| Path | Status |','| --- | --- |']
    lines += ['| '+cell(c['path'])+' | '+c['status']+' |' for c in changes[:60]]
    if len(changes)>60:lines.append(f'{len(changes)-60} additional paths in packet.json; the patch is not truncated.')
    lines += ['','## Required policy and orientation inputs','']+[ '- '+p['path']+' (complete bytes indexed in packet.json)' for p in manifest['policies']]
    lines += ['','## Declared caller/reference evidence','']
    if not references:lines.append('No extra references declared. The reviewer must still discover affected callers; this is not proof that none exist.')
    for ref in references[:8]:
        lines.append('- '+cell(ref['path'])+':'+str(ref['startLine'])+'-'+str(ref['endLine'])+': '+cell(ref['reason'])[:220])
    if references:lines.append('Exact declared excerpts and full source-object bindings are indexed in packet.json.')
    if len(references)>8:lines.append(f'{len(references)-8} additional declared references in packet.json.')
    lines += ['','## Prior review and diagnostic evidence','',
              'Prior report: '+('preserved; matches recorded receipt='+str(prior_report['matchesRecorded']) if prior_report else 'unavailable'),
              f'{len(evidence)} artifact snapshots indexed with their input fingerprints; stale analysis is explicitly labelled.',
              'The packet assembles evidence. It does not determine correctness, discover every semantic dependency, or approve the change.']
    summary=[];size=0
    for line in lines:
        if size+len(line)>11700:
            summary.append('Summary shortened; complete metadata and patches remain in this packet directory.');break
        summary.append(line);size+=len(line)+1
    outputs['packet.md']=('\n'.join(summary)+'\n').encode('utf-8')
    manifest['outputs']=[]
    for name,data in outputs.items():
        path=folder/name
        if path.exists() and path.read_bytes()!=data:raise ValueError('Existing review packet output changed: '+name)
        if not path.exists():path.write_bytes(data)
        manifest['outputs'].append(binding(root,path))
    path=folder/'packet.json';data=encoded(manifest)
    if path.exists() and path.read_bytes()!=data:raise ValueError('Existing review manifest changed')
    if not path.exists():path.write_bytes(data)
    return binding(root,path),base_binding


def verify(root,entry,current_fingerprint,complete=True,record=None):
    data=read(checked(root,entry))
    if data.get('schema')!=1 or data['fingerprint']!=current_fingerprint.upper():raise ValueError('Review packet is stale')
    if complete and not data['complete']:raise ValueError('Review packet is incomplete: missing exact before bytes')
    base=load_snapshot(root,data['base']);current=load_snapshot(root,data['current'])
    if current['fingerprint']!=data['fingerprint']:raise ValueError('Packet/source fingerprint mismatch')
    if record and (any(data[k]!=record[k] for k in ('scope','ownership')) or
                   data['change']!=record['id'] or base['change']!=record['id'] or current['change']!=record['id'] or
                   base['fingerprint']!=fingerprint(record['baseline'])):
        raise ValueError('Review packet no longer matches change scope/ownership/base')
    for item in data['outputs']:checked(root,item)
    if data.get('plan'):
        path=inside(root,data['plan']['path'],True)
        if sha(path.read_bytes())!=data['plan']['hash']:raise ValueError('Review plan changed; regenerate the packet')
    if data.get('priorPacket'):checked(root,data['priorPacket'])
    if data.get('priorReport'):checked(root,data['priorReport']['snapshot'])
    for item in data['evidence']:
        if item['snapshot']:checked(root,item['snapshot'])
    return data


def main():
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument('action',choices=['capture','build','check','seal'])
    parser.add_argument('--root',type=Path,required=True);parser.add_argument('--record',type=Path,required=True)
    parser.add_argument('--manifest',type=Path);parser.add_argument('--output',type=Path)
    parser.add_argument('--before-directory',type=Path,action='append',default=[])
    parser.add_argument('--plan');parser.add_argument('--report')
    args=parser.parse_args();root=args.root.resolve();record=read(args.record)
    if args.action=='capture':
        result,snapshot=capture(root,read(args.manifest),record['id'])
        value=dict(base=result)
    elif args.action=='build':
        packet,base=build(root,record,read(args.manifest),args.before_directory,args.plan)
        value=dict(packet=packet,base=base)
    else:
        verify(root,record['reviewPacket'],record['format']['fingerprint'],record=record)
        if args.action=='seal':
            report=inside(root,args.report);value=dict(reportSnapshot=store(root,report.read_bytes()))
        else:value=dict(valid=True)
    if args.output:inside(root,args.output,True).write_bytes(encoded(value))
    print(json.dumps(value))


if __name__=='__main__':
    try:main()
    except (OSError,ValueError,KeyError,TypeError,UnicodeError) as error:
        print('FAIL: '+str(error),file=sys.stderr);raise SystemExit(1)
