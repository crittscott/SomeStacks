"""./check comparison tests: baseline identity, exclusions, blocking and compiler parsing; no Gradle or game dependencies."""
import contextlib
import io
import json
from pathlib import Path
import sys
import tempfile
import unittest

PROJECT = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(PROJECT/'tools'))
import check as C

PMD = '''<?xml version="1.0" encoding="UTF-8"?>
<pmd xmlns="http://pmd.sourceforge.net/report/2.0.0" version="7.24.0">
<file name="{root}/common/src/main/java/A.java">
{violations}
</file>
</pmd>
'''
VIOLATION = '<violation beginline="{line}" rule="{rule}" priority="{priority}">{message}</violation>'
CPD = '''<?xml version="1.0" encoding="UTF-8"?>
<pmd-cpd xmlns="https://pmd-code.org/schema/cpd-report">
<duplication lines="20" tokens="90">
<file path="{root}/common/src/main/java/A.java" line="2"/>
<file path="{root}/{other}" line="5"/>
<codefragment/>
</duplication>
</pmd-cpd>
'''


class CheckTests(unittest.TestCase):
    def setUp(self):
        temp = tempfile.TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        self.root = Path(temp.name).resolve()
        self.source = self.root/'common/src/main/java/A.java'
        self.source.parent.mkdir(parents=True)
        self.source.write_text('class A {\n  int a = 24;\n  int b = 32;\n}\n', encoding='utf-8')
        self.reports = self.root/'build/reports/check'
        self.reports.mkdir(parents=True)
        self.log = self.root/'check.log'
        self.log.write_text('', encoding='utf-8')
        (self.root/'config').mkdir()

    def pmd(self, *violations):
        text = '\n'.join(VIOLATION.format(line=l, rule=r, priority=p, message=m) for l, r, p, m in violations)
        (self.reports/'pmd-common.xml').write_text(PMD.format(root=self.root.as_posix(), violations=text), encoding='utf-8')

    def run_check(self, *extra):
        out = io.StringIO()
        with contextlib.redirect_stdout(out):
            code = C.main(['--root', str(self.root), '--log', str(self.log), *extra])
        return code, out.getvalue()

    def accept(self):
        code, out = self.run_check('--update-baseline')
        self.assertEqual(code, 0, out)

    def test_missing_baseline_lists_counts_and_blocks(self):
        self.pmd((2, 'MagicNumber', 2, 'Magic number 24'))
        code, out = self.run_check()
        self.assertEqual(code, 1)
        self.assertIn('no baseline yet', out)
        self.assertIn('MagicNumber: 1', out)

    def test_known_findings_are_quiet_even_when_lines_move(self):
        self.pmd((2, 'MagicNumber', 2, 'Magic number 24'))
        self.accept()
        self.source.write_text('class A {\n\n\n  int a = 24;\n  int b = 32;\n}\n', encoding='utf-8')
        self.pmd((4, 'MagicNumber', 2, 'Magic number 24'))
        code, out = self.run_check()
        self.assertEqual(code, 0, out)
        self.assertIn('clean', out)

    def test_new_blocking_and_advisory_findings(self):
        self.pmd((2, 'MagicNumber', 2, 'Magic number 24'))
        self.accept()
        self.pmd((2, 'MagicNumber', 2, 'Magic number 24'), (3, 'MagicNumber', 2, 'Magic number 32'),
                 (1, 'GodClass', 3, 'Possible God Class'))
        code, out = self.run_check()
        self.assertEqual(code, 1)
        self.assertIn('BLOCK common/src/main/java/A.java:3 MagicNumber', out)
        self.assertIn('note  common/src/main/java/A.java:1 GodClass', out)
        self.assertNotIn('A.java:2', out)

    def test_advisory_alone_does_not_block(self):
        self.pmd()
        self.accept()
        self.pmd((1, 'GodClass', 3, 'Possible God Class'))
        code, out = self.run_check()
        self.assertEqual(code, 0, out)
        self.assertIn('0 new blocking, 1 new advisory', out)

    def test_duplicate_line_counts(self):
        self.source.write_text('class A {\n  int a = 24;\n  int b = 24;\n}\n', encoding='utf-8')
        self.pmd((2, 'MagicNumber', 2, 'Magic number 24'))
        self.accept()
        self.source.write_text('class A {\n  int a = 24;\n  int a = 24;\n}\n', encoding='utf-8')
        self.pmd((2, 'MagicNumber', 2, 'Magic number 24'), (3, 'MagicNumber', 2, 'Magic number 24'))
        code, out = self.run_check()
        self.assertEqual(code, 1, out)

    def test_cpd_groups_and_exclusions(self):
        self.pmd()
        self.accept()
        other = 'fabric/src/main/java/B.java'
        (self.reports/'cpd.xml').write_text(CPD.format(root=self.root.as_posix(), other=other), encoding='utf-8')
        code, out = self.run_check()
        self.assertEqual(code, 1)
        self.assertIn('Duplicate: 20-line duplicate (90 tokens)', out)
        (self.root/'config/check-exclusions.txt').write_text('# wrappers\n*/src/main/java/*.java Duplicate\n', encoding='utf-8')
        code, out = self.run_check()
        self.assertEqual(code, 0, out)

    def test_exclusion_needs_every_copy_covered(self):
        self.pmd()
        self.accept()
        (self.reports/'cpd.xml').write_text(CPD.format(root=self.root.as_posix(), other='fabric/src/main/java/B.java'), encoding='utf-8')
        (self.root/'config/check-exclusions.txt').write_text('fabric/* Duplicate\n', encoding='utf-8')
        code, _ = self.run_check()
        self.assertEqual(code, 1)

    def test_compiler_errors_and_warnings(self):
        self.pmd()
        self.accept()
        self.log.write_text(f'> Task :common:compileJava\n{self.source}:2: warning: [rawtypes] found raw type: List\n', encoding='utf-8')
        code, out = self.run_check()
        self.assertEqual(code, 1)
        self.assertIn('BLOCK common/src/main/java/A.java:2 rawtypes: found raw type: List', out)
        self.log.write_text(f'{self.source}:3: error: cannot find symbol\n', encoding='utf-8')
        code, out = self.run_check('--gradle-exit', '1')
        self.assertEqual(code, 1)
        self.assertIn('ERROR common/src/main/java/A.java:3 cannot find symbol', out)

    def test_baseline_keeps_known_compiler_warnings_not_reprinted(self):
        self.pmd()
        self.log.write_text(f'{self.source}:2: warning: [rawtypes] found raw type: List\n', encoding='utf-8')
        self.accept()
        self.log.write_text('', encoding='utf-8')
        self.accept()
        data = json.loads((self.root/'config/check-baseline.json').read_text(encoding='utf-8'))
        self.assertEqual([e['key'][:2] for e in data['findings']], [['javac', 'rawtypes']])
        self.log.write_text(f'{self.source}:2: warning: [rawtypes] found raw type: List\n', encoding='utf-8')
        code, out = self.run_check()
        self.assertEqual(code, 0, out)

    def test_gradle_failure_without_compiler_error_is_unusable(self):
        self.pmd()
        self.accept()
        code, out = self.run_check('--gradle-exit', '1')
        self.assertEqual(code, 2)
        self.assertIn('no compiler error was recognized', out)

    def test_pmd_analysis_error_is_unusable(self):
        (self.reports/'pmd-common.xml').write_text(
            '<pmd xmlns="http://pmd.sourceforge.net/report/2.0.0"><error filename="A.java" msg="parse"/></pmd>', encoding='utf-8')
        code, out = self.run_check()
        self.assertEqual(code, 2)
        self.assertIn('PMD could not analyze', out)


if __name__ == '__main__':
    unittest.main()
