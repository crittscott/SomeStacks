"""Profile/adapter contracts with fake providers; no model requests, Git or Gradle."""
import importlib.util
import json
from pathlib import Path
import sys
import tempfile
import unittest
from unittest.mock import patch

spec = importlib.util.spec_from_file_location('dispatch', Path(__file__).resolve().parents[1]/'tools/model_dispatch.py')
D = importlib.util.module_from_spec(spec)
spec.loader.exec_module(D)


class DispatchTests(unittest.TestCase):
    def setUp(self):
        directory = Path(__file__).resolve().parents[1]/'tmp/model-dispatch-tests'
        directory.mkdir(parents=True, exist_ok=True)
        self.tmp = tempfile.TemporaryDirectory(dir=directory)
        self.addCleanup(self.tmp.cleanup)
        self.root = Path(self.tmp.name).resolve()
        self.config = self.root/'profiles.json'
        self.settings = dict(schema=1,hosts={
            'codex': {'default': {'model':'codex-default','effort':'high'}, 'low': {'model':'codex-low','effort':'medium'}},
            'claude': {'default': {'model':'opus','effort':'medium'}, 'low': {'model':'sonnet','effort':'medium'}}})
        D.write(self.config,self.settings)
        (self.root/'source.java').write_text('class Source {\n int value() { return 1; }\n}\n')
        self.serial = 0

    def prepare(self,host='codex',profile='low',**changes):
        self.serial+=1
        job=dict(id='job_'+str(self.serial),kind='documentation-draft',objective='Draft a comment',
                 requirements=['Return one proposal with id value; do not change behavior'],expectedIds=['value'],
                 evidence=[dict(path='source.java',reason='Exact source',startLine=1,endLine=3)])
        job.update(changes)
        job_path=self.root/('job_'+str(self.serial)+'.json');D.write(job_path,job)
        directory=self.root/'.validation'/('job_'+str(self.serial))
        request=D.prepare(self.root,self.config,host,profile,job_path,directory)
        return directory,request

    def result(self,directory,status='complete'):
        p=directory/'worker.json'
        D.write(p,dict(status=status,summary='A bounded proposal',items=[dict(id='value',text='/** Returns the fixture value. */')],
                       questions=['Which caller contract applies?'] if status=='escalate' else []))
        return p

    def fake(self):
        p=self.root/'fake.py'
        p.write_text('''import sys,json,pathlib
args=sys.argv[1:]
if args==['--version']:
 print('fixture 0.200.0');raise SystemExit(0)
root=pathlib.Path(__file__).parent
with (root/'calls.jsonl').open('a') as f:f.write(json.dumps(args)+'\\n')
prompt=sys.stdin.read()
assert 'class Source' in prompt
result={'status':'complete','summary':'Drafted','items':[{'id':'value','text':'/** Fixture value. */'}],'questions':[]}
if '--print' in args:
 print(json.dumps({'type':'result','structured_output':result,'modelUsage':{'claude-sonnet-fixture':{'inputTokens':12}},'total_cost_usd':0.01}))
else:
 pathlib.Path(args[args.index('--output-last-message')+1]).write_text(json.dumps(result))
 print(json.dumps({'type':'turn.completed','usage':{'input_tokens':12,'output_tokens':8}}))
''')
        return [sys.executable,str(p)]

    def test_exact_two_profiles_and_efforts(self):
        for host in ['codex','claude']:
            for profile in ['default','low']:
                with self.subTest(host=host,profile=profile):
                    directory,r=self.prepare(host,profile)
                    self.assertEqual(r['model'],self.settings['hosts'][host][profile]['model'])
                    self.assertEqual(r['effort'],self.settings['hosts'][host][profile]['effort'])
        self.settings['hosts']['codex']['extra']={'model':'third','effort':'low'}
        with self.assertRaises(ValueError):D.selection(self.settings,'codex','low')

    def test_missing_model_or_effort_and_unsupported_settings(self):
        for key,value in [('model',''),('effort',None),('effort','automatic')]:
            config=json.loads(json.dumps(self.settings));config['hosts']['codex']['low'][key]=value
            with self.subTest(key=key,value=value),self.assertRaises(ValueError):D.selection(config,'codex','low')

    def test_low_cannot_authorize_programming_or_source_review(self):
        for kind in ['implementation','diagnosis','source-review','design']:
            with self.subTest(kind=kind),self.assertRaises(ValueError):self.prepare(kind=kind)
        self.prepare(profile='default',kind='source-review')

    def test_evidence_escape_binary_cache_and_ranges(self):
        for evidence in [[dict(path='../escape.java',reason='x')], [dict(path='source.java',reason='x',startLine=0)],
                         [dict(path='source.java',reason='')]]:
            with self.subTest(evidence=evidence),self.assertRaises(ValueError):self.prepare(evidence=evidence)
        for name in ['.gradle/cache.java','dependency.jar']:
            p=self.root/name;p.parent.mkdir(exist_ok=True);p.write_text('fixture')
            with self.assertRaises(ValueError):self.prepare(evidence=[dict(path=name,reason='x')])

    def test_packet_budget_and_reused_directories(self):
        with self.assertRaises(ValueError):self.prepare(objective='x'*100001)
        directory,_=self.prepare()
        with self.assertRaises(ValueError):D.prepare(self.root,self.config,'codex','low',self.root/'job_2.json',directory)

    def test_native_arguments_have_explicit_model_effort_and_no_history(self):
        directory,r=self.prepare();call=D.native_request(directory)
        self.assertEqual(call['tool'],'collaboration.spawn_agent')
        self.assertEqual(call['arguments']['model'],r['model'])
        self.assertEqual(call['arguments']['reasoning_effort'],'medium')
        self.assertEqual(call['arguments']['fork_turns'],'none')
        directory,_=self.prepare(host='claude')
        call=D.native_request(directory)
        self.assertEqual(call['tool'],'Agent')
        self.assertEqual(call['arguments']['model'],'sonnet')
        self.assertEqual(call['arguments']['effort'],'medium')

    def test_claude_higher_priority_effort_and_forced_model_are_visible_conflicts(self):
        directory,_=self.prepare(host='claude')
        for values in [{'CLAUDE_CODE_EFFORT_LEVEL':'high'},{'CLAUDE_CODE_SUBAGENT_MODEL_FORCE':'1'}]:
            with self.subTest(values=values),patch.dict(D.os.environ,values),self.assertRaises(ValueError):D.native_request(directory)
        with patch.dict(D.os.environ,{'CLAUDECODE':'1'}),self.assertRaises(ValueError):D.run_cli(directory)
        self.assertFalse((directory/'invocation.json').exists())

    def test_mutated_inputs_profiles_prompt_schema_and_request_rejected(self):
        for target in ['source','config','prompt','schema','request']:
            with self.subTest(target=target):
                directory,_=self.prepare();p={'source':self.root/'source.java','config':self.config,
                    'prompt':directory/'prompt.txt','schema':directory/'schema.json','request':directory/'request.json'}[target]
                before=p.read_bytes();p.write_bytes(before+b' ')
                with self.assertRaises(ValueError):D.checked(directory)
                p.write_bytes(before)

    def test_native_receipt_reports_unknown_backend_and_no_approval(self):
        directory,_=self.prepare();r=D.consume(directory,self.result(directory),'native','/root/job_1')
        self.assertEqual(r['requested'],dict(model='codex-low',effort='medium'))
        self.assertIsNone(r['providerReported']['model']);self.assertIsNone(r['providerReported']['effort'])
        self.assertIn('proposal only',r['authority'])
        with self.assertRaises(ValueError):D.consume(directory,self.result(directory),'native','/root/job_1')

    def test_escalation_preserves_proposals_questions_and_goes_directly_to_default(self):
        directory,_=self.prepare();p=self.result(directory,'escalate');r=D.consume(directory,p,'native','agent')
        self.assertEqual(r['status'],'escalate');self.assertEqual(r['nextProfile'],'default')
        self.assertEqual(len(D.read(p)['items']),1);self.assertTrue(D.read(p)['questions'])

    def test_external_response_reuse_does_not_erase_consumed_proposals(self):
        directory,_=self.prepare();p=self.result(directory,'escalate');original=p.read_bytes()
        receipt=D.consume(directory,p,'native','agent')
        p.write_bytes(b'overwritten by next job')
        saved=directory/receipt['resultArtifact']
        self.assertEqual(saved.read_bytes(),original);self.assertEqual(D.sha(saved),receipt['resultHash'])
        self.assertTrue(D.read(saved)['questions'])

    def test_unicode_cli_packet_and_transcripts_under_legacy_default_encoding(self):
        (self.root/'source.java').write_text('class Source { // Ελληνικά 中文\n int value() { return 1; }\n}\n',encoding='utf-8')
        directory,_=self.prepare(host='claude');command=self.fake();provider=Path(command[-1])
        text=provider.read_text(encoding='utf-8').replace("args=sys.argv[1:]", "sys.stdin.reconfigure(encoding='utf-8');sys.stdout.reconfigure(encoding='utf-8');sys.stderr.reconfigure(encoding='utf-8')\nargs=sys.argv[1:]")
        text=text.replace("assert 'class Source' in prompt", "assert 'Ελληνικά 中文' in prompt")
        text=text.replace("'summary':'Drafted'", "'summary':'Ελληνικά 中文'")
        text=text.replace("'total_cost_usd':0.01}))", "'total_cost_usd':0.01},ensure_ascii=False))\n print('Ελληνικά 中文',file=sys.stderr)")
        provider.write_text(text,encoding='utf-8')
        original_read,original_write=Path.read_text,Path.write_text
        def legacy_read(path,encoding=None,**kw):return original_read(path,encoding=encoding or 'cp1252',**kw)
        def legacy_write(path,data,encoding=None,**kw):return original_write(path,data,encoding=encoding or 'cp1252',**kw)
        with patch.object(Path,'read_text',legacy_read),patch.object(Path,'write_text',legacy_write),patch.object(D,'executable',return_value=command):
            receipt=D.run_cli(directory)
        self.assertEqual(D.read(directory/receipt['resultArtifact'])['summary'],'Ελληνικά 中文')
        self.assertIn('Ελληνικά 中文',(directory/'provider-output.txt').read_text(encoding='utf-8'))
        self.assertIn('Ελληνικά 中文',(directory/'provider-error.txt').read_text(encoding='utf-8'))

    def test_continuation_reuses_only_the_recorded_worker_selection(self):
        old,_=self.prepare(profile='default',kind='source-review')
        D.consume(old,self.result(old),'native','/root/reviewer')
        (self.root/'source.java').write_text('class Source {\n int value() { return 2; }\n}\n')
        current,_=self.prepare(profile='default',kind='source-review',evidence=[dict(path='source.java',reason='Corrected source')])
        call=D.native_request(current,old)
        self.assertEqual(call['tool'],'collaboration.followup_task')
        self.assertEqual(call['arguments']['target'],'/root/reviewer')
        with self.assertRaises(ValueError):D.consume(current,self.result(current),'native','wrong-worker')
        D.consume(current,self.result(current),'native','/root/reviewer')
        low,_=self.prepare()
        with self.assertRaises(ValueError):D.native_request(low,old)

    def test_bad_or_out_of_scope_worker_output_rejected(self):
        directory,_=self.prepare();p=self.result(directory)
        for edit in [dict(status='accepted'),dict(questions=['unresolved']),dict(items=[dict(id='outside',text='x')]),dict(items=[])]:
            data=D.read(self.result(directory));data.update(edit);D.write(p,data)
            with self.subTest(edit=edit),self.assertRaises(ValueError):D.consume(directory,p,'native','agent')

    def test_provider_model_mismatch_is_not_low_success(self):
        directory,_=self.prepare(host='claude')
        with self.assertRaises(ValueError):D.consume(directory,self.result(directory),'cli',observed=dict(model='claude-opus-fixture'))
        self.assertFalse((directory/'receipt.json').exists())

    def test_cli_codex_supplies_model_effort_stdin_and_readonly(self):
        directory,_=self.prepare()
        with patch.object(D,'executable',return_value=self.fake()):r=D.run_cli(directory)
        args=json.loads((self.root/'calls.jsonl').read_text())
        self.assertEqual(args[args.index('--model')+1],'codex-low')
        self.assertEqual(args[args.index('-c')+1],'model_reasoning_effort="medium"')
        self.assertEqual(args[args.index('--sandbox')+1],'read-only')
        self.assertEqual(args[-1],'-');self.assertIsNone(r['providerReported']['model'])
        with patch.object(D,'executable',side_effect=AssertionError('Must not relaunch')),self.assertRaises(ValueError):D.run_cli(directory)

    def test_cli_claude_supplies_model_effort_and_captures_provider_usage(self):
        directory,_=self.prepare(host='claude')
        with patch.object(D,'executable',return_value=self.fake()):r=D.run_cli(directory)
        args=json.loads((self.root/'calls.jsonl').read_text())
        self.assertEqual(args[args.index('--model')+1],'sonnet');self.assertEqual(args[args.index('--effort')+1],'medium')
        self.assertEqual(args[args.index('--tools')+1],'')
        self.assertEqual(r['providerReported']['model'],'claude-sonnet-fixture');self.assertIsNone(r['providerReported']['effort'])
        self.assertEqual(r['providerReported']['usage']['total_cost_usd'],0.01)

    def test_old_cli_is_blocked_before_a_model_request(self):
        self.settings['hosts']['codex']['low']['minimum_cli_version']='0.999.0';D.write(self.config,self.settings)
        directory,_=self.prepare()
        with patch.object(D,'executable',return_value=self.fake()),self.assertRaises(ValueError):D.run_cli(directory)
        self.assertFalse((self.root/'calls.jsonl').exists());self.assertFalse((directory/'invocation.json').exists())
        blocked=D.read(directory/'blocked.json');self.assertEqual(blocked['nextProfile'],'default');self.assertFalse(blocked['automaticRetry'])

    def test_missing_cli_is_a_recorded_blocker(self):
        directory,_=self.prepare()
        with patch.object(D,'executable',side_effect=ValueError('Unavailable')),self.assertRaises(ValueError):D.run_cli(directory)
        self.assertTrue((directory/'blocked.json').exists());self.assertFalse((directory/'receipt.json').exists())

    def test_invalid_provider_response_is_preserved_and_blocked(self):
        directory,_=self.prepare(host='claude');command=self.fake();p=Path(command[-1])
        p.write_text(p.read_text().replace("'structured_output':result", "'unused':result"))
        with patch.object(D,'executable',return_value=command),self.assertRaises((ValueError,KeyError)):D.run_cli(directory)
        self.assertTrue((directory/'provider-output.txt').exists());self.assertTrue((directory/'blocked.json').exists())
        self.assertFalse((directory/'receipt.json').exists())


if __name__=='__main__':unittest.main()
