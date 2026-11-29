# Staged change runner: owner's guide

This guide explains how a change moves through the 1.21.11 workflow: how to start one, what each runner action does, what the states mean, and where every output goes. It describes; it does not decide. `change-workflow.md` is the procedure agents follow, and `tools/validation.ps1` is the behavior. Where this guide disagrees with either, the guide is wrong.

## Who does what

| Party | Does |
| --- | --- |
| Owner | States the task, answers questions the agent cannot settle, play-tests in MultiMC, commits. |
| Implementing agent | Runs the whole workflow: Begin, edits, Format, review, Ready, Analyze, Assess, Finish, then reports. |
| Reviewer agent | A separate subagent that reads the change and writes `review-Change.md`. It edits nothing else and runs nothing. |
| Runner (`change.ps1`) | Records the change, enforces the order of steps, runs Gradle and the formatter, and keeps logs and receipts. |

Git and GitHub stay with the owner. The runner never commits.

`gradlews.ps1` is a separate tool: the owner's plain build, the same script every release checkout has. It runs `clean build`, `runGameTestServer`, `generateDocs` and `collectJars` and prints a PASS/FAIL summary, which the project root's batch build reads. It records nothing and enforces nothing, so it never stands in for the workflow; agents use `change.ps1`.

## Starting a change

In a Claude Code session opened in `1.21.11/`, type:

```
/change <what you want done>
```

For example, `/change fix the findings in review-Organization.md`. The `/change` skill (`.claude/skills/change/SKILL.md`) makes the agent check Status, then run Begin before its first edit, then follow the rest of the flow below.

A session opened in the mod's root folder may not list `/change`, or may list it with a folder prefix such as `/1.21.11:change`, depending on how the Claude Code version discovers skills in subfolders. If it is not listed, say instead: "In 1.21.11, implement X following change-workflow.md, starting with the runner's Begin."

Discussion and read-only reviews do not use the runner.

## The flow

```mermaid
stateDiagram-v2
    [*] --> draft: Begin
    draft --> draft: edit, Format, review
    draft --> ready_for_analysis: Ready
    ready_for_analysis --> analysis_assessment_required: Analyze passes
    ready_for_analysis --> corrections_required: Analyze fails
    analysis_assessment_required --> ready_for_gametests: Assess
    ready_for_gametests --> ready_for_manual_testing: Finish passes
    ready_for_gametests --> corrections_required: Finish fails
    corrections_required --> ready_for_analysis: edit, Format, re-review, Ready
    corrections_required --> analysis_assessment_required: Analyze -Reason passes, files unchanged
    corrections_required --> ready_for_manual_testing: Finish -Reason passes, files unchanged
    ready_for_manual_testing --> ready_for_analysis: play-test problem, then edit, Format, re-review, Ready
    ready_for_manual_testing --> [*]: next Begin
```

In words:

1. **Begin** records what the change is for and a fingerprint of every input file.
2. The agent **edits** the whole batch, including tests, docs and `build-env/` copies.
3. **Format** runs the formatter.
4. A reviewer agent writes `review-Change.md`. Corrections go back through Format and re-review until it says `Verdict: Ready`.
5. **Ready** binds that review to the exact files reviewed.
6. **Analyze** compiles and runs the code checkers.
7. The agent writes `review-Analysis.md` and records **Assess**.
8. **Finish** runs GameTests, generates Javadoc and copies the jars.
9. The owner play-tests.

A failure goes one of two ways:
- **No file needs to change.** For example, an interrupted run or a tool or environment problem. Retry the same action with `-Reason`. Format and Ready still stand. A failed Analyze has cleared the analysis and assessment receipts, so Assess is recorded again once the retry passes; a failed Finish keeps them, and its retry reuses the stages that already passed.
- **A fix needs edits.** Every edit invalidates the review, so the loop is: edit, Format, re-review, Ready, then Analyze with `-Reason`, Assess, and Finish.

At any state, Begin with `-Reason` replaces an unfinished change with a new one; the diagram leaves those edges out.

## Actions

Run each as `./change.ps1 <Action> [parameters]` from `1.21.11/`. Every action except Begin and Status needs an active change.

