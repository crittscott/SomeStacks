# Staged change runner: owner's guide

This guide explains how a change moves through the 1.21.11 workflow: how to start one, what each runner action does, what the states mean, and where every output goes. It describes; it does not decide. `dev/change-workflow.md` is the procedure agents follow, and `tools/validation.ps1` is the behavior. Where this guide disagrees with either, the guide is wrong.

## Who does what

| Party | Does |
| --- | --- |
| Owner | States the task, answers questions the agent cannot settle, play-tests in MultiMC, commits. |
| Implementing agent | Runs the whole workflow: Begin, edits, Format, review, Ready, Analyze, Assess, Finish, then reports. |
| Reviewer agent | A separate subagent that reads the change and writes `review-Change.md`. It edits nothing else and runs nothing. |
| Runner (`change.ps1`) | Records the change, enforces the order of steps, runs Gradle and the formatter, and keeps logs and receipts. |

Git and GitHub stay with the owner. The runner never commits. Run the runner and its PowerShell test suites in PowerShell 7 (`pwsh.exe`). The runner and test entry points require PowerShell 7; fake-wrapper child processes reuse the running PowerShell 7 executable, including 7.7 when that is the host.

`gradlews.ps1` is a separate tool: the owner's plain build, the same script every release checkout has. It runs `clean build`, `runGameTestServer`, `generateDocs` and `collectJars` and prints a PASS/FAIL summary, which the project root's batch build (`scripts/build-all.ps1`) reads. It records nothing and enforces nothing, so it never stands in for the workflow; agents use `change.ps1`.

## Starting a change

For a complete documentation cleanup, invoke `/fix-javadoc` (or ask the agent to fix all Javadocs in this checkout). It follows the ordinary change workflow but adds two runner actions. `Javadoc` runs `generateDocs` with a high warning limit, fresh documentation tasks, serial task logging and no build cache; it writes `.validation/javadoc/<run>/inventory.json` with unique source issues and all loader observations. The discovery action may compile prerequisites and requires Begin, but neither Ready nor Assess. It grants no approval and does not alter the change state or the diagnostic baseline. `JavadocCheck` runs no Gradle: it verifies current, unmodified evidence, complete task coverage and zero source-documentation issues. Missing Fabric client-annotation metadata and prerequisite diagnostics are listed separately. Ordinary Finish still permits Javadoc warnings. See `.claude/skills/fix-javadoc/SKILL.md` for batching, review and completion requirements.

In a Claude Code session opened in `1.21.11/`, type:

```
/change <what you want done>
```

For example, `/change fix the findings in reviews/Organization.md`. The `/change` skill (`.claude/skills/change/SKILL.md`) makes the agent check Status, then run Begin before its first edit, then follow the rest of the flow below.

A session opened in the mod's root folder may not list `/change`, or may list it with a folder prefix such as `/1.21.11:change`, depending on how the Claude Code version discovers skills in subfolders. If it is not listed, say instead: "In 1.21.11, implement X following dev/change-workflow.md, starting with the runner's Begin."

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
2. The agent **edits** the whole batch, including tests and docs.
3. **Format** runs the formatter.
4. A reviewer agent writes `review-Change.md`. Corrections go back through Format and re-review until it says `Verdict: Ready`.
5. **Ready** binds that review to the exact files reviewed.
6. **Analyze** compiles and runs the code checkers.
7. The agent fills the decisions file Analyze prepared, one disposition and reason per new or changed finding, and records **Assess**, which generates `review-Analysis.md`.
8. **Finish** runs module checks/unit tests, generates native data, runs GameTests, assembles archives, generates Javadoc and copies the jars.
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
| `Format` | An active change | Runs `spotlessApply`, then `python ../scripts/reflow-comments.py .`, then `spotlessApply` again only if the reflow changed a file. Records the resulting fingerprint. Compiles nothing; may be repeated. | unchanged |
| `Ready -Reviewer '...' -Report review-Change.md` | Format current for the present files; the report has a line reading exactly `Verdict: Ready` | Binds the review report (by hash) and the reviewed fingerprint. | `ready-for-analysis` |
| `Analyze [-Reason '...'] [-Clean]` | Ready current | Stage `compile` (`modkitCompile`), then stage `analysis` (`analysisReview`: PMD and CPD). Compares diagnostics with the baseline. | `analysis-assessment-required`, or `corrections-required` |
| `Assess [-Decisions <json>] [-Report review-Analysis.md] -Reason '...'` | Ready current; passing Analyze; complete nonblocking decisions for every new/changed finding | Validates exact evidence/decision binding, generates the report/receipt and merges the accepted findings into the next baseline. | `ready-for-gametests` |
| `Finish [-Reason '...']` | Ready current; Analyze on the present files; Assess of that Analyze, report unchanged | Stage `checks` (`modkitChecks`), then `data` (`modkitData`), then `gametests` (`runGameTestServer`, enabled loaders), then `package` (`modkitPackage`), then `docs` (`generateDocs`), then `jars` (`collectJars`). | `ready-for-manual-testing`, or `corrections-required` |

