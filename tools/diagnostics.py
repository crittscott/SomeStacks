"""Collect stage evidence without changing diagnostic baselines or accepting findings.

The JSON schema and report manifest contract are documented in diagnostics-schema.md.
Only declared analyzer reports and fresh test reports are read; a missing, stale,
malformed, or incomplete required report is an explicit report-error finding.
"""

import argparse
import collections
import datetime
import hashlib
import json
from pathlib import Path
import re
import xml.etree.ElementTree as ET

import finding_baseline


ANSI = re.compile(r"\x1b\[[0-?]*[ -/]*[@-~]")
JAVA = re.compile(r"^(.+\.java):(\d+):(?:(\d+):)?\s*(warning|error):\s*(?:\[([^]]+)\]\s*)?(.*)$")
TASK = re.compile(r"^> Task (:\S+)")


def relative(root, value):
    value = str(value).replace("\\", "/")
    prefix = root.as_posix().rstrip("/") + "/"
    return value[len(prefix):] if value.lower().startswith(prefix.lower()) else value


def origin(task):
    parts = task.split(":") if task else []
    module = parts[-2] if len(parts) > 2 else None
    name = parts[-1] if parts else ""
    match = re.fullmatch(r"compile(.*)Java", name)
    source_set = (match[1][:1].lower() + match[1][1:] or "main") if match else None
    return module, source_set


def source_origin(root, path, module, source_set, task, stage):
    """Attribute a compiler finding by its source path when the path belongs to one module.

    Parallel Gradle output interleaves, and javac can print before its own task header,
    so the last header can belong to another module or be a non-compile task such as
    `:forge:classes`. A file under a loader module's own source set is compiled only by
    that module, so its path is authoritative and keeps baseline identity stable. Common
    sources are compiled by every loader too, so their task context is kept. Javadoc
    prints the same format, also before its own header, and its findings must keep their
    documentation task for the Javadoc audit, so warnings are moved only in the compile
    stage, which runs no Javadoc, and never under a Javadoc task.
    """
    if stage != "compile" or is_javadoc_task(task):
        return module, source_set, task
    match = re.match(r"([^/]+)/src/([^/]+)/java/", relative(root, path))
    if not match or match[1] == "common" or (match[1], match[2]) == (module, source_set):
        return module, source_set, task
    module, source_set = match[1], match[2]
    suffix = "" if source_set == "main" else source_set[:1].upper() + source_set[1:]
    return module, source_set, ":" + module + ":compile" + suffix + "Java"


def is_javadoc_task(task):
    return "javadoc" in (task or "").rsplit(":", 1)[-1].lower()


def documentation_origin(root, path, rule, task, upcoming):
    """Attribute an early Javadoc warning to the Javadoc task whose header follows it.

    Javadoc can print warnings before its own `> Task` header, under a preceding task
    such as `:common:classes`; the warning count follows the header. A rule-less
    warning in the docs stage under a non-Javadoc, non-compile header therefore belongs
    to the next Javadoc task, provided that task documents the file: `:<module>:javadoc`
    for a module's main sources, `:<module>:<set>Javadoc` for its other sets, and any
    loader's task for that set when the sources are common's other sets (each loader
    compiles them into its own set). Compile headers keep their prerequisite warnings,
    such as an annotation processor's. Otherwise the header context is kept.
    """
    if rule or not upcoming or is_javadoc_task(task) or re.fullmatch(r"compile\w*Java", (task or "").rsplit(":", 1)[-1]):
        return None
    match = re.match(r"([^/]+)/src/([^/]+)/java/", relative(root, path))
    parts = upcoming.rsplit(":", 2)
    if not match or len(parts) != 3:
        return None
    module, name = parts[1], parts[2]
    if not name.lower().endswith("javadoc"):
        return None
    documented_set = name[: -len("javadoc")]
    documented_set = (documented_set[:1].lower() + documented_set[1:]) or "main"
    if match[2] != documented_set:
        return None
    if match[1] != module and not (match[1] == "common" and documented_set != "main"):
        return None
    return upcoming


