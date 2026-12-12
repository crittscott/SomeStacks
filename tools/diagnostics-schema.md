# Structured diagnostics and finding baselines

`diagnostics.py` collects stage evidence without accepting findings. `finding_baseline.py` computes identities/deltas and exposes the acceptance operation used by Assess. Both use Python 3.10+ standard-library modules. Collection preserves original logs and emits a bounded brief, full findings, a comparison, and a new/changed-only review queue.

## Stage evidence: schema 2

`<stage>-findings.json` contains `schema: 2`, run/stage, native exit code, failure status, input fingerprint, compiler coverage, analyzer/test coverage, findings, legacy text-index differences and `findingComparison`. The runner validates the artifact contract and paths; collector failures produce explicit failed evidence. A report error or fresh failed test fails the stage even if the native process returned zero.

Each finding retains its tool, kind/severity, rule, loader/module, source set, observed task, source location, message and original evidence path. PMD adds priority/end line/tool version; CPD adds mode, every location, tokens/lines and the code fragment. JUnit failures retain test class/name. Evidence `id` identifies this exact record and is not its cross-run identity. Task context comes from observed log headers and can be unknown; it is not a compilation receipt.

`baselineKey` identifies context and source anchor (or CPD fragment/file multiset). `baselineContent` includes message/severity, normalized source content, tool version and configuration. Java tokens preserve literals/identifiers while ignoring whitespace/comments. Formatting, comments and line movement do not create changes. For compiler/PMD observations, a semantic edit elsewhere in the same file conservatively reopens its observed warnings, even when their own expressions are unchanged. This is deliberately conservative, not an AST equivalence claim. Moved/renamed files are not automatically matched.

Analyzer configuration fingerprints cover PMD version, Java version, rules content, and CPD mode/minimum tokens. Compiler fingerprints include platform version declarations and project build/mod scripts. Unknown source anchors or analyzer configuration prevent baseline matching. Source-less tooling observations use context/message. Errors are always actionable, never accepted as known.

## Analyzer and test coverage

`analysisReportPlan` writes `build/reports/analysis-manifest.json` before analyzers. Its schema remains 1, with the supplied run ID and report declarations: tool, task, module, sourceSet, mode, version, configuration fingerprint, sourceCount, required flag and relative report path. Positive source counts require fresh reports; empty sets explicitly declare `no-sources`. Duplicate/escaping paths, contradictory declarations, missing or stale reports, wrong XML roots, malformed findings, and processing/configuration errors fail collection.

Only fresh complete PMD/CPD scopes (`reported` or `no-sources`) in a successful stage can resolve old findings. A valid zero-finding report is evidence; an absent report is not. Failed stages resolve nothing and cannot be accepted. Compiler-unit coverage remains `unknown`; neither silence nor another warning from the same file establishes that a previous warning disappeared. Optional test XML is observed only when fresh; absence remains unknown. This phase adds no compiler-unit or native GameTest XML producer.

## Comparison artifacts

`<stage>-finding-delta.json` has schema 1, baseline attempt, new and changed finding arrays, known current IDs, resolved prior entries, notObserved prior entries, and counts. Exact matches are reserved before pairing changed content, so XML/log ordering cannot steal a later known match. Multiplicity is retained: one extra copy is new. CPD changes cannot hide behind unchanged report totals or file sets.

`<stage>-finding-new.json` contains only new and changed full records. Read it and the brief first. Known findings need not be re-reviewed without new evidence. Resolved means fresh analyzer evidence establishes absence; notObserved means no such proof exists. Neither status is a new approval.

The brief shows status/counts, at most eight errors (first four/last four for deep failures), and six new/changed previews. Failed stages include an eight-line bounded log tail. Individual values and the complete brief (12,000 characters) are capped. Full evidence stays on disk. A nonzero exit with no recognized error remains explicitly unclassified.

## Acceptance and migration

`.validation/finding-baseline.json` has schema 1, accepted change/attempt/fingerprint, and stage entries containing an exemplar finding and occurrence count. Begin freezes it into the active change; Analyze writes that frozen input beside its artifacts and never reloads a later accepted baseline during retries. Comparison does not write the accepted file.

Assess requires the current Ready receipt, both passed schema-2 Analyze stage artifacts with matching attempt/fingerprint, and complete validated structured decisions with an Accepted receipt. It atomically writes the merged structured baseline: fresh analyzer scopes replace prior observations, while unobserved compiler/other scopes remain. Unknown-anchor observations are still reviewable but are not accumulated as accepted identities. Acceptance uses the latest accepted baseline for conservative carry-forward; comparisons still use Begin's frozen snapshot. Failed or corrupt artifacts cannot update it.

The old text `.validation/analysis-baseline.json`, indexes and `*-new.json` remain compatibility artifacts. Compiler text counts are retained conservatively even if another diagnostic names the same file. Text-only PMD totals are not individual approvals: the first phase-2 Analyze requires a structured assessment. Old active changes without `findingBaseline` behave as unbaselined; their history is preserved. Schema-1 saved evidence is not silently imported as accepted schema-2 findings. Structured decisions and an evidence-bound assessment receipt now gate acceptance; see `assessment-schema.md`. The readable Markdown report is generated output, not the approval input.

## Isolated checks

- `python tools/tests/diagnostics.tests.py`: parser/CLI/report failure and brief checks.
- `python tools/tests/finding-baseline.tests.py`: identity, counts, context/configuration changes, report ordering, coverage, compiler retention, corrupt data and acceptance checks.
- `./tools/tests/validation-runner.tests.ps1`: fake Gradle workflow and baseline integration.
- `./tools/tests/analysis-manifest.tests.ps1`: actual report-plan task in an offline Java-only fixture; no Minecraft compilation or analyzer execution.