All Gradle stages run with `-Pquality=nullaway --continue --console=plain`. A stage that fails stops the rest. For each stage the console shows a pass or fail line, up to six previews of the non-warning diagnostics, and the paths to the full log and index. Analyze also prints structured new/changed/known/resolved/not-observed counts and the review-queue path. Legacy diagnostic counts remain compatibility output.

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
- everything under `gradle/`, `config/`, `tools/`, `dev/`, `.claude/skills/`, `docs/` (except `docs/javadoc/`), and each module's `src/`;
- each module's `build.gradle` and `gradle.properties`.

It excludes:
- root files whose names start with `review-`, `handoff` or `port-`, and `.log` files;
- `.cache` and `__pycache__` folders anywhere in the included trees;
- `.validation/`, `build/` output, `tmp/`, and generated Javadoc.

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

## The finding baseline

Assess writes `.validation/finding-baseline.json` only after both current Analyze stages pass and complete structured decisions have an Accepted receipt. Begin freezes that baseline into the change; retries compare against the frozen copy, even after an earlier assessment. Failed stages and comparisons never change acceptance.

Each stage writes `<stage>-finding-new.json` (new/changed observations only) and `<stage>-finding-delta.json` (new, changed, known, resolved and not-observed). The brief previews at most six new/changed findings. Stable identity includes context and source anchors; occurrence counts expose an additional copy. Formatting/comments/line shifts stay known, while changed message/content/configuration requires review. CPD matches include the fragment and file multiset rather than only a group count.

Fresh complete analyzer reports are authoritative for their scopes, including zero findings and no-source sets. Missing/stale/error reports never clear a baseline. Compiler-unit coverage remains unknown: a warning absent from an incremental log stays not-observed, even if another warning names the same file. Known is prior acceptance of an observation, not proof that all source compiled in this run. The first Analyze after upgrading from a text-only baseline requires one structured assessment; older PMD totals cannot be imported as individual approvals. Missing source anchors or analyzer configuration prevent a finding from becoming known.

The legacy `.validation/analysis-baseline.json`, `<stage>-diagnostics.json` and `<stage>-new.json` remain compatibility output. Compiler entries in that text baseline are merged conservatively; structured deltas drive review. No warning category is suppressed. Per-finding dispositions are validated under `tools/assessment-schema.md`; semantic correctness remains a review judgment.

## Output files

