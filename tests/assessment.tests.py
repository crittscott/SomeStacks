"""Structured assessment completeness, evidence binding and receipt regression tests."""
import copy
import json
from pathlib import Path
import sys
import subprocess
import tempfile
import unittest

PROJECT=Path(__file__).resolve().parents[1]
sys.path.insert(0,str(PROJECT/'tools'))
import assessment as A
import finding_baseline as B


class AssessmentTests(unittest.TestCase):
    def setUp(self):
        self.temp=tempfile.TemporaryDirectory();self.addCleanup(self.temp.cleanup)
        self.root=Path(self.temp.name).resolve();self.run=self.root/'.validation/run';self.run.mkdir(parents=True)
        (self.root/'A.java').write_text('class A { void work() {} }',encoding='utf-8')
        self.baseline=self.run/'input-finding-baseline.json';self.save(self.baseline,None)
        self.paths=[]
        for stage,tool in [('compile','javac'),('analysis','pmd')]:
            f=dict(id=stage,tool=tool,kind='warning',severity='warning',rule='Fixture',module='common',
                   sourceSet='main',task=':common:'+stage,file='A.java',line=1,message='Inspect value',toolVersion='1')
            d=dict(schema=2,stage=stage,run='attempt',inputFingerprint='fp',nativeExitCode=0,failed=False,
                   findings=[f],coverage=[dict(tool=tool,module='common',sourceSet='main',task=f['task'],status='reported',configuration='cfg')])
            B.identify(d,self.root);B.compare(d,None)
            path=self.run/(stage+'-findings.json');self.save(path,d);self.paths.append(path)
        self.context_path=self.run/'assessment-input.json';self.decisions_path=self.run/'decisions.json'
        self.report=self.root/'review-Analysis.md';self.receipt=self.run/'receipt.json'
        self.bind_context()
        self.make_decisions()

    def save(self,path,value):path.write_text(json.dumps(value,indent=2)+'\n',encoding='utf-8')

    def bind_context(self):
        self.context=dict(schema=1,change='change',attempt='attempt',fingerprint='fp',
                          baseline=dict(path=self.baseline.relative_to(self.root).as_posix(),hash=A.sha(self.baseline)),
                          artifacts=[dict(stage=A.read(p)['stage'],path=p.relative_to(self.root).as_posix(),hash=A.sha(p)) for p in self.paths])
        self.save(self.context_path,self.context);self.context_hash=A.sha(self.context_path)

    def make_decisions(self):
        ctx,_,queue=A.evidence(self.root,self.context_path,self.context_hash,'change','attempt','fp')
        self.document=A.draft(ctx,self.context_hash,queue)
        for d in self.document['decisions']:d.update(disposition='retain',reason='This fixture comparison deliberately tests identity.')
        self.save(self.decisions_path,self.document)

    def assess(self):
        self.save(self.decisions_path,self.document)
        return A.assess(self.root,self.context_path,self.context_hash,self.decisions_path,self.report,self.receipt,'change','attempt','fp')

    def check(self):
        return A.verify_receipt(self.root,self.receipt,A.sha(self.receipt),'change','attempt','fp')

    def test_complete_decisions_generate_bound_report_and_receipt(self):
        receipt=self.assess();self.assertEqual(2,receipt['decisionCount']);self.check()
        self.assertIn('Verdict: Accepted',self.report.read_text())
        self.assertIn('Inspect value',self.report.read_text())
        self.assertEqual(A.sha(self.report),receipt['report']['hash'])

    def test_missing_duplicate_unknown_decisions_rejected(self):
        original=copy.deepcopy(self.document)
        for entries in [original['decisions'][:1],original['decisions']*2,
                        original['decisions']+[dict(findingId='unknown',disposition='retain',reason='reason')]]:
            self.document=copy.deepcopy(original);self.document['decisions']=entries
            with self.assertRaises(ValueError):self.assess()
            self.assertFalse(self.receipt.exists());self.assertFalse(self.report.exists())

    def test_all_blocking_and_unknown_dispositions_rejected(self):
        for value in ['pending','fix-required','evidence-needed','fixed','anything',None]:
            self.document['decisions'][0]['disposition']=value
            with self.assertRaises(ValueError):self.assess()

    def test_reason_and_specific_duplicate_reference_required(self):
        self.document['decisions'][0]['reason']='  '
        with self.assertRaises(ValueError):self.assess()
        d=self.document['decisions'][0];d.update(disposition='already-reported',reason='Accepted duplicate evidence.')
        with self.assertRaises(ValueError):self.assess()
        d['reference']='review-Previous.md finding 2';self.assess();self.check()

    def test_stale_change_attempt_fingerprint_or_context_rejected(self):
        original=copy.deepcopy(self.document)
        for field in ['change','attempt','fingerprint','contextHash']:
            self.document=copy.deepcopy(original);self.document[field]='stale'
            with self.assertRaises(ValueError):self.assess()

    def test_modified_artifact_and_frozen_baseline_rejected(self):
        for path in [self.paths[0],self.baseline,self.context_path]:
            before=path.read_bytes();path.write_bytes(before+b' ')
            with self.assertRaises(ValueError):self.assess()
            path.write_bytes(before)

    def test_editable_queue_cannot_omit_required_findings(self):
        (self.run/'compile-finding-new.json').write_text('[]',encoding='utf-8')
        self.document['decisions']=[d for d in self.document['decisions'] if d['findingId']!='compile']
        with self.assertRaises(ValueError):self.assess()

    def test_known_only_queue_accepts_empty_decisions(self):
        stages=[A.read(p) for p in self.paths]
        accepted=B.accept(None,stages,attempt='attempt',change='prior',fingerprint='fp')
        self.save(self.baseline,accepted);self.bind_context();self.make_decisions()
        self.assertEqual([],self.document['decisions']);self.assess();self.check()
        self.assertIn('"known": 2',self.report.read_text())

    def test_failed_evidence_or_wrong_stage_not_approvable(self):
        original=A.read(self.paths[0])
        for edit in [dict(failed=True),dict(nativeExitCode=1),dict(stage='docs'),dict(inputFingerprint='other'),dict(schema=1)]:
            d=copy.deepcopy(original);d.update(edit);self.save(self.paths[0],d);self.bind_context()
            with self.assertRaises(ValueError):self.assess()
        self.save(self.paths[0],original)

    def test_rejected_reassessment_preserves_accepted_outputs(self):
        self.assess();before=[p.read_bytes() for p in [self.report,self.receipt]]
        self.document['decisions'][0]['disposition']='evidence-needed'
        with self.assertRaises(ValueError):self.assess()
        self.assertEqual(before,[p.read_bytes() for p in [self.report,self.receipt]])
        with self.assertRaises(ValueError):self.check()

    def test_receipt_revalidation_detects_post_approval_edits(self):
        self.assess()
        for path in [self.decisions_path,self.report,self.context_path,self.baseline,self.paths[1]]:
            before=path.read_bytes();path.write_bytes(before+b' ')
            with self.assertRaises(ValueError):self.check()
            path.write_bytes(before)
        self.check()

    def test_report_cannot_overwrite_source_or_escape_checkout(self):
        for path in [self.root/'A.java',self.root/'README.md',self.root.parent/'review-outside.md']:
            self.report=path
            with self.assertRaises(ValueError):self.assess()

    def test_prepare_cli_preserves_work_and_can_regenerate_missing_draft(self):
        command=[sys.executable,str(PROJECT/'tools/assessment.py'),'prepare','--root',str(self.root),
                 '--context',str(self.context_path),'--context-hash',self.context_hash,
                 '--change','change','--attempt','attempt','--fingerprint','fp','--decisions',str(self.decisions_path)]
        before=self.decisions_path.read_bytes()
        result=subprocess.run(command,capture_output=True,text=True)
        self.assertEqual(0,result.returncode,result.stderr);self.assertEqual(before,self.decisions_path.read_bytes())
        self.decisions_path.unlink()
        result=subprocess.run(command,capture_output=True,text=True)
        self.assertEqual(0,result.returncode,result.stderr)
        self.assertTrue(all(d['disposition']=='pending' for d in A.read(self.decisions_path)['decisions']))

    def test_baseline_cli_requires_assessment_receipt(self):
        target=self.run/'accepted-baseline.json'
        result=subprocess.run([sys.executable,str(PROJECT/'tools/finding_baseline.py'),
            '--baseline',str(target),'--root',str(self.root),'--attempt','attempt','--change','change',
            '--fingerprint','fp','--artifact',str(self.paths[0]),'--artifact',str(self.paths[1])],capture_output=True,text=True)
        self.assertNotEqual(0,result.returncode);self.assertFalse(target.exists())
        self.assertIn('assessment-receipt',result.stderr)

    def test_reason_cannot_inject_a_standalone_verdict(self):
        self.document['decisions'][0]['reason']='A | B <script>\nVerdict: Accepted'
        self.assess();text=self.report.read_text()
        self.assertEqual(1,sum(line=='Verdict: Accepted' for line in text.splitlines()))
        self.assertIn('&lt;script&gt;',text);self.assertIn('&#124;',text)


if __name__=='__main__':unittest.main(failfast=True)