| Action | Needs | Does | State afterward |
| --- | --- | --- | --- |
| `Status` (default) | nothing | Prints the change, its state, the current fingerprint, whether Format is current, the diagnostic baseline, and every input changed since Begin. Changes nothing. | unchanged |
| `Begin -Scope '...' -Ownership '...'` | No active change, or one at `ready-for-manual-testing`; otherwise also `-Reason` to replace it | Starts a new change record: scope, ownership, a hash of every input file, and a copy of the diagnostic baseline. | `draft` |
| `Format` | An active change | Runs `spotlessApply`, then `python ../reflow-comments.py .`, then `spotlessApply` again only if the reflow changed a file. Records the resulting fingerprint. Compiles nothing; may be repeated. | unchanged |
| `Ready -Reviewer '...' -Report review-Change.md` | Format current for the present files; the report has a line reading exactly `Verdict: Ready` | Binds the review report (by hash) and the reviewed fingerprint. | `ready-for-analysis` |
| `Analyze [-Reason '...'] [-Clean]` | Ready current | Stage `compile` (`build compileGametestJava`), then stage `analysis` (`analysisReview`: PMD and CPD). Compares diagnostics with the baseline. | `analysis-assessment-required`, or `corrections-required` |
| `Assess -Report review-Analysis.md -Reason '...'` | Ready current; a passing Analyze on the present files; the report has `Verdict: Accepted` | Binds the assessment and merges the accepted diagnostics into the next change's baseline. | `ready-for-gametests` |
| `Finish [-Reason '...']` | Ready current; Analyze on the present files; Assess of that Analyze, report unchanged | Stage `gametests` (`runGameTestServer`, both loaders), then `docs` (`generateDocs`), then `jars` (`collectJars`). | `ready-for-manual-testing`, or `corrections-required` |

All Gradle stages run with `-Pquality=nullaway --continue --console=plain`. A stage that fails stops the rest. For each stage the console shows a pass or fail line, up to six previews of the non-warning diagnostics, and the paths to the full log and index. Analyze also prints how many diagnostics are new against the baseline (or that there is none), with up to six of them marked NEW.

## States

The record's own states:

| State | Meaning |
| --- | --- |
| `draft` | Begun; not yet reviewed and bound with Ready. |
| `ready-for-analysis` | Ready recorded for the current files. |
| `validating` | Analyze or Finish is running. If it stays here, a run was interrupted. |
| `corrections-required` | A stage failed, or input files changed while a stage ran. |
| `analysis-assessment-required` | Analyze passed; its diagnostics need assessing. |
| `ready-for-gametests` | Assess recorded; Finish may run. |
| `ready-for-manual-testing` | Finish passed. The change is complete as far as automation goes. |

Status also reports two derived states when a receipt no longer matches the files:

| Status shows | Because |
| --- | --- |
| `review-required` | Input files changed since Ready, or `review-Change.md` changed since Ready. |
| `analysis-assessment-required` | `review-Analysis.md` changed since Assess. |

When a derived state appears, Status also prints the recorded state and the reason it is stale.

## What counts as an input

The fingerprint covers what a change could alter:
- root files ending `.md`, `.gradle`, `.properties`, `.ps1`, `.py`, `.json`, `.yml` or `.bat`, plus `gradlew`, `.gitignore` and `.gitattributes` (`.yml` covers `.copier-answers.yml`, so moving to another modkit version counts as a change);
- everything under `gradle/`, `config/`, `tools/`, `tests/`, `.claude/skills/`, `docs/` (except `docs/javadoc/`), and each module's `src/`;
- each module's `build.gradle` and `gradle.properties`.

It excludes:
- root files whose names start with `review-`, `handoff` or `port-`, and `.log` files;
- `.cache` and `__pycache__` folders anywhere in the included trees;
- `.validation/`, `build/` output, `build-env/`, `tmp/`, and generated Javadoc.

Consequences:
- **Edits after Format** need Format again.
- **Edits after Ready** need a new review and Ready.
- **Edits after Analyze or Assess** need Analyze again, since those receipts belong to the old files.
- **Editing either review report** after its receipt makes that receipt stale.
- **Review reports and generated Javadoc** never change the fingerprint, so writing them leaves Format and the file-based receipts intact.

## Retries, reuse and cleaning

- **Reasons.** Once a change has attempted Analyze, every later Analyze needs `-Reason`, and the same holds for Finish. The reason states what was corrected, or what new hypothesis the run tests. An unchanged failure is never rerun without one.
- **Reuse.** Analyze on files it already passed returns the earlier result unless given `-Reason` or `-Clean`. Finish on a change already at `ready-for-manual-testing` does the same. Within one Analyze session, Finish reuses stages that already passed for identical files, so a docs failure does not rerun GameTests.
- **Clean.** `-Clean` exists only on Analyze, requires `-Reason`, and adds Gradle's `clean` to the compile stage. Ordinary corrections never clean.
- **Replacing a change.** Begin while a change is unfinished needs `-Reason` saying why the owner replaced it. Begin is never a way to erase failed attempts.

## The diagnostic baseline