| Path | Contents | Kept |
| --- | --- | --- |
| `.validation/change.json` | The active change record: scope, ownership, Begin-time file hashes, replacement reason, baseline copy, Format/Ready/Analyze/Assess receipts, every attempt with its reason, stages, log paths and exit codes, and the state. | Replaced by the next Begin |
| `.validation/changes/<change id>.json` | A copy of every change record, rewritten on each save. | Permanently (ignored by Git) |
| `.validation/runs/<run id>/` | One directory per Format run and per Analyze or Finish attempt. | Permanently |
| `runs/<id>/format-spotless.log`, `format-reflow.log`, `format-spotless-2.log` | Format's three steps; the last exists only when the reflow changed files. | |
| `runs/<id>/<stage>.log` | Complete Gradle output for `compile`, `analysis`, `checks`, `data`, `gametests`, `package`, `docs` or `jars`. | |
| `runs/<id>/<stage>-diagnostics.json` | The deduplicated index of that log: kind (`warning`, `error`, `detail`, `summary`, `test-failure`, `report-error`), line, message, source. | |
| `runs/<id>/<stage>-new.json` | For `compile` and `analysis`: the entries beyond the baseline. Absent when the change has no baseline. | |
| `.validation/finding-baseline.json` | Accepted structured finding identities, content, context and occurrence counts. | Atomically merged at Assess |
| `runs/<id>/<stage>-finding-new.json` | The structured new/changed findings requiring assessment. | Each executed stage |
| `runs/<id>/<stage>-finding-delta.json` | Full comparison, including carried unobserved observations. | Each executed stage |
| `.validation/analysis-baseline.json` | The compatibility text-diagnostic baseline. | Merged at each Assess |
| `.validation/runner.lock` | Prevents two runner actions at once. | |
| `review-Change.md` | The focused review of the current change. Each finding has **In plain English** and **Action in plain English** lines; ends with a verdict line. | Overwritten by the next change |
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

The runner's own fixture suite is `./tools/tests/validation-runner.tests.ps1`. It copies the runner into isolated folders with a fake Gradle and a fake reflow script, and checks gating, sequencing, logs, retries, Format and the baseline. A change to `change.ps1`, `tools/` or `tests/` runs that suite before Format, since Format itself uses the changed runner. The same change updates this guide.

## Structured diagnostic evidence

Each executed stage also writes `<stage>-findings.json` and `<stage>-brief.txt` under its attempt directory. The brief is the first place to inspect a failure: it includes failed tasks, relevant exception evidence, bounded compiler context, at most six new or changed structured findings. Full logs and XML remain available by evidence path. The runner stores the findings/brief paths in each stage receipt. `<stage>-collector.log` records the standard-library Python collector itself.

The analysis stage passes its attempt ID to Gradle's lightweight `analysisReportPlan` task. That task declares required PMD/CPD XML reports and source sets with no sources in `build/reports/analysis-manifest.json`. Missing, stale, malformed or incomplete required reports fail the stage even after a zero Gradle exit. Individual PMD violations and CPD groups are recorded; finding counts alone are not the evidence. Test-report absence and compiler-unit coverage remain explicitly unknown where no contract establishes them.

Structured finding comparisons now drive assessment; known PMD/CPD findings are not reprinted as new. Report errors also appear in the legacy index. Assess, rather than collection, records acceptance. The precise schema, limits, coverage semantics and isolated test commands are in `tools/diagnostics-schema.md`.

## Structured assessment decisions

Analyze prepares `.validation/runs/<attempt>/assessment-decisions.json`. Fill each pending entry with a `retain`, `false-positive` or `already-reported` disposition and a plain-English reason. Already-reported also needs a specific reference and means no actionable work remains. Pending, fix-required and evidence-needed block assessment. An empty new/changed queue produces an empty decision list; prior known findings need no re-review.

Assess generates `review-Analysis.md` and `.validation/runs/<attempt>/assessment-receipt.json` only after every decision validates against the current full evidence. `-Report` is an output, not an approval input. Missing decisions can be regenerated without a build; existing decisions are never overwritten by preparation. A text-only Accepted verdict is insufficient. Editing decisions or their bound artifacts invalidates the receipt; source edits still require Format, review and a fresh Analyze.

Old accepted finding baselines remain usable, but old text-only assessment receipts cannot authorize a new Finish under this gate. Adoption changes the input fingerprint and requires the normal fresh validation. See `tools/assessment-schema.md` and `python tools/tests/assessment.tests.py` for the contract and isolated checks.

## Review packets and correction deltas