def collect(root, stage, log, started, run, native_exit, new_index=None, baseline=None, fingerprint=None):
    findings, coverage, seen = [], [], set()

    def add(tool, kind, message, *, task=None, module=None, source_set=None,
            file=None, line=None, column=None, rule=None, evidence=None, details=None, **extra):
        finding = dict(tool=tool, kind=kind,
                       severity="error" if kind in ("error", "report-error", "test-failure") else "warning",
                       rule=rule, module=module, sourceSet=source_set, task=task,
                       file=relative(root, file) if file else None, line=line, column=column,
                       message=message, evidence=evidence, **extra)
        if details:
            finding["details"] = details
        key = json.dumps(finding, sort_keys=True, ensure_ascii=False)
        if key not in seen:
            seen.add(key)
            # IDs identify exact evidence in this artifact, not cross-run baseline identity.
            finding["id"] = hashlib.sha256(key.encode()).hexdigest()[:24]
            findings.append(finding)

    def report_error(tool, path, message, **context):
        add(tool, "report-error", message, evidence=dict(path=relative(root, path)), **context)

    lines = [ANSI.sub("", s).strip() for s in log.read_text(encoding="utf-8-sig", errors="replace").splitlines()]
    upcoming, following = [None] * len(lines), None
    for index in range(len(lines) - 1, -1, -1):
        upcoming[index] = following
        header = TASK.match(lines[index])
        if header and is_javadoc_task(header[1]):
            following = header[1]
    task, failure_block = None, False
    for number, text in enumerate(lines, 1):
        match = TASK.match(text)
        if match:
            task = match[1]
        module, source_set = origin(task)
        evidence = dict(path=relative(root, log), line=number)
        match = JAVA.match(text)
        if match:
            path, line, column, kind, rule, message = match.groups()
            module, source_set, origin_task = source_origin(root, path, module, source_set, task, stage)
            documented = documentation_origin(root, path, rule, task, upcoming[number - 1]) if stage == "docs" else None
            if documented:
                origin_task = documented
                module, source_set = origin(documented)
            details = []
            for following in lines[number:number + 6]:
                if not following or TASK.match(following) or JAVA.match(following):
                    break
                details.append(following)
            add("javac", kind, message, task=origin_task, module=module, source_set=source_set,
                file=path, line=int(line), column=int(column) if column else None,
                rule=rule, evidence=evidence, details=details, raw=text)
        elif re.match(r"(?i)^warning:", text):
            match = re.match(r"(?i)^warning:\s*(?:\[([^]]+)\]\s*)?(.*)$", text)
            add("runtime" if text.startswith("WARNING:") else "javac", "warning", match[2], rule=match[1], task=task, module=module,
                source_set=source_set, evidence=evidence, raw=text)
        elif re.match(r"^error:", text):
            add("javac", "error", text, task=task, module=module, evidence=evidence)
        elif text == "* What went wrong:":
            failure_block = True
        elif text.startswith(("* Try:", "* Exception is:", "BUILD FAILED", "> Task ")):
            failure_block = False
            if text.endswith(" FAILED") and TASK.match(text):
                add("gradle", "error", text, task=task, module=module, evidence=evidence)
        elif text.startswith(("Caused by:", "Execution failed for task")) or (failure_block and text and not text.startswith("at ")):
            add("gradle", "error", text, task=task, module=module, evidence=evidence)

    def read_xml(path, expected_root):
        xml = ET.parse(path).getroot()
        if xml.tag.split("}")[-1] not in expected_root:
            raise ValueError("Unexpected report root: " + xml.tag)
        return xml

    def children(xml, name):
        return [node for node in xml if node.tag.split("}")[-1] == name]

    if stage == "analysis":
        manifest = root / "build/reports/analysis-manifest.json"
        try:
            plan = json.loads(manifest.read_text(encoding="utf-8-sig"))
            if not isinstance(plan, dict) or plan.get("schema") != 1 or plan.get("run") != run or not isinstance(plan.get("reports"), list):
                raise ValueError("Missing or mismatched report manifest schema/run/reports")
            report_paths = set()
            for entry in plan["reports"]:
                if not isinstance(entry, dict):
                    raise ValueError("Invalid report manifest entry")
                tool = entry.get("tool")
                context = dict(task=entry.get("task"), module=entry.get("module"), source_set=entry.get("sourceSet"))
                path = (root / entry["path"]).resolve()
                if (not path.is_relative_to(root) or tool not in ("pmd", "cpd")
                        or type(entry.get("required")) is not bool
                        or type(entry.get("sourceCount")) is not int or entry["sourceCount"] < 0
                        or entry["required"] != (entry["sourceCount"] > 0) or path in report_paths):
                    raise ValueError("Invalid or duplicate report manifest entry")
                report_paths.add(path)
                item = dict(tool=tool, task=entry.get("task"), module=entry.get("module"),
                            sourceSet=entry.get("sourceSet"), path=relative(root, path),
                            mode=entry.get("mode"), configuration=entry.get("configuration"),
                            sourceCount=entry["sourceCount"], status="no-sources" if not entry["required"] else "unknown")
                coverage.append(item)
                if not entry["required"]:
                    continue
                try:
                    if not path.is_file():
                        raise ValueError("Required report is missing")
                    if path.stat().st_mtime < started:
                        raise ValueError("Required report is stale")
                    xml = read_xml(path, {"pmd"} if tool == "pmd" else {"pmd-cpd"})
                    item["status"] = "reported"
                    for node in xml.iter():
                        if node.tag.split("}")[-1] in ("error", "configerror"):
                            report_error(tool, path, node.get("msg") or node.get("message") or " ".join(node.itertext()).strip() or "Analyzer processing error", file=node.get("filename") or node.get("file"), rule=node.get("rule"), **context)
                            item["status"] = "error"
                    if tool == "pmd":
                        for file_node in children(xml, "file"):
                            for node in children(file_node, "violation"):
                                if not file_node.get("name") or not node.get("rule"):
                                    raise ValueError("PMD finding has no source or rule")
                                add(tool, "warning", " ".join(node.itertext()).strip(), **context,
                                    file=file_node.attrib["name"], line=int(node.attrib["beginline"]),
                                    column=int(node.attrib["begincolumn"]) if node.get("begincolumn") else None,
                                    rule=node.attrib["rule"], priority=node.get("priority"),
                                    endLine=int(node.attrib["endline"]) if node.get("endline") else None,
                                    evidence=dict(path=relative(root, path)), toolVersion=entry.get("version"))
                    else:
                        for node in children(xml, "duplication"):
                            locations = [dict(file=relative(root, location.attrib["path"]), line=int(location.attrib["line"])) for location in children(node, "file")]
                            if len(locations) < 2:
                                raise ValueError("CPD group has fewer than two locations")
                            tokens, count = int(node.attrib["tokens"]), int(node.attrib["lines"])
                            add(tool, "warning", f"Duplicate group: {tokens} tokens, {count} lines", **context,
                                rule="duplication", locations=locations, tokens=tokens, lines=count,
                                mode=entry.get("mode"), toolVersion=entry.get("version"),
                                fragment=node.findtext("{*}codefragment") or node.findtext("codefragment") or "",
                                evidence=dict(path=relative(root, path)))
                except (OSError, ValueError, KeyError, ET.ParseError) as error:
                    item["status"] = "error"
                    report_error(tool, path, str(error), **context)
        except (OSError, ValueError, KeyError, TypeError) as error:
            coverage.append(dict(tool="analysis", path=relative(root, manifest), status="error"))
            report_error("collector", manifest, str(error))

    # These reports are optional unless a build contract declares them. Absence is unknown,
    # never evidence that a test suite ran or passed. Old test reports are not replayed.
    for props in (root / "gradle/platform.properties").read_text(encoding="utf-8-sig").splitlines():
        match = re.match(r"enabled_platforms\s*=\s*(.+)", props)
        if match:
            modules = list(dict.fromkeys(["common"] + [m.strip() for m in match[1].split(",")]))
            break
    else:
        raise ValueError("No enabled_platforms in gradle/platform.properties")
    for module in modules:
        candidates = list((root / module / "build/test-results").rglob("*.xml"))
        game_report = root / module / "build/gametest-report.xml"
        if game_report.is_file():
            candidates.append(game_report)
        fresh = [p for p in candidates if p.stat().st_mtime >= started]
        if stage == "gametests":
            coverage.append(dict(tool="junit", module=module, status="observed" if fresh else "unknown", reports=len(fresh)))
        for path in fresh:
            try:
                xml = read_xml(path, {"testsuite", "testsuites"})
                for test in xml.iter():
                    if test.tag.split("}")[-1] != "testcase":
                        continue
                    for failure in list(test):
                        if failure.tag.split("}")[-1] not in ("failure", "error"):
                            continue
                        add("junit", "test-failure", failure.get("message") or (failure.text or "").strip() or "Test failed",
                            module=module, rule=failure.tag.split("}")[-1], testClass=test.get("classname"),
                            testName=test.get("name"), evidence=dict(path=relative(root, path)))
                for suite in xml.iter():
                    if suite.tag.split("}")[-1] not in ("testsuite", "testsuites"):
                        continue
                    declared = int(suite.get("failures", 0)) + int(suite.get("errors", 0))
                    observed = sum(1 for test in suite.iter() if test.tag.split("}")[-1] == "testcase"
                                   for child in test if child.tag.split("}")[-1] in ("failure", "error"))
                    if declared > observed:
                        raise ValueError("Test report declares failures without corresponding failed test cases")
            except (OSError, ValueError, ET.ParseError) as error:
                report_error("junit", path, str(error), module=module)

    novel = None
    if new_index and new_index.is_file():
        novel = json.loads(new_index.read_text(encoding="utf-8-sig"))
    failed = native_exit != 0 or any(f["kind"] in ("report-error", "test-failure") for f in findings)
    data = dict(schema=2, run=run, stage=stage, nativeExitCode=native_exit, failed=failed,
                compilerCoverage="unknown", coverage=coverage, findings=findings,
                legacyNewDiagnostics=novel, analyzerBaselineComparison="unavailable", inputFingerprint=fingerprint)
    finding_baseline.identify(data, root)
    finding_baseline.compare(data, baseline)
    return data


