"""/fix-review helper tests: triage parsing, lanes, patch slicing and rule-based assessment; no Gradle or model requests."""
import contextlib
import io
import json
from pathlib import Path
import sys
import tempfile
import unittest

PROJECT = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(PROJECT/'tools'))
import review_batch as R

TRIAGE = '''# Triage

| id | verdict | files | fix |
| --- | --- | --- | --- |
| A-1 | confirmed | common/A.java; common/B.java | one |
| A-2 | confirmed | common/B.java; CHANGELOG.md | two |
| A-3 | rejected: already handled | common/Z.java | none |
| B-1 | confirmed | `fabric/F.java` | three |
| B-2 | Confirmed | forge/G.java; CHANGELOG.md | four |
'''

PATCH = '''--- before/common/A.java
+++ after/common/A.java
@@ -1,4 +1,4 @@
 // unchanged comment
-int a = 1;
+int a = 2;
 int b = 3;
--- before/CHANGELOG.md
+++ after/CHANGELOG.md
@@ -1 +1,2 @@
+- fixed
--- before/forge/G.java
+++ after/forge/G.java
@@ -1 +1 @@
-x
+y
--- /dev/null
+++ after/common/New.java
@@ -0,0 +1 @@
+class New {}
'''


def quiet(fn, *args):
    with contextlib.redirect_stdout(io.StringIO()) as out:
        code = fn(*args)
    return code, out.getvalue()