Begin captures actual input bytes under `.validation/review-objects`, indexed by their SHA-256 hashes. Format writes `.validation/review-packets/<id>/packet.md`, `packet.json` and `change.patch`. The bounded summary links the complete metadata and untruncated patch; binary inputs retain exact objects/hashes. Prior packet-backed reviews also provide `since-review.patch` from their actual reviewed bytes. Legacy reports remain preserved and labelled; their missing source snapshots are never invented.

`ReviewPacket [-ReviewPlan <json>] [-BeforeDirectory <directory>]` regenerates the packet without running Gradle, after current Format. Plans declare caller/reference excerpts from existing review inputs, with reasons and optional line ranges. All available required policies/orientations remain indexed; the reviewer still discovers semantic dependencies and follows those instructions. Input, packet, plan, scope or ownership changes invalidate approval.

Ready requires a complete current packet and the report's last standalone Ready verdict. It preserves the report in the object store and binds both packet and live report. Status/Analyze/Finish reject stale packet evidence. Packet generation and hashes do not judge correctness or authorize a build.

For old active changes, missing original bytes appear explicitly and block Ready. Import exact originals via `-BeforeDirectory`; only files matching Begin's recorded hashes are accepted. Unchanged current files and already-captured objects may supply matching bytes. Imports do not reset Begin or attempts, and a missing before state cannot be waived with a fabricated patch. `tools/review-packet-schema.md` documents the protocol; `python tools/tests/review-packet.tests.py` checks it without Git or Gradle.

## Separate build stages and known prerequisites

Analyze requests `modkitCompile`, which compiles every Java source set, followed by `analysisReview`. Neither requests production assembly or native data generation. Gradle retains genuine project dependencies: a common development JAR can still be needed for a loader's compiler or run classpath. Mod-owned task dependencies also remain authoritative; stage names are not a claim that arbitrary build additions cannot add prerequisites.

Finish requests `modkitChecks` (module `check` tasks), `modkitData` (configured `runData` tasks), `runGameTestServer`, `modkitPackage` (module `assemble` tasks), `generateDocs`, then `collectJars`. Unit-test execution is recorded under checks, not inferred from compilation. An empty native-data task collection is a no-op. A failure stops dependent Finish stages and preserves passing Analyze evidence. A same-input, same-analysis-session Finish retry with a specific reason reuses its earlier successful stages. Data generation that changes fingerprinted source/resources requires review and fresh Analyze rather than silently accepting changed inputs.

Before Gradle, each attempt writes `preflight.json` and `preflight.log`. The standard-library checker recognizes the known task-based Forge widener conversion forms and detects a supplied-transformer collision with exact configuration/file evidence. Under the managed guard, `forge-access-conversion` reports `supplied-transformer-preserved` when the Forge module supplies its own `accesstransformer.cfg`, and `widener-converted` when it does not and the common widener is converted as before. A packaging-only blocker is reported during Analyze, allowing compiler/static-analysis results; it blocks Finish before Gradle. Missing required configuration or a checker failure blocks either phase. Unrecognized/custom Groovy and remapping Loom's different conversion API are explicitly unknown, never certified compatible by this narrow check.

At the workspace root, `python scripts/build-report.py --workspace --root . --output .validation/build-report.json` checks the configured release list without running builds or modifying checkout records. Repeat `--release <version>` to select specific releases. The report groups matching known blockers and leaves every release's verification pending. It does not transfer a successful result between releases.

Native no-remap Forge and NeoForge `runData` tasks retain the common development JAR prerequisite, just like the client/server/GameTest launches. The mod still owns its `loom.mods` source-set membership: compiling a common resource does not establish that the loader sees it as a resource of the declaring mod.

## Worker profiles

`dev/model-profiles.md` defines the two explicit local worker profiles and `tools/model_dispatch.py` prepares/records bounded work. Dispatch receipts are separate from source-review and assessment receipts and cannot satisfy validation gates. Model selection does not change Gradle stages. The implementing agent applies proposals and follows the normal workflow; independent source review uses `default`.
