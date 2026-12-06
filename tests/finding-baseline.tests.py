"""Coverage, identity and acceptance regression tests; no Gradle or game dependencies."""
import copy
import importlib.util
import json
from pathlib import Path
import sys
import tempfile
import unittest

PROJECT = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(PROJECT/'tools'))
import finding_baseline as B


class BaselineTests(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.addCleanup(self.temp.cleanup)
        self.root = Path(self.temp.name).resolve()
        self.file = self.root/'src/A.java'
        self.file.parent.mkdir()
        self.file.write_text('class A {\n void work() {}\n}\n', encoding='utf-8')

    def finding(self, tool='pmd', **extra):
        f = dict(id='one', tool=tool, kind='warning', severity='warning', rule='Rule',
                 module='common', sourceSet='main', task=':common:pmdMain',
                 file='src/A.java', line=2, message='Metric 17', toolVersion='1')
        f.update(extra)
        return f

    def data(self, findings=None, stage='analysis', status='reported', failed=False):
        fs = findings if findings is not None else [self.finding()]
        coverage = [dict(tool=f.get('tool'), module=f.get('module'), sourceSet=f.get('sourceSet'),
                         task=f.get('task'), mode=f.get('mode'), status=status, configuration='options-v1')
                    for f in (fs or [self.finding()])]
        return B.identify(dict(schema=2, stage=stage, run='attempt', inputFingerprint='fp',
                               nativeExitCode=1 if failed else 0, failed=failed,
                               findings=copy.deepcopy(fs), coverage=coverage), self.root)

    def baseline(self, data):
        other = self.data([], stage='compile' if data['stage']=='analysis' else 'analysis')
        return B.accept(None, [copy.deepcopy(data), other], attempt='attempt', change='change', fingerprint='fp')

    def test_line_shifts_comments_and_formatting_stay_known(self):
        before=self.data(); base=self.baseline(before)
        self.file.write_text('// explanation\n\nclass A {\n\n void  work( ) { }\n}\n', encoding='utf-8')
        current=self.data([self.finding(line=5)])
        self.assertEqual(1,B.compare(current,base)['counts']['known'])

    def test_different_message_and_configuration_are_changed(self):
        base=self.baseline(self.data())
        current=self.data([self.finding(message='Metric 18')])
        self.assertEqual(1,B.compare(current,base)['counts']['changed'])
        current=self.data();current['coverage'][0]['configuration']='options-v2'
        B.identify(current,self.root)
        self.assertEqual(1,B.compare(current,base)['counts']['changed'])

    def test_new_copy_and_context_are_not_hidden(self):
        base=self.baseline(self.data())
        current=self.data([self.finding(),self.finding(id='two')])
        self.assertEqual({'known':1,'new':1}, {k:B.compare(current,base)['counts'][k] for k in ('known','new')})
        current=self.data([self.finding(module='fabric',task=':fabric:pmdMain')])
        self.assertEqual(1,B.compare(current,base)['counts']['new'])

    def test_fresh_empty_and_no_sources_resolve_old_findings(self):
        base=self.baseline(self.data())
        for status in ('reported','no-sources'):
            current=self.data([],status=status)
            self.assertEqual(1,B.compare(current,base)['counts']['resolved'])
            accepted=B.accept(base,[current,self.data([],stage='compile')],attempt='attempt',change='change',fingerprint='fp')
            self.assertEqual([],accepted['stages']['analysis'])

    def test_missing_error_or_failed_coverage_cannot_resolve(self):
        base=self.baseline(self.data())
        for status,failed in [('unknown',False),('error',False),('reported',True)]:
            delta=B.compare(self.data([],status=status,failed=failed),base)
            self.assertEqual(0,delta['counts']['resolved'])
            self.assertEqual(1,delta['counts']['notObserved'])

    def test_compiler_silence_never_deletes_same_file_sibling_warning(self):
        findings=[self.finding(tool='javac',rule='First',task=':common:compileJava'),
                  self.finding(tool='javac',id='two',rule='Second',task=':common:compileJava')]
        before=self.data(findings,stage='compile');base=self.baseline(before)
        now=self.data(findings[:1],stage='compile')
        delta=B.compare(now,base)
        self.assertEqual(1,delta['counts']['known']);self.assertEqual(1,delta['counts']['notObserved'])
        accepted=B.accept(base,[now,self.data([])],attempt='attempt',change='change',fingerprint='fp')
        self.assertEqual(2,sum(e['count'] for e in accepted['stages']['compile']))

    def test_unobserved_compiler_multiplicity_survives_acceptance(self):
        before=self.data([self.finding(tool='javac',id=str(i)) for i in range(2)],stage='compile')
        base=self.baseline(before)
        now=self.data([self.finding(tool='javac')],stage='compile')
        accepted=B.accept(base,[now,self.data([])],attempt='attempt',change='change',fingerprint='fp')
        self.assertEqual(2,accepted['stages']['compile'][0]['count'])

    def test_same_count_cpd_replacement_is_new_and_old_resolved(self):
        def group(fragment):
            return self.finding(tool='cpd',module=None,sourceSet='production',task=':cpdExact',
                                file=None,line=None,mode='exact',fragment=fragment,
                                locations=[dict(file='src/A.java',line=1),dict(file='src/B.java',line=1)])
        base=self.baseline(self.data([group('void work() { call(1); }')]))
        now=self.data([group('void work() { call(2); }')])
        counts=B.compare(now,base)['counts']
        self.assertEqual(1,counts['new']);self.assertEqual(1,counts['resolved'])
        now=self.data([group('void work() {\n call(1);\n }')])
        self.assertEqual(1,B.compare(now,base)['counts']['known'])

    def test_unanchored_source_remains_unassessed_without_baseline_growth(self):
        missing=self.data([self.finding(file='src/Missing.java')])
        base=self.baseline(missing)
        self.assertEqual([],base['stages']['analysis'])
        self.assertEqual(1,B.compare(missing,base)['counts']['new'])

    def test_comparison_does_not_modify_baseline(self):
        base=self.baseline(self.data());before=json.dumps(base,sort_keys=True)
        B.compare(self.data([]),base)
        self.assertEqual(before,json.dumps(base,sort_keys=True))

    def test_invalid_or_incomplete_acceptance_is_rejected(self):
        good=self.data()
        for change in [dict(run='wrong'),dict(inputFingerprint='other'),dict(failed=True),dict(schema=1),dict(nativeExitCode=1)]:
            bad=copy.deepcopy(good);bad.update(change)
            with self.assertRaises(ValueError):
                B.accept(None,[bad,self.data([],stage='compile')],attempt='attempt',change='change',fingerprint='fp')
        with self.assertRaises(ValueError):
            B.accept(None,[good],attempt='attempt',change='change',fingerprint='fp')

    def test_exact_matches_reserved_before_changed_pairing(self):
        base=self.baseline(self.data([self.finding(id='a',message='17'),self.finding(id='b',message='18')]))
        now=self.data([self.finding(id='c',message='19'),self.finding(id='d',message='17')])
        counts=B.compare(now,base)['counts']
        self.assertEqual(1,counts['known']);self.assertEqual(1,counts['changed'])

    def test_checker_configuration_and_source_edits_reopen_findings(self):
        before=self.data([self.finding(tool='javac')],stage='compile');base=self.baseline(before)
        (self.root/'build.gradle').write_text("ext.checkerOption = 'changed'",encoding='utf-8')
        now=self.data([self.finding(tool='javac')],stage='compile')
        self.assertEqual(1,B.compare(now,base)['counts']['changed'])
        # A distant token edit leaves the local anchor but changes source content.
        text='class A {\n void work() {}\n'+' '.join('int v'+str(i)+';' for i in range(40))+' int tail=1;\n}'
        self.file.write_text(text,encoding='utf-8')
        base=self.baseline(self.data([self.finding(tool='javac')],stage='compile'))
        self.file.write_text(text.replace('tail=1','tail=2'),encoding='utf-8')
        self.assertEqual(1,B.compare(self.data([self.finding(tool='javac')],stage='compile'),base)['counts']['changed'])

    def test_missing_configuration_never_establishes_known_or_resolved(self):
        before=self.data();base=self.baseline(before)
        now=self.data();now['coverage'][0]['configuration']=None;B.identify(now,self.root)
        self.assertEqual(1,B.compare(now,base)['counts']['new'])
        empty=self.data([]);empty['coverage'][0]['configuration']=None
        self.assertEqual(1,B.compare(empty,base)['counts']['notObserved'])

    def test_corrupt_baseline_rejected_and_legacy_not_imported(self):
        path=self.root/'baseline.json'
        for text in ['not json','{"schema":99,"stages":{}}','{"schema":1,"stages":{"analysis":[{"count":0}]}}']:
            path.write_text(text,encoding='utf-8')
            with self.assertRaises(ValueError):B.read_baseline(path)
        self.assertEqual(1,B.compare(self.data(),None)['counts']['new'])


if __name__=='__main__':unittest.main(failfast=True)
