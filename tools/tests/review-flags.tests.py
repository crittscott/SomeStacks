"""Review-flag recording tests: finding the owner's flags, writing decision entries, marking flags recorded; no Gradle or model requests."""
import contextlib
import io
from pathlib import Path
import sys
import tempfile
import unittest

PROJECT = Path(__file__).resolve().parents[2]
sys.path.insert(0, str(PROJECT/'tools'))
import review_flags as F

REPORT = '''# Review: Dead-code

## Summary
Fine.

## Findings

### 1. The height rule is written twice
- **Severity:** Medium
- **Where:** common/src/main/java/a/StackInteractions.java:264-268, common/src/main/java/a/StackRun.java:528 (and `fabric.mod.json`)
- **Not a problem:** the two checks ask different questions
- **Action:** Merge them.

### 2. An unused texture
- **Severity:** Low
- **Where:** assets/x/textures/iron_ingot.png
- **Action:** Delete it.

## Drift from the expected way
None.
'''

SEED = '''# Mod review decisions

## Tests and logging

None yet.

## Evidence and remaining work

None yet.
'''


def run(*args):
    with contextlib.redirect_stdout(io.StringIO()) as out:
        code = F.main(list(args))
    return code, out.getvalue()


class ReviewFlagTests(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.root = Path(self.tmp.name)
        (self.root/'reviews').mkdir()
        (self.root/'reviews'/'Dead-code.md').write_bytes(REPORT.replace('\n', '\r\n').encode('utf-8'))
        (self.root/F.DECISIONS).parent.mkdir(parents=True)
        (self.root/F.DECISIONS).write_text(SEED, encoding='utf-8')

    def tearDown(self):
        self.tmp.cleanup()

    def record(self):
        return run('record', '--root', str(self.root))

    def test_list_names_flagged_findings_only(self):
        code, out = run('list', '--root', str(self.root))
        self.assertEqual(code, 0)
        self.assertIn('The height rule is written twice', out)
        self.assertNotIn('unused texture', out)

    def test_record_writes_entry_without_line_numbers(self):
        code, _ = self.record()
        self.assertEqual(code, 0)
        text = (self.root/F.DECISIONS).read_text(encoding='utf-8')
        self.assertIn(F.SECTION, text)
        self.assertIn('- The height rule is written twice (Dead-code review; StackInteractions.java, StackRun.java, fabric.mod.json): not a problem. the two checks ask different questions.', text)
        self.assertNotIn('264', text)
        self.assertEqual(text.count('None yet.'), 2)

    def test_record_marks_flag_and_keeps_line_endings(self):
        self.record()
        data = (self.root/'reviews'/'Dead-code.md').read_bytes()
        self.assertIn(b'- **Not a problem (recorded):** the two checks ask different questions\r\n', data)
        self.assertNotIn(b'\n\n', data.replace(b'\r\n', b'\r'))

    def test_record_is_idempotent(self):
        self.record()
        first = (self.root/F.DECISIONS).read_text(encoding='utf-8')
        code, out = self.record()
        self.assertEqual(code, 0)
        self.assertIn('No unrecorded flags', out)
        self.assertEqual((self.root/F.DECISIONS).read_text(encoding='utf-8'), first)

    def test_existing_section_gets_entries_appended(self):
        (self.root/F.DECISIONS).write_text(SEED.replace('## Evidence', F.SECTION + '\n\n- Earlier entry.\n\n## Evidence'), encoding='utf-8')
        self.record()
        lines = (self.root/F.DECISIONS).read_text(encoding='utf-8').splitlines()
        start = lines.index(F.SECTION)
        self.assertEqual(lines[start + 2], '- Earlier entry.')
        self.assertTrue(lines[start + 3].startswith('- The height rule'))
        self.assertEqual(lines[start + 5], '## Evidence and remaining work')

    def test_flag_without_reason_writes_nothing(self):
        path = self.root/'reviews'/'Dead-code.md'
        path.write_text(REPORT.replace('**Action:** Delete it.', '**Action:** Delete it.\n- **Not a problem:**'), encoding='utf-8')
        code, out = self.record()
        self.assertEqual(code, 1)
        self.assertIn('without a reason', out)
        self.assertEqual((self.root/F.DECISIONS).read_text(encoding='utf-8'), SEED)
        self.assertNotIn('(recorded)', path.read_text(encoding='utf-8'))

    def test_flag_outside_a_finding_is_an_error(self):
        (self.root/'reviews'/'Dead-code.md').write_text(REPORT.replace('Fine.', 'Fine.\n- **Not a problem:** whole report'), encoding='utf-8')
        code, out = self.record()
        self.assertEqual(code, 1)
        self.assertIn('outside a finding', out)


if __name__ == '__main__':
    unittest.main()
