"""Offline parser/CLI tests; fixtures contain no mod identity or game sources."""

import importlib.util
import json
import os
from pathlib import Path
import subprocess
import sys
import tempfile
import time
import unittest


PROJECT = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(PROJECT / 'tools'))
SPEC = importlib.util.spec_from_file_location("diagnostics", PROJECT / "tools/diagnostics.py")
DIAGNOSTICS = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(DIAGNOSTICS)
FIXTURES = Path(__file__).parent / "fixtures/diagnostics"


class DiagnosticsTests(unittest.TestCase):
    def setUp(self):
        fixture_root = PROJECT / "tmp/diagnostics-tests"
        fixture_root.mkdir(parents=True, exist_ok=True)
        self.temp = tempfile.TemporaryDirectory(dir=fixture_root)
        self.addCleanup(self.temp.cleanup)
        self.root = Path(self.temp.name).resolve()
        self.write("gradle/platform.properties", "enabled_platforms = fabric,forge\n")
        self.log = self.write("stage.log", "BUILD SUCCESSFUL\n")
        self.started = time.time() - 2

    def write(self, path, content):
        path = self.root / path
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_text(content, encoding="utf-8")
        return path

    def plan(self, reports=None, run="attempt"):
        return self.write("build/reports/analysis-manifest.json", json.dumps(dict(schema=1, run=run, reports=reports or [])))

    def report(self, tool="pmd", required=True, path=None):
        return dict(tool=tool, task=":common:pmdMain" if tool == "pmd" else ":cpdProductionExact",
                    module="common" if tool == "pmd" else None,
                    sourceSet="main" if tool == "pmd" else "production", mode="exact" if tool == "cpd" else None,
                    required=required, sourceCount=1 if required else 0, version="7.24.0",
                    path=path or f"build/reports/{tool}/report.xml")

    def collect(self, stage="analysis", exit_code=0):
        return DIAGNOSTICS.collect(self.root, stage, self.log, self.started, "attempt", exit_code)

    def test_real_pmd_sample_has_individual_findings_and_origin(self):
        entry = self.report()
        self.plan([entry])
        self.write(entry["path"], (FIXTURES / "pmd.xml").read_text())
        data = self.collect()
        findings = data["findings"]
        self.assertFalse(data["failed"])
        self.assertEqual(2, len(findings))
        self.assertEqual({"GodClass", "CognitiveComplexity"}, {f["rule"] for f in findings})
        self.assertEqual("common", findings[0]["module"])
        self.assertEqual("main", findings[0]["sourceSet"])
        self.assertTrue(all(f["line"] and f["evidence"]["path"] and f["id"] for f in findings))

    def test_positive_cpd_group_with_and_without_namespace(self):
        for namespace in ["", ' xmlns="https://pmd-code.org/schema/cpd-report"']:
            with self.subTest(namespace=namespace):
                entry = self.report("cpd")
                self.plan([entry])
                xml = (FIXTURES / "cpd.xml").read_text().replace("<pmd-cpd>", "<pmd-cpd" + namespace + ">")
                self.write(entry["path"], xml)
                data = self.collect()
                self.assertFalse(data["failed"])
                finding = data["findings"][0]
                self.assertEqual(120, finding["tokens"])
                self.assertEqual(2, len(finding["locations"]))
                self.assertIn("void execute", finding["fragment"])
                self.assertEqual("exact", finding["mode"])

    def test_empty_report_and_no_sources_are_distinct(self):
        entry = self.report()
        skipped = self.report("cpd", required=False)
        self.plan([entry, skipped])
        self.write(entry["path"], '<pmd xmlns="http://pmd.sourceforge.net/report/2.0.0"/>')
        data = self.collect()
        self.assertEqual([], data["findings"])
        self.assertEqual(["reported", "no-sources"], [c["status"] for c in data["coverage"]])

    def test_missing_stale_malformed_wrong_root_and_processing_reports_fail(self):
        for case in ["missing", "stale", "malformed", "wrong-root", "pmd-error", "cpd-error"]:
            with self.subTest(case=case):
                entry = self.report("cpd" if case == "cpd-error" else "pmd", path=f"build/reports/{case}.xml")
                self.plan([entry])
                if case != "missing":
                    content = {"malformed": "<pmd>", "wrong-root": "<something/>",
                               "pmd-error": '<pmd><error filename="Example.java" msg="Cannot parse source"/></pmd>',
                               "cpd-error": '<pmd-cpd><error message="Cannot tokenize source"/></pmd-cpd>'}.get(case, "<pmd/>")
                    path = self.write(entry["path"], content)
                    if case == "stale":
                        os.utime(path, (self.started - 10, self.started - 10))
                data = self.collect()
                self.assertTrue(data["failed"])
                self.assertTrue(any(f["kind"] == "report-error" for f in data["findings"]))
                self.assertEqual("error", data["coverage"][0]["status"])

    def test_missing_stale_invalid_and_escaping_manifests_fail(self):
        cases = [None, dict(schema=1, run="old", reports=[]), dict(schema=2, run="attempt", reports=[]),
                 dict(schema=1, run="attempt", reports=[self.report(path="../../external.xml")]),
                 dict(schema=1, run="attempt", reports=[dict(self.report(), required=False)])]
        for case in cases:
            with self.subTest(case=case):
                if case is not None:
                    self.write("build/reports/analysis-manifest.json", json.dumps(case))
                data = self.collect()
                self.assertTrue(data["failed"])
                self.assertEqual("collector", data["findings"][-1]["tool"])

    def test_incomplete_finding_cannot_be_a_clean_report(self):
        entry = self.report()
        self.plan([entry])
        self.write(entry["path"], '<pmd><file name="Example.java"><violation beginline="3">Missing rule</violation></file></pmd>')
        self.assertTrue(self.collect()["failed"])

    def test_compiler_context_preserves_shared_source_loader_origins(self):
        path = self.root / "common/src/main/java/Example.java"
        self.log.write_text(f"> Task :fabric:compileGametestJava\n{path}:12:4: warning: [NullAway] Required value\n value.run();\n ^\n\n> Task :forge:compileGametestJava\n{path}:12: warning: [NullAway] Required value\n", encoding="utf-8")
        data = self.collect("compile")
        self.assertEqual(["fabric", "forge"], [f["module"] for f in data["findings"]])
        self.assertEqual(["gametest", "gametest"], [f["sourceSet"] for f in data["findings"]])
        self.assertEqual(4, data["findings"][0]["column"])
        self.assertIn("value.run();", data["findings"][0]["details"])
        self.assertEqual("unknown", data["compilerCoverage"])

    def test_interleaved_loader_warning_is_attributed_by_its_module_path(self):
        own = self.root / "forge/src/gametest/java/Logic.java"
        shared = self.root / "common/src/main/java/Example.java"
        self.log.write_text(f"> Task :neoforge:compileGametestJava\n{own}:12: warning: [ReferenceEquality] Same object\n"
                            f"{shared}:3: warning: [NullAway] Required value\n", encoding="utf-8")
        data = self.collect("compile")
        origins = [(f["module"], f["sourceSet"], f["task"]) for f in data["findings"]]
        self.assertEqual([("forge", "gametest", ":forge:compileGametestJava"),
                          ("neoforge", "gametest", ":neoforge:compileGametestJava")], origins)

    def test_javadoc_warning_keeps_its_documentation_task(self):
        own = self.root / "forge/src/main/java/Api.java"
        self.log.write_text(f"> Task :forge:javadoc\n{own}:7: warning: no comment\n"
                            f"> Task :forge:gametestJavadoc\n{own}:9: warning: no comment\n", encoding="utf-8")
        data = self.collect("docs")
        self.assertEqual([":forge:javadoc", ":forge:gametestJavadoc"], [f["task"] for f in data["findings"]])
        self.assertEqual([None, None], [f["sourceSet"] for f in data["findings"]])

    def test_javadoc_warning_before_its_header_joins_the_next_javadoc_task(self):
        shared = self.root / "common/src/main/java/Memo.java"
        own = self.root / "neoforge/src/gametest/java/Tests.java"
        self.log.write_text("\n".join([
            "> Task :common:classes UP-TO-DATE", f"{shared}:29: warning: no @param for model",
            "> Task :common:javadoc", "1 warning",
            "> Task :fabric:classes UP-TO-DATE", f"{own}:13: warning: no comment",
            "> Task :neoforge:gametestJavadoc", "1 warning", ""]), encoding="utf-8")
        tasks = [f["task"] for f in self.collect("docs")["findings"]]
        self.assertEqual([":common:javadoc", ":neoforge:gametestJavadoc"], tasks)

    def test_early_javadoc_warning_keeps_its_header_when_the_next_task_cannot_own_it(self):
        own = self.root / "forge/src/main/java/Api.java"
        self.log.write_text("\n".join([
            "> Task :forge:classes", f"{own}:3: warning: [deprecation] old() is deprecated",
            f"{own}:4: warning: no comment", "> Task :fabric:javadoc",
            "> Task :fabric:classes", f"{own}:5: warning: no comment", ""]), encoding="utf-8")
        tasks = [f["task"] for f in self.collect("docs")["findings"]]
        self.assertEqual([":forge:classes", ":forge:classes", ":fabric:classes"], tasks)

    def test_early_javadoc_warning_needs_a_task_documenting_its_source_set(self):
        shared = self.root / "common/src/gametest/java/Logic.java"
        api = self.root / "common/src/main/java/Api.java"
        self.log.write_text("\n".join([
            "> Task :common:classes", f"{shared}:3: warning: no comment", "> Task :common:javadoc",
            "> Task :fabric:gametestClasses", f"{shared}:4: warning: no comment",
            f"{api}:5: warning: no comment", "> Task :fabric:gametestJavadoc",
            "> Task :forge:classes", f"{api}:6: warning: no comment", ""]), encoding="utf-8")
        tasks = [f["task"] for f in self.collect("docs")["findings"]]
        self.assertEqual([":common:classes", ":fabric:gametestJavadoc", ":fabric:gametestClasses", ":forge:classes"], tasks)

    def test_docs_stage_compile_header_keeps_rule_less_prerequisite_warnings(self):
        mixin = self.root / "fabric/src/main/java/FooMixin.java"
        shared = self.root / "common/src/main/java/Api.java"
        self.log.write_text("\n".join([
            "> Task :fabric:compileJava", f"{mixin}:12: warning: Unable to locate obfuscation mapping",
            "> Task :common:compileJava", f"{shared}:3: warning: unchecked call",
            "> Task :fabric:javadoc", "> Task :common:javadoc", ""]), encoding="utf-8")
        tasks = [f["task"] for f in self.collect("docs")["findings"]]
        self.assertEqual([":fabric:compileJava", ":common:compileJava"], tasks)

    def test_early_javadoc_warning_without_a_later_javadoc_header_keeps_its_task(self):
        api = self.root / "common/src/main/java/Api.java"
        self.log.write_text(f"> Task :common:javadoc\n> Task :common:classes\n{api}:5: warning: no comment\n",
                            encoding="utf-8")
        self.assertEqual([":common:classes"], [f["task"] for f in self.collect("docs")["findings"]])

    def test_compile_stage_never_joins_a_javadoc_task(self):
        shared = self.root / "common/src/main/java/Memo.java"
        self.log.write_text(f"> Task :common:classes\n{shared}:29: warning: no comment\n> Task :common:javadoc\n",
                            encoding="utf-8")
        self.assertEqual([":common:classes"], [f["task"] for f in self.collect("compile")["findings"]])

    def test_compile_stage_warning_before_its_header_is_attributed_by_path(self):
        own = self.root / "forge/src/main/java/Events.java"
        shared = self.root / "common/src/gametest/java/Logic.java"
        self.log.write_text(f"> Task :forge:classes\n{own}:37: warning: [ReferenceEquality] Same object\n"
                            f"> Task :common:clean\n{shared}:5: warning: [ReferenceEquality] Same object\n"
                            f"> Task :forge:javadoc\n{own}:40: warning: no comment\n", encoding="utf-8")
        data = self.collect("compile")
        origins = [(f["module"], f["sourceSet"], f["task"]) for f in data["findings"]]
        self.assertEqual([("forge", "main", ":forge:compileJava"),
                          ("common", None, ":common:clean"),
                          ("forge", None, ":forge:javadoc")], origins)

    def test_non_compile_header_outside_compile_stage_keeps_its_task(self):
        own = self.root / "forge/src/main/java/Events.java"
        self.log.write_text(f"> Task :forge:classes\n{own}:37: warning: [ReferenceEquality] Same object\n", encoding="utf-8")
        self.assertEqual([":forge:classes"], [f["task"] for f in self.collect("docs")["findings"]])

    def test_docs_stage_warning_under_a_compile_header_keeps_its_task(self):
        own = self.root / "neoforge/src/main/java/Api.java"
        self.log.write_text(f"> Task :forge:compileJava\n{own}:5: warning: no comment\n", encoding="utf-8")
        self.assertEqual([":forge:compileJava"], [f["task"] for f in self.collect("docs")["findings"]])

    def test_compile_stage_client_gametest_and_headerless_warnings_use_their_path(self):
        client = self.root / "fabric/src/clientGametest/java/Shots.java"
        self.log.write_text(f"{client}:3: warning: [deprecation] old\n"
                            f"> Task :common:compileJava\n{client}:4: warning: [deprecation] old\n", encoding="utf-8")
        tasks = [f["task"] for f in self.collect("compile")["findings"]]
        self.assertEqual([":fabric:compileClientGametestJava"] * 2, tasks)

    def test_saved_archive_failure_brief_includes_root_cause(self):
        self.log.write_text((FIXTURES / "archive-failure.log").read_text().replace("{ROOT}", str(self.root)), encoding="utf-8")
        data = self.collect("compile", 1)
        text = DIAGNOSTICS.brief(data)
        self.assertTrue(data["failed"])
        self.assertIn("forge:shadowJar", text)
        self.assertIn("FileAlreadyExistsException", text)
        self.assertIn("cannot convert AWs", text)
        self.assertNotIn("ordinary output", text)

    def test_fresh_test_failures_and_malformed_test_reports_fail(self):
        path = self.write("fabric/build/gametest-report.xml", '<testsuite><testcase classname="Example" name="roundTrip"><failure message="state changed">trace</failure></testcase></testsuite>')
        data = self.collect("gametests")
        self.assertTrue(data["failed"])
        self.assertEqual("roundTrip", data["findings"][0]["testName"])
        self.assertEqual("fabric", data["findings"][0]["module"])
        path.write_text("<testsuite>", encoding="utf-8")
        self.assertTrue(self.collect("gametests")["failed"])

    def test_namespaced_and_incomplete_test_reports_are_explicit_failures(self):
        path = self.write("fabric/build/gametest-report.xml", '<testsuite xmlns="urn:junit" failures="1"><testcase name="sample"><failure message="state changed"/></testcase></testsuite>')
        data = self.collect("gametests")
        self.assertTrue(data["failed"])
        self.assertEqual("sample", data["findings"][0]["testName"])
        path.write_text('<testsuite failures="1"/>', encoding="utf-8")
        data = self.collect("gametests")
        self.assertTrue(data["failed"])
        self.assertEqual("report-error", data["findings"][0]["kind"])

    def test_deep_exception_root_cause_survives_brief_limit(self):
        self.log.write_text("> Task :forge:runData FAILED\n" + "\n".join(f"Caused by: Wrapper{i}" for i in range(15)) + "\nCaused by: ActualRootCause\n", encoding="utf-8")
        text = DIAGNOSTICS.brief(self.collect("compile", 1))
        self.assertIn("ActualRootCause", text)
        self.assertIn("additional error entries", text)

    def test_no_baseline_previews_warnings_but_empty_baseline_diff_does_not(self):
        self.log.write_text("warning: [FixtureRule] Inspect this value\nWARNING: A native-access advisory\n", encoding="utf-8")
        data = self.collect("compile")
        self.assertEqual(["javac", "runtime"], [f["tool"] for f in data["findings"]])
        self.assertIn("NEW", DIAGNOSTICS.brief(data))
        new_index = self.write("compile-new.json", "[]")
        data = DIAGNOSTICS.collect(self.root, "compile", self.log, self.started, "attempt", 0, new_index)
        self.assertIn("NEW", DIAGNOSTICS.brief(data))  # Legacy totals do not accept structured findings.

    def test_old_test_failures_are_not_replayed_and_absence_is_unknown(self):
        path = self.write("fabric/build/gametest-report.xml", '<testsuite><testcase><failure/></testcase></testsuite>')
        os.utime(path, (self.started - 10, self.started - 10))
        data = self.collect("gametests")
        self.assertFalse(data["failed"])
        self.assertTrue(all(c["status"] == "unknown" for c in data["coverage"]))

    def test_successful_reports_do_not_change_legacy_baseline(self):
        self.plan()
        baseline = self.write(".validation/analysis-baseline.json", '{"sentinel": true}')
        before = baseline.read_bytes()
        self.collect()
        self.assertEqual(before, baseline.read_bytes())

    def test_cli_writes_bounded_brief_and_full_evidence(self):
        self.log.write_text("ordinary output\n" * 500 + "error: " + "x" * 30000 + "\n", encoding="utf-8")
        output = self.root / "compile-findings.json"
        result = subprocess.run([sys.executable, str(PROJECT / "tools/diagnostics.py"),
                                 "--root", str(self.root), "--stage", "compile", "--log", str(self.log),
                                 "--started", "2000-01-01T00:00:00+00:00", "--run", "attempt",
                                 "--exit-code", "1", "--output", str(output)], capture_output=True, text=True)
        self.assertEqual(0, result.returncode, result.stderr)
        self.assertTrue(json.loads(result.stdout)["failed"])
        self.assertGreater(len(output.read_text()), 30000)
        text = (self.root / "compile-brief.txt").read_text()
        self.assertLessEqual(len(text), 12000)
        self.assertIn("FAILED", text)

    def test_powershell_timestamp_supports_python_310_and_requires_offset(self):
        self.assertEqual(DIAGNOSTICS.started_timestamp("2000-01-01T00:00:00.123456+00:00"),
                         DIAGNOSTICS.started_timestamp("2000-01-01T00:00:00.1234567Z"))
        with self.assertRaises(ValueError):
            DIAGNOSTICS.started_timestamp("2000-01-01T00:00:00")

    def test_unclassified_failure_is_explicit(self):
        data = self.collect("compile", 7)
        self.assertTrue(data["failed"])
        self.assertIn("Unclassified native failure", DIAGNOSTICS.brief(data))


if __name__ == "__main__":
    unittest.main(failfast=True)
