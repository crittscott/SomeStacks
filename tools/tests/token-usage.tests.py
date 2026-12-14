"""Token-usage tests: transcript totals, split model calls, --since, subagent rows and lookup; no model requests."""
from datetime import datetime, timedelta, timezone
import json
import os
from pathlib import Path
import sys
import tempfile
import unittest

PROJECT = Path(__file__).resolve().parents[2]
sys.path.insert(0, str(PROJECT/'tools'))
import token_usage as T


def assistant(mid, stamp, inp=0, write=0, read=0, out=0, tools=0):
    content = [{'type': 'tool_use'} for _ in range(tools)] + [{'type': 'text', 'text': 'x'}]
    return {'type': 'assistant', 'timestamp': stamp, 'message': {'id': mid, 'content': content, 'usage': {
        'input_tokens': inp, 'cache_creation_input_tokens': write, 'cache_read_input_tokens': read, 'output_tokens': out}}}


def write(path, entries):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text('\n'.join(json.dumps(e) for e in entries) + '\nnot json\n', encoding='utf-8')


class TokenUsageTests(unittest.TestCase):
    def setUp(self):
        self.folder = tempfile.TemporaryDirectory()
        self.projects = Path(self.folder.name)
        self.lead = self.projects/'d--mod-1-20-1'/'abc.jsonl'
        write(self.lead, [
            {'type': 'user', 'timestamp': '2026-01-01T00:00:00Z', 'message': {'content': 'hi'}},
            # One model call split over two entries; the first carries a partial output count.
            assistant('m1', '2026-01-01T00:00:01.000Z', inp=10, out=1),
            assistant('m1', '2026-01-01T00:00:01.500Z', inp=10, out=2, tools=1),
            assistant('m2', '2026-01-02T00:00:00.000Z', read=1000, write=100),
        ])
        subagents = self.lead.parent/'abc'/'subagents'
        write(subagents/'agent-0.jsonl', [assistant('s0', '2026-01-02T06:00:00.000Z', inp=1)])
        early = subagents/'agent-1.jsonl'
        write(early, [assistant('s1', '2026-01-01T01:00:00.000Z', inp=100, out=10, tools=3)])
        early.with_suffix('.meta.json').write_text(json.dumps({'description': 'Design lane A'}), encoding='utf-8')

    def tearDown(self):
        self.folder.cleanup()

    def test_measure_takes_the_largest_usage_of_a_split_call(self):
        t = T.measure(self.lead, None)
        self.assertEqual(t['raw'], 12 + 1100)
        self.assertAlmostEqual(t['effective'], 10 + 5*2 + 2*100 + 0.1*1000)
        self.assertEqual((t['calls'], t['tools']), (2, 1))
        self.assertEqual(t['first'], '2026-01-01T00:00:01.000Z')

    def test_since_accepts_offsets_spaces_and_local_time(self):
        for text in ('2026-01-02T00:00:00Z', '2026-01-02 00:00:00+00:00', '2026-01-01T19:00:00-05:00', '2026-01-01T19:00:00.0000000-05:00', '2026-01-02T00:00:00.0Z'):
            t = T.measure(self.lead, T.parse_time(text))
            self.assertEqual((t['raw'], t['calls']), (1100, 1), text)
        local = datetime(2026, 1, 2, tzinfo=timezone.utc).astimezone().replace(tzinfo=None)
        self.assertEqual(T.parse_time(local.isoformat(sep=' ')), datetime(2026, 1, 2, tzinfo=timezone.utc))
        self.assertEqual(T.measure(self.lead, T.parse_time('2026-01-02T00:00:00Z') + timedelta(seconds=1))['calls'], 0)

    def test_report_orders_subagents_by_start_time_and_totals(self):
        lines = T.report(self.lead, None).splitlines()
        self.assertIn('session abc', lines[0])
        self.assertIn('Design lane A', lines[4])
        self.assertIn('agent-0', lines[5])
        self.assertIn('**Subagents (2)**', lines[6])
        self.assertIn('Lead session', lines[7])
        self.assertTrue(lines[8].startswith('| **Total**'))
        self.assertIn('**4**', lines[8])  # 3 subagent tool uses plus the lead's one

    def test_since_drops_a_subagent_that_ran_before(self):
        text = T.report(self.lead, T.parse_time('2026-01-02T00:00:00Z'))
        self.assertNotIn('Design lane A', text)
        self.assertIn('**Subagents (1)**', text)

    def test_lookup_by_id_and_path(self):
        self.assertEqual(T.find_transcript('abc', self.projects), self.lead)
        self.assertEqual(T.find_transcript(str(self.lead), self.projects), self.lead)
        with self.assertRaises(SystemExit):
            T.find_transcript('missing', self.projects)

    @unittest.skipUnless(os.name == 'nt', 'project folder names come from Windows paths here')
    def test_current_matches_the_folder_whatever_the_drive_case(self):
        older = self.lead.parent/'old.jsonl'
        write(older, [])
        os.utime(older, (1, 1))
        self.assertEqual(T.find_transcript('current', self.projects, Path('D:/mod/1.20.1')), self.lead)
        with self.assertRaises(SystemExit):
            T.find_transcript('current', self.projects, Path('D:/other'))


if __name__ == '__main__':
    unittest.main()
