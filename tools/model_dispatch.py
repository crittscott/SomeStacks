"""Prepare bounded worker jobs and dispatch explicit default/low model profiles.

Workers return proposals. These records grant no source-review or validation approval.
"""
import argparse
import hashlib
import json
import os
from pathlib import Path
import re
import shutil
import subprocess
import sys

PROFILES = {'default', 'low'}
LOW_KINDS = {'documentation-draft', 'evidence-summary', 'checklist-inspection'}
KINDS = LOW_KINDS | {'implementation', 'diagnosis', 'source-review', 'design'}
SCHEMA = {
    'type': 'object', 'additionalProperties': False,
    'required': ['status', 'summary', 'items', 'questions'],
    'properties': {
        'status': {'type': 'string', 'enum': ['complete', 'escalate']},
        'summary': {'type': 'string'},
        'items': {'type': 'array', 'items': {
            'type': 'object', 'additionalProperties': False,
            'required': ['id', 'text'],
            'properties': {'id': {'type': 'string'}, 'text': {'type': 'string'}}}},
        'questions': {'type': 'array', 'items': {'type': 'string'}}}}


def read(path):
    return json.loads(path.read_text(encoding='utf-8-sig'))


def write(path, value):
    path.write_text(json.dumps(value, indent=2, ensure_ascii=False) + '\n', encoding='utf-8')


def sha(path):
    return hashlib.sha256(path.read_bytes()).hexdigest()


def inside(root, value):
    path = (root / value).resolve()
    if not path.is_relative_to(root):
        raise ValueError('Path escapes job root: ' + str(value))
    return path


def selection(config, host, profile):
    if profile not in PROFILES:
        raise ValueError('Only default and low profiles are supported')
    if not isinstance(config, dict) or config.get('schema') != 1 or host not in ('codex', 'claude'):
        raise ValueError('Unknown profile configuration or host')
    hosts = config.get('hosts')
    settings = hosts.get(host) if isinstance(hosts, dict) else None
    if not isinstance(settings, dict) or set(settings) != PROFILES:
        raise ValueError('Host must specify both default and low profiles: ' + host)
    for pair in settings.values():
        if not isinstance(pair, dict) or not isinstance(pair.get('model'),str) or not re.fullmatch(r'[A-Za-z0-9][A-Za-z0-9._:/-]*', pair['model']):
            raise ValueError('Each profile requires an explicit model')
        efforts = {'low', 'medium', 'high', 'xhigh', 'max'}
        if host == 'codex':
            efforts |= {'minimal', 'ultra'}
        if pair.get('effort') not in efforts:
            raise ValueError('Each profile requires a supported explicit effort')
        if 'minimum_cli_version' in pair:
            version(pair['minimum_cli_version'])
    return settings[profile]


def version(value):
    match = re.search(r'\b(\d+)\.(\d+)\.(\d+)\b', value)
    if not match:
        raise ValueError('Cannot determine CLI version')
    return tuple(map(int, match.groups()))


