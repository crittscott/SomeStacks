"""Exercise known build prerequisites without Gradle, Git or loader code."""
import importlib.util
from pathlib import Path
import tempfile
import unittest

spec = importlib.util.spec_from_file_location('preflight', Path(__file__).resolve().parents[1] / 'tools/build_preflight.py')
P = importlib.util.module_from_spec(spec)
spec.loader.exec_module(P)


class PreflightTests(unittest.TestCase):
    def setUp(self):
        directory = Path(__file__).resolve().parents[1] / 'tmp/preflight-tests'
        directory.mkdir(parents=True, exist_ok=True)
        self.tmp = tempfile.TemporaryDirectory(dir=directory)
        self.addCleanup(self.tmp.cleanup)
        self.root = Path(self.tmp.name)

    def write(self, path, text):
        path = self.root / path
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_text(text, encoding='utf-8')

    def fixture(self, guarded=False, widener=True, supplied=True):
        self.write('gradle/platform.properties', 'enabled_platforms = forge\n')
        condition = 'loom.accessWidenerPath.isPresent()'
        if guarded:
            condition += " && !file('src/main/resources/META-INF/accesstransformer.cfg').exists()"
        self.write('forge/build.gradle', 'if (' + condition + ") {\n loom.getForge().convertAccessWideners(tasks.named('shadowJar'), 'testmod.accesswidener')\n}")
        if widener:
            self.write('common/src/main/resources/testmod.accesswidener', 'accessWidener v2 named\n')
        if supplied:
            self.write('forge/src/main/resources/META-INF/accesstransformer.cfg', '# supplied\n')

    def test_collision_has_bound_evidence(self):
        self.fixture()
        data = P.inspect(self.root)
        self.assertEqual(data['blockers'][0]['code'], 'forge-access-transformer-collision')
        self.assertEqual(len(data['blockers'][0]['evidence']), 4)

    def test_guard_and_absent_inputs(self):
        for guarded, widener, supplied in [(True, True, True), (False, False, True), (False, True, False), (False, False, False)]:
            with self.subTest(guarded=guarded, widener=widener, supplied=supplied):
                for p in self.root.rglob('*.accesswidener'):
                    p.unlink()
                for p in self.root.rglob('*.cfg'):
                    p.unlink()
                self.fixture(guarded, widener, supplied)
                self.assertFalse(P.inspect(self.root)['blockers'])

    def test_guarded_status_names_whether_a_transformer_is_supplied(self):
        for supplied, expected in [(True, 'supplied-transformer-preserved'), (False, 'widener-converted')]:
            with self.subTest(supplied=supplied):
                for p in self.root.rglob('*.cfg'):
                    p.unlink()
                self.fixture(guarded=True, supplied=supplied)
                self.assertEqual(P.inspect(self.root)['checks'][0]['status'], expected)

    def test_other_groovy_is_unknown(self):
        self.fixture()
        self.write('forge/build.gradle', "if (custom()) { loom.getForge().convertAccessWideners(tasks.named('shadowJar'), 'testmod.accesswidener') }")
        data = P.inspect(self.root)
        self.assertFalse(data['blockers'])
        self.assertEqual(data['checks'][0]['status'], 'unknown')

    def test_commented_conversion_is_not_executed(self):
        self.fixture()
        script = self.root / 'forge/build.gradle'
        script.write_text('/* ' + script.read_text() + ' */')
        self.assertFalse(P.inspect(self.root)['blockers'])
        self.assertEqual(P.inspect(self.root)['checks'][0]['status'], 'unknown')

    def test_nested_and_conditional_forms_remain_unknown(self):
        self.fixture()
        script = self.root / 'forge/build.gradle'
        original = script.read_text()
        for wrapper in ['if (false) { %s }', 'if (false) %s', 'def action = { %s }', 'void action() { %s }']:
            with self.subTest(wrapper=wrapper):
                script.write_text(wrapper % original)
                data = P.inspect(self.root)
                self.assertFalse(data['blockers'])
                self.assertEqual(data['checks'][0]['status'], 'unknown')

    def test_remapping_option_not_extrapolated(self):
        self.fixture()
        self.write('forge/build.gradle', 'loom { forge { convertAccessWideners = true } }')
        self.assertFalse(P.inspect(self.root)['blockers'])
        self.assertEqual(P.inspect(self.root)['checks'][0]['status'], 'unknown')

    def test_disabled_forge(self):
        self.write('gradle/platform.properties', 'enabled_platforms = fabric,neoforge\n')
        self.assertEqual(P.inspect(self.root)['checks'][0]['status'], 'not-applicable')

    def test_missing_configuration_is_error(self):
        with self.assertRaises(ValueError):
            P.inspect(self.root)
        self.write('gradle/platform.properties', 'enabled_platforms = forge\n')
        with self.assertRaises(ValueError):
            P.inspect(self.root)

    def test_workspace_groups_blocker_without_validation_claim(self):
        for release in ['26.1', '26.2']:
            self.root = Path(self.tmp.name) / release
            self.fixture()
        root = Path(self.tmp.name)
        data = P.workspace(root, ['26.1', '26.2', '26.3'])
        self.assertEqual(data['sharedBlockers'][0]['releases'], ['26.1', '26.2'])
        self.assertTrue(all(row['verification'] == 'pending' for row in data['releases']))
        self.assertIn('error', data['releases'][-1])

    def test_workspace_answers_and_path_rejection(self):
        self.write('.copier-answers.yml', "release_versions: '26.1,26.2'\n")
        self.assertEqual(len(P.workspace(self.root, None)['releases']), 2)
        with self.assertRaises(ValueError):
            P.workspace(self.root, ['../escape'])

    def test_changed_input_changes_evidence_hash(self):
        self.fixture()
        before = P.inspect(self.root)['evidence'][-1]['hash']
        with (self.root / 'forge/src/main/resources/META-INF/accesstransformer.cfg').open('a') as f:
            f.write('public example.Type field\n')
        self.assertNotEqual(before, P.inspect(self.root)['evidence'][-1]['hash'])


if __name__ == '__main__':
    unittest.main()