def brief(data):
    def clip(value, size=360):
        text = " ".join(str(value).split())
        return text if len(text) <= size else text[:size - 3] + "..."

    findings = data["findings"]
    lines = [f'{data["stage"]} evidence: {"FAILED" if data["failed"] else "PASSED"}; native exit {data["nativeExitCode"]}',
             "Finding counts: " + json.dumps(dict(collections.Counter(f["tool"] + "/" + f["kind"] for f in findings)), sort_keys=True)]
    errors = [f for f in findings if f["kind"] in ("error", "report-error", "test-failure")]
    if errors:
        lines.append("Failures and exception evidence:")
        shown_errors = errors if len(errors) <= 8 else errors[:4] + errors[-4:]
        for finding in shown_errors:
            lines.append("- " + clip(f'{finding["task"] or finding["tool"]}: {finding["message"]}'))
            lines.append("  Evidence: " + clip(finding["evidence"]))
            lines.extend("  " + clip(detail, 220) for detail in finding.get("details", [])[:3])
        if len(errors) > 8:
            lines.append(f"{len(errors) - 8} additional error entries in structured findings.")
    comparison = data['findingComparison']
    lines.append('Finding baseline: ' + (comparison['baselineAttempt'] or 'unavailable; assess all observed findings'))
    lines.append('Finding delta: ' + json.dumps(comparison['counts'], sort_keys=True))
    novel = comparison['new'] + comparison['changed']
    for finding in novel[:6]:
        lines.append('- ' + finding['baselineStatus'].upper() + ' ' + clip(
            f'{finding["tool"]}/{finding["rule"]} {finding["file"] or finding.get("locations") or finding["task"]}: {finding["message"]}'))
    if len(novel) > 6:
        lines.append(f'{len(novel) - 6} additional new/changed findings in the finding-new artifact.')
    analyzer = [f for f in findings if f['tool'] in ('pmd', 'cpd')]
    if not errors and data["nativeExitCode"] != 0:
        lines.append("Unclassified native failure; inspect the bounded log tail below and the full log.")
    lines.append("Report coverage: " + json.dumps(dict(collections.Counter(c["status"] for c in data["coverage"])), sort_keys=True))
    lines.append("Compiler-unit coverage is unknown. Missing optional test reports do not establish that tests passed.")
    return "\n".join(lines) + "\n"