def prepare(root, config_path, host, profile, job_path, output):
    root, config_path = root.resolve(), config_path.resolve()
    pair = selection(read(config_path), host, profile)
    job = read(job_path)
    if not isinstance(job, dict):
        raise ValueError('Job must be an object')
    if not re.fullmatch(r'[a-z][a-z0-9_]{0,60}', job.get('id', '')) or job.get('kind') not in KINDS:
        raise ValueError('Job requires a stable id and supported kind')
    if profile == 'low' and job['kind'] not in LOW_KINDS:
        raise ValueError('This task requires default; low cannot authorize this work')
    if not isinstance(job.get('objective'), str) or not job['objective'].strip():
        raise ValueError('Job requires an objective')
    if not isinstance(job.get('requirements'),list) or not job['requirements'] or not all(isinstance(x, str) and x.strip() for x in job['requirements']):
        raise ValueError('Job requires explicit requirements and output expectations')
    expected = job.get('expectedIds')
    if expected is not None and (not isinstance(expected, list) or not expected or
                                 not all(isinstance(x, str) and x.strip() for x in expected) or len(set(expected))!=len(expected)):
        raise ValueError('expectedIds must be distinct nonempty strings')
    evidence, excerpts = [], []
    for entry in job.get('evidence', []):
        path = inside(root, entry['path'])
        if any(part in {'.git', '.gradle', '__pycache__'} for part in path.relative_to(root).parts):
            raise ValueError('Internal/cache evidence is outside this worker contract')
        if path.suffix.lower() in {'.jar', '.zip', '.class', '.png', '.nbt'}:
            raise ValueError('Provide source text, not archives or binary evidence')
        text = path.read_text(encoding='utf-8-sig')
        lines = text.splitlines()
        start, end = entry.get('startLine', 1), entry.get('endLine', len(lines))
        if not isinstance(start, int) or not isinstance(end, int) or not 1 <= start <= end <= len(lines):
            raise ValueError('Invalid excerpt range: ' + entry['path'])
        if not entry.get('reason'):
            raise ValueError('Each evidence entry needs a reason')
        evidence.append(dict(path=entry['path'], hash=sha(path), startLine=start, endLine=end))
        excerpts.append(f"\n--- {entry['path']}:{start}-{end}: {entry['reason']} ---\n" + '\n'.join(lines[start-1:end]))
    if not evidence:
        raise ValueError('Provide bounded evidence, including applicable instructions')
    prompt = (
        'Perform only the bounded job below. Applicable instructions remain in force. '
        'Use the supplied evidence; do not run tools, edit files, launch builds, send messages, '
        'change models, or delegate. Return proposals only. '
        'If evidence is ambiguous, incomplete or contradictory, return status escalate with questions. '
        'Do not invent API facts or turn an entire warning category into an accepted exception. '
        'Return only JSON matching the supplied response schema.\n\nJOB\n' +
        json.dumps(job, indent=2) + '\nRESPONSE SCHEMA\n' + json.dumps(SCHEMA) + '\nEVIDENCE\n' + ''.join(excerpts))
    if len(prompt) > 100_000:
        raise ValueError('Packet exceeds 100000 characters; narrow the job or use default with a new packet')
    output = inside(root, output)
    if not output.is_relative_to(root / '.validation') or output.exists():
        raise ValueError('Use a new job directory under .validation; previous work is retained')
    output.mkdir(parents=True)
    (output / 'prompt.txt').write_text(prompt, encoding='utf-8')
    write(output / 'schema.json', SCHEMA)
    request = dict(schema=1, id=job['id'], kind=job['kind'], root=str(root), host=host, profile=profile,
                   model=pair['model'], effort=pair['effort'], minimum_cli_version=pair.get('minimum_cli_version'),
                   expectedIds=expected,
                   config=dict(path=str(config_path), hash=sha(config_path)), evidence=evidence,
                   promptHash=sha(output / 'prompt.txt'), schemaHash=sha(output / 'schema.json'))
    write(output / 'request.json', request)
    (output / 'request.sha256').write_text(sha(output / 'request.json'), encoding='utf-8')
    return request


def checked(directory):
    directory = directory.resolve()
    if sha(directory / 'request.json') != (directory / 'request.sha256').read_text(encoding='utf-8'):
        raise ValueError('Dispatch request changed')
    request = read(directory / 'request.json')
    root = Path(request['root']).resolve()
    if not directory.is_relative_to(root / '.validation'):
        raise ValueError('Dispatch output escaped its root')
    if sha(Path(request['config']['path'])) != request['config']['hash']:
        raise ValueError('Profile mapping changed; prepare a new job')
    for name, field in [('prompt.txt', 'promptHash'), ('schema.json', 'schemaHash')]:
        if sha(directory / name) != request[field]:
            raise ValueError('Prepared evidence/prompt changed: ' + name)
    for entry in request['evidence']:
        if sha(inside(root, entry['path'])) != entry['hash']:
            raise ValueError('Source evidence changed: ' + entry['path'])
    return request


def native_request(directory, previous=None):
    request = checked(directory)
    if (directory/'receipt.json').exists() or (directory/'blocked.json').exists():
        raise ValueError('This job already has an outcome; prepare a new job')
    message = (f"Read only this prepared packet: {directory.resolve() / 'prompt.txt'}. "
               'Then return only the required JSON. Do not edit files, run builds, use other tools or delegate.')
    agent = None
    if previous:
        receipt = read(previous/'receipt.json')
        old = read(previous/'request.json')
        if (sha(previous/'request.json') != receipt['requestHash'] or receipt['adapter']!='native'
                or receipt['requested'] != dict(model=request['model'],effort=request['effort'])
                or old['host'] != request['host'] or old['profile'] != request['profile']
                or old['config']['hash'] != request['config']['hash'] or not receipt['agentReference']):
            raise ValueError('Continuation must retain the recorded native worker and exact profile selection')
        agent = receipt['agentReference']
        write(directory/'continuation.json', dict(receipt=str((previous/'receipt.json').resolve()),
              hash=sha(previous/'receipt.json'), agentReference=agent))
    if request['host'] == 'claude':
        claude_environment(request)
        arguments = dict(subagent_type='general-purpose', model=request['model'], effort=request['effort'],
                         description='Modkit '+request['profile']+' proposal', prompt=message)
        if agent:
            arguments['resume'] = agent
        return dict(tool='Agent', arguments=arguments)
    if agent:
        return dict(tool='collaboration.followup_task',arguments=dict(target=agent,message=message))
    return dict(tool='collaboration.spawn_agent', arguments=dict(
        task_name=request['id'], fork_turns='none', model=request['model'], reasoning_effort=request['effort'],
        message=message))