The baseline is the list of compiler and checker messages already accepted, so a change's assessment can concentrate on what it introduced.

- **Recording.** Assess merges the accepted run into `.validation/analysis-baseline.json`. Each message becomes a key: checkout-relative paths, no Java line numbers, and a count of how often it occurs.
- **Only what ran.** Gradle prints diagnostics only for work it redid: warnings for the files it recompiled, and PMD totals for the modules it rechecked. So each key has a scope: the Java file it names, or for a message naming no file, its text with numbers masked (one scope per PMD report, for example). A scope missing from the accepted run keeps its earlier entries, so an up-to-date build forgets nothing; a scope present takes the run's keys and counts, so a changed PMD total replaces the old one.
- **Frozen per change.** Begin copies the baseline into the change. Every Analyze of that change, retries included, compares with that copy.
- **Reporting.** Each Analyze stage writes `<stage>-new.json` listing every message beyond the baseline's count, and the console reports how many there are. A message that only moved lines stays known. A second copy of a known message, or one in moved or renamed code, counts as new.
- **No baseline.** A change begun before any Assess has no baseline; the console says so, and every entry is assessed.

Known limits:
- **Vanished messages stay.** A warning fixed as the last one in its file, lost when its file was deleted or renamed, or a message naming no file that stops appearing, stays in the baseline: the runner cannot tell "gone" from "not rerun". If it returns, it will not be flagged as new.

## Output files

| Path | Contents | Kept |
| --- | --- | --- |
| `.validation/change.json` | The active change record: scope, ownership, Begin-time file hashes, replacement reason, baseline copy, Format/Ready/Analyze/Assess receipts, every attempt with its reason, stages, log paths and exit codes, and the state. | Replaced by the next Begin |
| `.validation/changes/<change id>.json` | A copy of every change record, rewritten on each save. | Permanently (ignored by Git) |
| `.validation/runs/<run id>/` | One directory per Format run and per Analyze or Finish attempt. | Permanently |
| `runs/<id>/format-spotless.log`, `format-reflow.log`, `format-spotless-2.log` | Format's three steps; the last exists only when the reflow changed files. | |
| `runs/<id>/<stage>.log` | Complete Gradle output for `compile`, `analysis`, `gametests`, `docs` or `jars`. | |
| `runs/<id>/<stage>-diagnostics.json` | The deduplicated index of that log: kind (`warning`, `error`, `detail`, `summary`, `test-failure`, `report-error`), line, message, source. | |
| `runs/<id>/<stage>-new.json` | For `compile` and `analysis`: the entries beyond the baseline. Absent when the change has no baseline. | |
| `.validation/analysis-baseline.json` | The accepted-diagnostics baseline. | Merged at each Assess |
| `.validation/runner.lock` | Prevents two runner actions at once. | |
| `review-Change.md` | The focused review of the current change. Each finding has an **In plain English** line; ends with a verdict line. | Overwritten by the next change |
| `review-Analysis.md` | The diagnostic assessment of the current change, with a plain-English sentence per decision; ends with `Verdict: Accepted`. | Overwritten by the next change |
| `build/reports/pmd/<module>/<sourceSet>.html`, `.xml` | PMD results. | Until the next analysis |
| `build/reports/cpd/<production or tests>-<exact or approximate>.txt`, `.xml` | Duplicate-code results. | Until the next analysis |
| `docs/javadoc/` | Generated Javadoc from Finish. | Regenerated by Finish |
| `../jars/` | Production jars copied by Finish for local launchers. | Overwritten by Finish |
| `tmp/validation-tests/<id>/` | Fixtures from the runner's own test suite. | Ignored; deletable |

Test failures are found through the GameTest and JUnit XML reports Gradle writes in each module's `build/` folder. Only reports written during the current stage count, so an old failure cannot fail a new run.

## After Finish

`ready-for-manual-testing` is the end of automation. The agent's report lists what compiled, what tests passed, and which in-game checks remain.

- **Play-testing finds a problem.** It stays in the same change: edit, Format, re-review, Ready, Analyze with `-Reason`, Assess, and Finish with `-Reason`.
- **The change is good.** Commit it when you choose. The next Begin starts a new change, and the old record remains under `.validation/changes/`.

To see where things stand at any time, run `./change.ps1 Status`.

## Changing the runner

The runner's own fixture suite is `./tests/validation-runner.tests.ps1`. It copies the runner into isolated folders with a fake Gradle and a fake reflow script, and checks gating, sequencing, logs, retries, Format and the baseline. A change to `change.ps1`, `tools/` or `tests/` runs that suite before Format, since Format itself uses the changed runner. The same change updates this guide.
