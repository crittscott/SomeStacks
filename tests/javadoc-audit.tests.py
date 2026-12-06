"""Javadoc completeness, deduplication and evidence contracts; no model or Gradle."""
import copy
import importlib.util
import json
import sys
from pathlib import Path
import tempfile
import unittest

spec=importlib.util.spec_from_file_location('audit',Path(__file__).resolve().parents[1]/'tools/javadoc_audit.py')
A=importlib.util.module_from_spec(spec);spec.loader.exec_module(A)


class AuditTests(unittest.TestCase):
    def setUp(self):
        self.tmp=tempfile.TemporaryDirectory();self.addCleanup(self.tmp.cleanup)
        self.root=Path(self.tmp.name).resolve()
        (self.root/'gradle').mkdir();(self.root/'gradle/platform.properties').write_text('enabled_platforms = fabric,forge,neoforge\n')
        self.dir=self.root/'.validation/javadoc/fixture';self.dir.mkdir(parents=True)
        (self.root/'Example.java').write_text('public class Example {}\n')
        self.artifact=self.dir/'docs-findings.json';self.log=self.dir/'docs.log';self.output=self.dir/'inventory.json'
        self.tasks=sorted(A.expected_tasks(self.root))
        self.data=dict(schema=2,stage='docs',run='fixture',failed=False,nativeExitCode=0,inputFingerprint='current',findings=[])
        self.logs={t:[] for t in self.tasks};self.status={t:'' for t in self.tasks}

    def warning(self,task=None,file='Example.java',line=1,message='no comment'):
        task=task or self.tasks[0]
        f=dict(id='w'+str(len(self.data['findings'])),kind='warning',severity='warning',task=task,file=file,line=line,message=message,evidence=dict(path='docs.log',line=2))
        self.data['findings'].append(f)
        if task in self.logs:self.logs[task].append('warning: '+message)
        return f

    def save(self):
        A.write(self.artifact,self.data)
        lines=[]
        for task in self.tasks:
            lines.append('> Task '+task+(' '+self.status[task] if self.status[task] else ''))
            lines+=self.logs[task]
            if self.logs[task]:lines.append(str(len(self.logs[task]))+' warnings')
        self.log.write_text('\n'.join(lines)+'\n',encoding='utf-8')

    def prepare(self):
        self.save();return A.prepare(self.root,self.artifact,self.log,self.output)

    def test_all_loader_scopes_and_shared_source_deduplication(self):
        self.assertEqual(len(self.tasks),7)
        for t in self.tasks:self.warning(t)
        result=self.prepare()
        self.assertEqual(result['uniqueIssues'],1);self.assertEqual(result['warningObservations'],7)
        self.assertEqual(len(result['issues'][0]['observations']),7)
        self.assertEqual(result['issues'][0]['sourceHash'],A.sha(self.root/'Example.java'))
        with self.assertRaises(ValueError):A.check(self.root,'current')

    def test_different_positions_or_messages_remain_distinct(self):
        self.warning(line=1);self.warning(line=2);self.warning(message='no @return')
        self.assertEqual(self.prepare()['uniqueIssues'],3)

    def test_only_narrow_annotation_metadata_is_separate(self):
        self.warning(file=None,line=None,message='unknown enum constant EnvType.CLIENT')
        result=self.prepare();self.assertEqual(result['uniqueIssues'],0)
        self.assertEqual(len(result['annotationMetadata']),1);A.check(self.root,'current')
        self.warning(file=None,line=None,message='unknown enum constant Other.VALUE')
        self.assertEqual(self.prepare()['uniqueIssues'],1)

    def test_prerequisite_diagnostics_visible_and_unattributed_blocked(self):
        self.warning(':common:compileJava',message='compiler advisory')
        result=self.prepare();self.assertEqual(len(result['prerequisiteDiagnostics']),1)
        self.data['findings'][0]['task']=None
        with self.assertRaises(ValueError):self.prepare()

    def test_missing_stale_skipped_failed_and_unknown_coverage_block(self):
        self.save();original=self.log.read_text()
        for status in ['UP-TO-DATE','FROM-CACHE','SKIPPED','FAILED']:
            self.status[self.tasks[0]]=status
            with self.subTest(status=status),self.assertRaises(ValueError):self.prepare()
        self.status[self.tasks[0]]='NO-SOURCE';self.prepare()
        self.log.write_text(original.replace('> Task '+self.tasks[0],'not a task'))
        with self.assertRaises(ValueError):A.inventory(self.root,self.artifact,self.log)

    def test_unknown_documentation_tasks_cannot_hide_as_prerequisites(self):
        for task in [':fabric:extraJavadoc',':fabric:apiDocs',':fabric:unclassifiedTask']:
            self.data['findings']=[];self.warning(task,file=None,line=None,message='unknown documentation warning')
            with self.subTest(task=task),self.assertRaises(ValueError):self.prepare()

    def test_native_failure_or_error_is_never_complete(self):
        for edit in [dict(failed=True),dict(nativeExitCode=1),dict(schema=1)]:
            old=copy.deepcopy(self.data);self.data.update(edit)
            with self.subTest(edit=edit),self.assertRaises(ValueError):self.prepare()
            self.data=old
        self.warning()['severity']='error'
        with self.assertRaises(ValueError):self.prepare()

    def test_unparsed_warnings_and_cap_block_completeness(self):
        self.logs[self.tasks[0]].append('warning: unfamiliar format')
        with self.assertRaises(ValueError):self.prepare()
        self.logs[self.tasks[0]]=[];self.save()
        with self.log.open('a') as f:f.write(str(A.LIMIT)+' warnings\n')
        with self.assertRaises(ValueError):A.inventory(self.root,self.artifact,self.log)

    def test_path_escape_and_missing_source_block(self):
        for name in ['../escape.java','missing.java']:
            self.data['findings']=[];self.logs={t:[] for t in self.tasks};self.warning(file=name)
            with self.subTest(name=name),self.assertRaises(ValueError):self.prepare()

    def test_collected_early_warning_counts_toward_its_own_javadoc_task(self):
        sys.path.insert(0,str(Path(__file__).resolve().parents[1]/'tools'))
        spec=importlib.util.spec_from_file_location('diagnostics',Path(__file__).resolve().parents[1]/'tools/diagnostics.py')
        D=importlib.util.module_from_spec(spec);spec.loader.exec_module(D)
        source=self.root/'common/src/main/java/Api.java';source.parent.mkdir(parents=True);source.write_text('class Api {}\n')
        lines=['> Task :common:classes',f'{source}:1: warning: no comment']
        for task in self.tasks:
            lines.append('> Task '+task)
            if task==':common:javadoc':lines.append('1 warning')
        self.log.write_text('\n'.join(lines)+'\n',encoding='utf-8')
        data=D.collect(self.root,'docs',self.log,0,'fixture',0)
        data.update(schema=2,stage='docs',failed=False,nativeExitCode=0,inputFingerprint='current')
        A.write(self.artifact,data)
        result=A.prepare(self.root,self.artifact,self.log,self.output)
        self.assertEqual((result['uniqueIssues'],result['warningObservations']),(1,1))
        self.assertEqual([o['task'] for o in result['issues'][0]['observations']],[':common:javadoc'])

    def test_only_current_unchanged_evidence_can_complete(self):
        self.prepare();A.check(self.root,'current')
        with self.assertRaises(ValueError):A.check(self.root,'changed-input')
        for path in [self.log,self.artifact,self.output]:
            original=path.read_bytes();path.write_bytes(original+b' ')
            with self.subTest(path=path),self.assertRaises(ValueError):A.check(self.root,'current')
            path.write_bytes(original)


if __name__=='__main__':unittest.main()