def claude_environment(request):
    effort = os.environ.get('CLAUDE_CODE_EFFORT_LEVEL')
    if effort and effort != request['effort']:
        raise ValueError('CLAUDE_CODE_EFFORT_LEVEL overrides this profile; resolve the conflict explicitly')
    if os.environ.get('CLAUDE_CODE_SUBAGENT_MODEL_FORCE'):
        raise ValueError('CLAUDE_CODE_SUBAGENT_MODEL_FORCE prevents an explicit native profile selection')


def response(data):
    if not isinstance(data, dict) or set(data) != {'status', 'summary', 'items', 'questions'}:
        raise ValueError('Worker response must match the four-field contract')
    if data['status'] not in ('complete', 'escalate') or not isinstance(data['summary'], str) or not data['summary'].strip():
        raise ValueError('Worker needs an explicit status and summary')
    if not isinstance(data['questions'], list) or not all(isinstance(x, str) and x.strip() for x in data['questions']):
        raise ValueError('Questions must be nonempty strings')
    if data['status'] == 'escalate' and not data['questions']:
        raise ValueError('Escalation must preserve the unresolved questions')
    if data['status'] == 'complete' and data['questions']:
        raise ValueError('Unresolved questions require escalation')
    if not isinstance(data['items'], list):
        raise ValueError('Items must be a list')
    ids = set()
    for item in data['items']:
        if not isinstance(item, dict) or set(item) != {'id', 'text'} or not all(isinstance(item[k], str) and item[k].strip() for k in item):
            raise ValueError('Each proposal requires an id and text')
        if item['id'] in ids:
            raise ValueError('Duplicate proposal id')
        ids.add(item['id'])
    return data


def consume(directory, result_path, adapter, agent_id=None, observed=None):
    request = checked(directory)
    data = response(read(result_path))
    if adapter == 'native' and not agent_id:
        raise ValueError('Native results require the returned agent reference')
    if adapter not in ('native', 'cli'):
        raise ValueError('Unknown adapter')
    continuation = None
    if (directory/'continuation.json').exists():
        continuation = read(directory/'continuation.json')
        if (adapter!='native' or continuation['agentReference']!=agent_id
                or sha(Path(continuation['receipt']))!=continuation['hash']):
            raise ValueError('Continuation changed or returned from a different worker')
    if request['expectedIds'] is not None:
        actual = {item['id'] for item in data['items']}
        expected = set(request['expectedIds'])
        if not actual <= expected or data['status']=='complete' and actual != expected:
            raise ValueError('Proposals do not match the declared output ids')
    reported = (observed or {}).get('model')
    requested = request['model']
    if reported and not (reported == requested or reported.startswith(requested + '-') or
                         request['host']=='claude' and requested in {'opus','sonnet','haiku'} and reported.startswith('claude-'+requested+'-')):
        raise ValueError('Provider reported a different model; result requires default assessment')
    if (directory / 'receipt.json').exists():
        raise ValueError('A consumed result is immutable; retain it and prepare a new job')
    saved = directory / 'consumed-response.json'
    if saved.exists():
        raise ValueError('A preserved response already exists; prepare a new job')
    saved.write_bytes(result_path.read_bytes())
    receipt = dict(schema=1, job=request['id'], host=request['host'], profile=request['profile'], adapter=adapter,
                   requested=dict(model=request['model'], effort=request['effort']),
                   providerReported=observed or dict(model=None, effort=None, usage=None),
                   agentReference=agent_id, status=data['status'], nextProfile='default' if data['status']=='escalate' else None,
                   requestHash=sha(directory / 'request.json'), resultHash=sha(saved), resultArtifact=saved.name,
                   continuation=continuation,
                   authority='proposal only; source review and validation gates are unchanged')
    write(directory / 'receipt.json', receipt)
    return receipt


def executable(host):
    found = shutil.which(host)
    if not found:
        raise ValueError('CLI unavailable: ' + host + '; return to default with this evidence')
    path = Path(found)
    if os.name == 'nt' and path.suffix.lower() in {'.cmd', '.bat', '.ps1'}:
        entry = path.parent / 'node_modules/@openai/codex/bin/codex.js'
        node = shutil.which('node')
        if host == 'codex' and entry.is_file() and node:
            return [node, str(entry)]
        raise ValueError('Use a native executable; shell command strings are not supported')
    return [found]


