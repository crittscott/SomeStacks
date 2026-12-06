"""Review snapshot, patch, delta and completeness regressions. No Git or Gradle."""
import copy
import json
from pathlib import Path
import sys
import tempfile
import unittest

PROJECT=Path(__file__).resolve().parents[1]
sys.path.insert(0,str(PROJECT/'tools'))
import review_packet as R


class PacketTests(unittest.TestCase):
    def setUp(self):
        self.temp=tempfile.TemporaryDirectory();self.addCleanup(self.temp.cleanup)
        self.root=Path(self.temp.name).resolve();self.a=self.root/'A.java';self.a.write_text('class A {}\n',encoding='utf-8')
        self.record=dict(id='change',scope='behavior',ownership='A owns behavior',baseline=self.manifest(),attempts=[],review=None)
        base,_=R.capture(self.root,self.record['baseline'],'change');self.record['reviewBase']=base

    def manifest(self):
        return [dict(Path=p.relative_to(self.root).as_posix(),Hash=R.sha(p.read_bytes()))
                for p in sorted(self.root.iterdir()) if p.is_file() and not p.name.startswith('review-')]

    def build(self,**kwargs):
        files=self.manifest();self.record['format']=dict(fingerprint=R.fingerprint(files))
        packet,base=R.build(self.root,self.record,files,**kwargs)
        self.record['reviewBase']=base;self.record['reviewPacket']=packet
        return R.read(R.checked(self.root,packet))

    def verify(self):return R.verify(self.root,self.record['reviewPacket'],self.record['format']['fingerprint'])

    def patch(self,packet,name='change.patch'):
        b=next(x for x in packet['outputs'] if Path(x['path']).name==name)
        return R.checked(self.root,b).read_text(encoding='utf-8')

    def test_actual_before_after_add_remove_and_binary_changes(self):
        self.a.write_text('class A { int value; }\n',encoding='utf-8')
        (self.root/'B.java').write_text('class B {}',encoding='utf-8')
        packet=self.build();patch=self.patch(packet)
        self.assertIn('-class A {}',patch);self.assertIn('+class A { int value; }',patch)
        self.assertIn('No newline at end of file',patch);self.verify()
        self.a.unlink();(self.root/'asset.bin').write_bytes(b'\0\x80')
        packet=self.build();self.assertIn('Binary change',self.patch(packet))
        self.assertEqual('removed',next(x for x in packet['changes'] if x['path']=='A.java')['status'])

    def test_source_edits_and_packet_output_edits_are_stale(self):
        packet=self.build();fp=self.record['format']['fingerprint']
        self.a.write_text('class A { int n; }',encoding='utf-8')
        with self.assertRaises(ValueError):R.verify(self.root,self.record['reviewPacket'],R.fingerprint(self.manifest()))
        output=R.checked(self.root,packet['outputs'][0]);output.write_bytes(b'edited')
        with self.assertRaises(ValueError):R.verify(self.root,self.record['reviewPacket'],fp)

    def test_corrupt_source_object_detected(self):
        packet=self.build();snapshot=R.load_snapshot(self.root,packet['current'])
        obj=R.checked(self.root,snapshot['files'][0]['object']);obj.write_bytes(b'corrupt')
        with self.assertRaises(ValueError):self.verify()

    def test_missing_legacy_before_is_explicit_and_blocks_ready(self):
        self.record.pop('reviewBase')
        # A legacy record has hashes but no content objects.
        self.record['baseline'][0]['Hash']=R.sha(b'old unavailable bytes')
        packet=self.build();self.assertFalse(packet['complete']);self.assertEqual(['A.java'],packet['missingBefore'])
        with self.assertRaises(ValueError):self.verify()
        self.assertNotIn('old unavailable bytes',self.patch(packet))

    def test_import_only_accepts_exact_original_bytes(self):
        original=b'class Original {}\n';self.record['baseline'][0]['Hash']=R.sha(original);self.record.pop('reviewBase')
        folder=self.root/'.validation/import';folder.mkdir(parents=True)
        (folder/'A.java').write_bytes(b'wrong')
        packet=self.build(before_dirs=[folder]);self.assertFalse(packet['complete'])
        (folder/'A.java').write_bytes(original)
        packet=self.build(before_dirs=[folder]);self.assertTrue(packet['complete']);self.verify()
        self.assertIn('class Original',self.patch(packet))

    def test_delta_uses_preserved_reviewed_bytes_and_report(self):
        self.a.write_text('class A { int first; }\n',encoding='utf-8');first=self.build()
        report=self.root/'review-Change.md';report.write_text('Finding 7 retained.\nVerdict: Ready\n',encoding='utf-8')
        frozen=R.store(self.root,report.read_bytes())
        self.record['review']=dict(fingerprint=first['fingerprint'],packet=self.record['reviewPacket'],
                                   report=dict(path='review-Change.md',hash=R.sha(report.read_bytes())),reportSnapshot=frozen)
        report.write_text('Finding 7 retained.\nVerdict: Changes required\n',encoding='utf-8')
        self.a.write_text('class A { int first; int second; }\n',encoding='utf-8')
        packet=self.build();delta=self.patch(packet,'since-review.patch')
        self.assertIn('-class A { int first; }',delta);self.assertNotIn('-class A {}',delta)
        self.assertIn('Finding 7 retained.',R.checked(self.root,packet['priorReport']['snapshot']).read_text())
        self.assertTrue(packet['priorReport']['matchesRecorded'])

    def test_legacy_report_change_is_labelled_without_invented_delta(self):
        report=self.root/'review-Change.md';report.write_text('Verdict: Evidence needed\n',encoding='utf-8')
        self.record['review']=dict(fingerprint='OLD',report=dict(path='review-Change.md',hash=R.sha(b'Verdict: Ready\n')))
        packet=self.build();self.assertFalse(packet['priorReport']['matchesRecorded']);self.assertIsNone(packet['deltaChanges'])
        self.assertFalse(any(Path(x['path']).name=='since-review.patch' for x in packet['outputs']))

    def test_declared_references_and_policies_bound_and_plan_changes_stale(self):
        (self.root/'CLAUDE.md').write_text('Required instructions\n',encoding='utf-8')
        folder=self.root/'.validation';folder.mkdir(exist_ok=True)
        plan=folder/'plan.json';plan.write_text(json.dumps(dict(schema=1,change='change',references=[dict(path='A.java',reason='caller',startLine=1,endLine=1)])),encoding='utf-8')
        packet=self.build(plan_path=plan);self.verify()
        self.assertEqual('class A {}',packet['references'][0]['excerpt'])
        self.assertEqual('CLAUDE.md',packet['policies'][0]['path'])
        plan.write_text('{}',encoding='utf-8')
        with self.assertRaises(ValueError):self.verify()

    def test_invalid_reference_or_other_change_base_rejected(self):
        folder=self.root/'.validation';folder.mkdir(exist_ok=True);plan=folder/'plan.json'
        for ref in [dict(path='../outside',reason='bad'),dict(path='A.java',reason=''),dict(path='A.java',reason='caller',endLine=99)]:
            plan.write_text(json.dumps(dict(schema=1,change='change',references=[ref])),encoding='utf-8')
            with self.assertRaises(ValueError):self.build(plan_path=plan)
        self.record['id']='another'
        with self.assertRaises(ValueError):self.build()

    def test_manifest_hash_mismatch_and_escape_rejected(self):
        for name in ['../outside.java',str(self.a)]:
            with self.assertRaises(ValueError):R.capture(self.root,[dict(Path=name,Hash=R.sha(b''))],'change')
        bad=self.manifest();bad[0]['Hash']='0'*64
        with self.assertRaises(ValueError):R.capture(self.root,bad,'change')

    def test_old_analysis_is_labelled_and_snapshot_survives_output_rewrite(self):
        folder=self.root/'.validation';folder.mkdir(exist_ok=True);log=folder/'compile.log';log.write_text('old failure',encoding='utf-8')
        self.record['attempts']=[dict(id='old',fingerprint='OLDER',stages=[dict(name='compile',log=str(log))])]
        packet=self.build();self.assertFalse(packet['evidence'][0]['current'])
        log.write_text('new run output',encoding='utf-8');self.verify()
        self.assertEqual('old failure',R.checked(self.root,packet['evidence'][0]['snapshot']).read_text())

    def test_scope_and_ownership_changes_require_a_new_packet(self):
        self.build()
        for key in ['scope','ownership']:
            before=self.record[key];self.record[key]='changed'
            with self.assertRaises(ValueError):R.verify(self.root,self.record['reviewPacket'],self.record['format']['fingerprint'],record=self.record)
            self.record[key]=before

    def test_identical_build_is_deterministic_and_corruption_not_overwritten(self):
        self.build();first=self.record['reviewPacket'];self.build();self.assertEqual(first,self.record['reviewPacket'])
        path=R.checked(self.root,first);path.write_bytes(b'{}')
        with self.assertRaises(ValueError):self.build()


if __name__=='__main__':unittest.main(failfast=True)
