# Structured assessment decisions: schema 1

`assessment.py` prepares a decision template and validates assessment decisions. It runs no builds and decides no semantic disposition. The runner invokes it after Analyze and at Assess; baseline acceptance independently revalidates its receipt before writing an accepted baseline.

## Evidence context

`.validation/runs/<attempt>/assessment-input.json` records schema 1, change ID, Analyze attempt, source fingerprint, the frozen finding-baseline path/hash and both successful stage artifact paths/hashes. The runner binds the context's own hash in its analysis receipt. Artifact hashes are captured when each stage completes. Schema-1 historical stage evidence, failed stages, missing stages and mismatched fingerprints/attempts cannot be approved.

The helper checks hashes and recomputes the new/changed queue using the frozen baseline and full findings artifacts. Editing `*-finding-new.json` cannot remove required decisions. Input evidence, decisions and receipts stay under checkout `.validation`; generated reports are root-level `review-*.md` files. No source path can be selected as the generated report.

## Decision document

Analyze creates `assessment-decisions.json` beside its evidence, with schema 1, change/attempt/fingerprint, contextHash and a decisions array. Each decision contains `findingId`, `disposition` and `reason`. Already-reported adds `reference`. The decision ID set must exactly match the current new/changed queue: no missing, duplicate, unknown or extra known-finding IDs. An empty queue permits an empty array.

| Disposition | Effect | Meaning |
| --- | --- | --- |
| `pending` | Blocks | The finding has not been assessed. |
| `retain` | Acceptable with reason | Deliberate behavior or a justified nonblocking limitation. |
| `false-positive` | Acceptable with reason | The reported defect does not apply; explain why. |
| `already-reported` | Acceptable with reason and reference | A specific prior report covers it and no actionable work remains. |
| `fix-required` | Blocks | Complete the correction batch, re-review and run fresh Analyze. |
| `evidence-needed` | Blocks | Obtain the missing evidence before choosing a nonblocking disposition. |

Reasons must be nonempty plain-English strings. The tool checks presence/types and references; it cannot prove that the reasoning or an external reference is correct. It does not infer approval from rule names, complexity scores, a Markdown verdict or another release's decisions. No `fixed` shortcut approves obsolete source evidence.

## Assess and generated output

`change.ps1 Assess -Reason 'summary'` uses the prepared decisions by default. `-Decisions` selects another JSON file under `.validation`; `-Report` selects the generated Markdown output (default `review-Analysis.md`). Existing decisions are preserved during preparation. If a draft was deleted, Assess can regenerate it without another build; pending findings still block approval.

Only complete, current, nonblocking decisions produce a generated report ending `Verdict: Accepted` and an `assessment-receipt.json`. The report lists counts, IDs, diagnostic text, target locations, dispositions and reasons. Reasons are rendered as table text, so they cannot inject a standalone verdict. Receipt bindings cover context, decisions and report hashes as well as change/attempt/fingerprint. Rejected decisions leave prior generated outputs and accepted baselines unchanged.

The baseline CLI verifies the receipt and exact approved inputs again, then merges only the already-validated in-memory stage data. It cannot approve a different artifact between assessment and acceptance. Status/Finish check the saved bindings and bound context/evidence hashes; any edit invalidates assessment. Source changes independently invalidate Ready. The pure Python merge function remains available to isolated fixtures and saved-evidence experiments; it is not a workflow approval operation.

Old finding baselines remain usable and known findings stay out of the decision queue. Old text-only assessment receipts require the new gate before Finish; normal adoption already changes the input fingerprint and requires fresh Analyze. The implementing agent owns assessment judgments and resolving blockers. Manual in-game testing remains the owner's work.

## Checks

`python tools/tests/assessment.tests.py` exercises omissions, duplicates, unknown IDs, stale contexts, blocking decisions, missing reasons/references, failed evidence, editable sidecars, empty known queues, output protection and post-approval edits. `tests/validation-runner.tests.ps1` tests the same gate through fake Gradle, including baseline non-mutation and Finish/Status invalidation. Neither launches Minecraft.