def cli_arguments(request, directory, command):
    if request['host']=='codex':
        return command + ['exec', '--model', request['model'], '-c', 'model_reasoning_effort=' + json.dumps(request['effort']),
                          '--sandbox', 'read-only', '--cd', request['root'], '--json', '--output-schema', str(directory/'schema.json'),
                          '--output-last-message', str(directory/'result.json'), '-']
    return command + ['--print', '--model', request['model'], '--effort', request['effort'],
                      '--output-format', 'json', '--json-schema', json.dumps(SCHEMA), '--tools', '']


def run_cli(directory):
    request = checked(directory)
    if any((directory/name).exists() for name in ('invocation.json','receipt.json','blocked.json','provider-output.txt')):
        raise ValueError('A dispatch attempt already exists; retain it and prepare a new job')
    try:
        if request['host']=='claude':
            claude_environment(request)
            if os.environ.get('CLAUDECODE'):
                raise ValueError('Use the native Agent adapter inside Claude; nested CLI sessions are not supported')
        command = executable(request['host'])
        probe = subprocess.run(command + ['--version'], capture_output=True, text=True, check=True, timeout=30)
        if request['minimum_cli_version'] and version(probe.stdout) < version(request['minimum_cli_version']):
            raise ValueError('Installed CLI is below the profile minimum; use a capable native host or return to default')
        args = cli_arguments(request, directory, command)
        write(directory/'invocation.json', dict(arguments=args, version=probe.stdout.strip()))
        result = subprocess.run(args, input=(directory/'prompt.txt').read_text(encoding='utf-8'), cwd=request['root'],
                                text=True, encoding='utf-8', capture_output=True, check=False, timeout=600)
        (directory/'provider-output.txt').write_text(result.stdout, encoding='utf-8')
        (directory/'provider-error.txt').write_text(result.stderr, encoding='utf-8')
        if result.returncode:
            raise ValueError('Worker CLI failed; inspect provider-error.txt; no automatic fallback was launched')
        observed = dict(model=None, effort=None, usage=None)
        if request['host']=='claude':
            outer = json.loads(result.stdout)
            if outer.get('is_error'):
                raise ValueError('Claude reported an error')
            write(directory/'result.json', outer.get('structured_output') or json.loads(outer['result']))
            models = list(outer.get('modelUsage', {}))
            observed.update(model=models[0] if len(models)==1 else None,
                            usage={k:outer[k] for k in ('usage','modelUsage','total_cost_usd') if k in outer})
        else:
            events = [json.loads(line) for line in result.stdout.splitlines() if line.strip()]
            observed['usage'] = [e['usage'] for e in events if e.get('type')=='turn.completed' and 'usage' in e]
        return consume(directory, directory/'result.json', 'cli', observed=observed)
    except (ValueError, OSError, KeyError, TypeError, AttributeError, subprocess.CalledProcessError, subprocess.TimeoutExpired) as error:
        write(directory/'blocked.json', dict(status='blocked', reason=str(error), nextProfile='default', automaticRetry=False))
        raise


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('action', choices=['prepare','native-request','run','consume'])
    parser.add_argument('--root', type=Path, default=Path.cwd())
    parser.add_argument('--profiles', type=Path, default=Path(os.environ.get('MODKIT_MODEL_PROFILES', Path.home()/'.config/modkit/model-profiles.json')))
    parser.add_argument('--host', choices=['codex','claude'])
    parser.add_argument('--profile', choices=sorted(PROFILES))
    parser.add_argument('--job', type=Path)
    parser.add_argument('--dispatch', type=Path, required=True)
    parser.add_argument('--result', type=Path)
    parser.add_argument('--agent-id')
    parser.add_argument('--continue-from', type=Path)
    args = parser.parse_args()
    directory = args.dispatch.resolve()
    if args.action=='prepare':
        if not args.job or not args.host or not args.profile:
            parser.error('prepare requires --job, --host and --profile')
        r = prepare(args.root,args.profiles,args.host,args.profile,args.job,args.dispatch)
        print(json.dumps({k:r[k] for k in ('id','host','profile','model','effort')}))
    elif args.action=='native-request':
        print(json.dumps(native_request(directory,args.continue_from),indent=2))
    elif args.action=='run':
        print(json.dumps(run_cli(directory)))
    else:
        if not args.result:
            parser.error('consume requires --result and --agent-id for the native bridge')
        print(json.dumps(consume(directory,args.result,'native',args.agent_id)))


if __name__=='__main__':
    try:
        main()
    except (ValueError, OSError, KeyError, TypeError) as error:
        print('FAIL: '+str(error),file=sys.stderr)
        raise SystemExit(1)