class ReviewBatchTests(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.dir = Path(self.tmp.name)
        (self.dir/'triage.md').write_text(TRIAGE, encoding='utf-8')

    def tearDown(self):
        self.tmp.cleanup()

    def lanes(self, *extra):
        return quiet(R.main, ['lanes', str(self.dir/'triage.md'), str(self.dir), '--hold', 'CHANGELOG.md', *extra])

    def test_triage_reads_verdicts_and_files(self):
        rows = R.read_triage(self.dir/'triage.md')
        self.assertEqual([r['verdict'] for r in rows], ['confirmed', 'confirmed', 'rejected', 'confirmed', 'confirmed'])
        self.assertEqual(rows[3]['files'], ['fabric/F.java'])

    def test_unknown_verdict_and_duplicate_ids_stop(self):
        (self.dir/'triage.md').write_text(TRIAGE + '| C-1 | maybe | x.java | y |\n', encoding='utf-8')
        with self.assertRaises(SystemExit):
            R.read_triage(self.dir/'triage.md')
        (self.dir/'triage.md').write_text(TRIAGE + '| A-1 | confirmed | x.java | y |\n', encoding='utf-8')
        with self.assertRaises(SystemExit):
            R.read_triage(self.dir/'triage.md')

    def test_needs_owner_blocks_lanes(self):
        (self.dir/'triage.md').write_text(TRIAGE + '| C-1 | needs-owner: which way? | x.java | y |\n', encoding='utf-8')
        code, out = self.lanes()
        self.assertEqual(code, 1)
        self.assertIn('C-1', out)
        self.assertFalse((self.dir/'partition.json').exists())

    def test_held_files_link_nothing_and_lanes_are_disjoint(self):
        code, _ = self.lanes()
        self.assertEqual(code, 0)
        part = json.loads((self.dir/'partition.json').read_text(encoding='utf-8'))
        self.assertEqual(part['rejected'], ['A-3'])
        lanes = {l['name']: l for l in part['lanes']}
        found = sorted(i for l in lanes.values() for i in l['findings'])
        self.assertEqual(found, ['A-1', 'A-2', 'B-1', 'B-2'])
        a1_lane = next(l for l in lanes.values() if 'A-1' in l['findings'])
        self.assertIn('A-2', a1_lane['findings'])
        files = [set(l['files']) for l in lanes.values()]
        self.assertFalse(files[0] & files[1])
        self.assertNotIn('CHANGELOG.md', files[0] | files[1])

    def test_oversized_group_is_split_with_cut_reported(self):
        rows = '\n'.join(f'| X-{i} | confirmed | common/Shared.java; common/X{i}.java | fix |' for i in range(6))
        (self.dir/'triage.md').write_text('| id | verdict | files | fix |\n| --- | --- | --- | --- |\n' + rows + '\n', encoding='utf-8')
        code, _ = self.lanes()
        self.assertEqual(code, 0)
        part = json.loads((self.dir/'partition.json').read_text(encoding='utf-8'))
        a, b = part['lanes']
        self.assertEqual(sorted([len(a['findings']), len(b['findings'])]), [3, 3])
        self.assertEqual(a['ownsCut'], ['common/Shared.java'])
        self.assertIn('common/Shared.java', a['files'])
        self.assertNotIn('common/Shared.java', b['files'])
        self.assertEqual(sorted(b['reports']), sorted(b['findings']))
        self.assertEqual(self.lanes()[0], 0)
        self.assertEqual(json.loads((self.dir/'partition.json').read_text(encoding='utf-8')), part)

    def test_one_lane_takes_everything(self):
        code, _ = self.lanes('--lanes', '1')
        self.assertEqual(code, 0)
        part = json.loads((self.dir/'partition.json').read_text(encoding='utf-8'))
        self.assertEqual(len(part['lanes']), 1)
        self.assertEqual(len(part['lanes'][0]['findings']), 4)

    def test_slice_routes_files_and_drops_comment_context(self):
        self.lanes()
        (self.dir/'change.patch').write_text(PATCH, encoding='utf-8')
        out = self.dir/'slices'
        code, text = quiet(R.main, ['slice', str(self.dir/'change.patch'), str(self.dir/'partition.json'), str(out)])
        self.assertEqual(code, 0)
        self.assertIn('common/New.java', text)
        part = json.loads((self.dir/'partition.json').read_text(encoding='utf-8'))
        a_lane = next(l['name'] for l in part['lanes'] if 'A-1' in l['findings'])
        g_lane = next(l['name'] for l in part['lanes'] if 'B-2' in l['findings'])
        a_text = (out/f'review-{a_lane}.patch').read_text(encoding='utf-8')
        self.assertIn('+int a = 2;', a_text)
        self.assertIn(' int b = 3;', a_text)
        self.assertNotIn('unchanged comment', a_text)
        self.assertIn('forge/G.java', (out/f'review-{g_lane}.patch').read_text(encoding='utf-8'))
        self.assertIn('CHANGELOG.md', (out/'review-held.patch').read_text(encoding='utf-8'))
        quiet(R.main, ['slice', str(self.dir/'change.patch'), str(self.dir/'partition.json'), str(out),
                       '--assign', f'{a_lane}=common/New.java', '--prefix', 'delta-'])
        self.assertEqual((out/'delta-unassigned.patch').read_text(encoding='utf-8'), '')
        self.assertIn('class New', (out/f'delta-{a_lane}.patch').read_text(encoding='utf-8'))

    def write_run(self):
        run = self.dir/'run'
        run.mkdir()
        items = [
            {'id': 'f1', 'tool': 'pmd', 'rule': 'GodClass', 'task': ':common:pmdMain', 'file': 'common/src/Big.java', 'message': 'Possible God Class'},
            {'id': 'f2', 'tool': 'cpd', 'rule': 'duplication', 'task': ':fabric:cpdGametest', 'file': 'fabric/T.java',
             'locations': [{'file': 'fabric/T.java'}, {'file': 'forge/GameTests.java'}], 'message': 'dup'},
            {'id': 'f3', 'tool': 'pmd', 'rule': 'Other', 'task': ':common:pmdMain', 'file': 'common/src/Known.java', 'message': 'not pending'},
        ]
        (run/'analysis-finding-new.json').write_text(json.dumps(items), encoding='utf-8')
        decisions = {'schema': 1, 'decisions': [{'findingId': 'f1', 'disposition': 'pending', 'reason': ''},
                                                {'findingId': 'f2', 'disposition': 'pending', 'reason': ''}]}
        (run/'assessment-decisions.json').write_text(json.dumps(decisions), encoding='utf-8')
        return run

    def test_findings_lists_only_pending_decisions(self):
        run = self.write_run()
        code, out = quiet(R.main, ['findings', str(run)])
        self.assertEqual(code, 0)
        self.assertIn('GodClass', out)
        self.assertIn('GameTests.java, T.java', out)
        self.assertNotIn('Known.java', out)

    def test_assess_fills_by_first_matching_rule(self):
        run = self.write_run()
        rules = [{'match': {'tool': 'pmd', 'rule': 'GodClass'}, 'disposition': 'retain', 'reason': 'big on purpose'},
                 {'match': {'file': '*GameTests.java'}, 'disposition': 'already-reported', 'reason': 'wrappers', 'reference': 'ISSUE-1'},
                 {'match': {}, 'disposition': 'retain', 'reason': 'never reached'}]
        (self.dir/'rules.json').write_text(json.dumps(rules), encoding='utf-8')
        code, out = quiet(R.main, ['assess', str(run), str(self.dir/'rules.json')])
        self.assertEqual(code, 0)
        self.assertIn('rule 2: 0 decisions  (unused)', out)
        doc = json.loads((run/'assessment-decisions.json').read_text(encoding='utf-8'))
        self.assertEqual(doc['schema'], 1)
        d1, d2 = doc['decisions']
        self.assertEqual((d1['disposition'], d1['reason']), ('retain', 'big on purpose'))
        self.assertEqual((d2['disposition'], d2['reference']), ('already-reported', 'ISSUE-1'))

    def test_assess_writes_nothing_when_a_finding_is_unmatched(self):
        run = self.write_run()
        before = (run/'assessment-decisions.json').read_bytes()
        (self.dir/'rules.json').write_text(json.dumps([{'match': {'tool': 'pmd'}, 'disposition': 'retain', 'reason': 'r'}]), encoding='utf-8')
        code, out = quiet(R.main, ['assess', str(run), str(self.dir/'rules.json')])
        self.assertEqual(code, 1)
        self.assertIn('f2', out)
        self.assertEqual((run/'assessment-decisions.json').read_bytes(), before)

    def test_assess_rejects_incomplete_rules(self):
        run = self.write_run()
        for rule in ({'match': {}, 'disposition': 'fixed', 'reason': 'r'},
                     {'match': {}, 'disposition': 'retain', 'reason': ' '},
                     {'match': {}, 'disposition': 'already-reported', 'reason': 'r'}):
            (self.dir/'rules.json').write_text(json.dumps([rule]), encoding='utf-8')
            with self.assertRaises(SystemExit):
                quiet(R.main, ['assess', str(run), str(self.dir/'rules.json')])


if __name__ == '__main__':
    unittest.main()