def started_timestamp(value):
    # PowerShell's round-trip format has seven fractional digits; Python 3.10
    # accepts microseconds. Truncation also avoids rejecting an equally fresh report.
    value = re.sub(r"(\.\d{6})\d+", r"\1", value.replace("Z", "+00:00"))
    timestamp = datetime.datetime.fromisoformat(value)
    if timestamp.tzinfo is None:
        raise ValueError("Stage start must include a UTC offset")
    return timestamp.timestamp()


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    for name in ("root", "stage", "log", "started", "run", "output"):
        parser.add_argument("--" + name, required=True)
    parser.add_argument("--exit-code", type=int, required=True)
    parser.add_argument("--new-index")
    parser.add_argument("--baseline", type=Path)
    parser.add_argument("--fingerprint")
    args = parser.parse_args()
    root, output = Path(args.root).resolve(), Path(args.output)
    started = started_timestamp(args.started)
    data = collect(root, args.stage, Path(args.log), started, args.run, args.exit_code,
                   Path(args.new_index) if args.new_index else None,
                   finding_baseline.read_baseline(args.baseline), args.fingerprint)
    output.write_text(json.dumps(data, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    delta = data["findingComparison"]
    output.with_name(args.stage + "-finding-delta.json").write_text(json.dumps(delta, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    output.with_name(args.stage + "-finding-new.json").write_text(json.dumps(delta["new"] + delta["changed"], ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    report = brief(data)
    if data["failed"]:
        tail = Path(args.log).read_text(encoding="utf-8-sig", errors="replace").splitlines()[-8:]
        report += "Bounded log tail:\n" + "\n".join(line[:360] for line in tail) + "\n"
    output.with_name(args.stage + "-brief.txt").write_text(report[:12000], encoding="utf-8")
    print(json.dumps(dict(failed=data["failed"], reportErrors=sum(f["kind"] == "report-error" for f in data["findings"])) ))


if __name__ == "__main__":
    main()
