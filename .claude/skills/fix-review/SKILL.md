---
name: fix-review
description: Fix the findings of one or more periodic-review files (`reviews/*.md`) in this checkout as one change, with delegated triage, lanes of at most two implementers on disjoint files, lane-split focused review and one validation cycle. Use when the owner asks to fix a batch of review findings; for a single finding, use /change.
---

# Fix a batch of review findings

The review files: $ARGUMENTS

This skill coordinates one change for the whole batch. Follow `/change` and `dev/change-workflow.md` for every runner rule this skill does not restate; this is an implementation request authorizing the runner, not Git or GitHub. Validation costs about the same for one finding as for thirty, which is why the batch is one change.

## Setup

1. This session's working folder must be this checkout, not the mod root: from the root, the `implementer`, `reviewer` and `drafter` agents are not found. If it is the root, stop and ask the owner to start the batch in this checkout.
2. Create `tmp/review-batch-<yyyymmdd-hhmm>/` (the run folder). Everything this skill writes goes there unless a step names another place. Keep `token-log.md` in it: the batch's start time as ISO 8601 with its offset (`Get-Date -Format o`), the session id (the first line `python -I tools/token_usage.py current` prints), phase start and end times, your context at each phase boundary (`get_usage` where the app offers it), every runner action and `./check` run with its outcome.
3. Prefix every scratch script with `rb-` and the phase, so agents sharing the scratchpad cannot overwrite yours. Preserve each file's existing line endings in scripted edits.

## How the coordinator works

- Read `CLAUDE.md`'s required files once. Never read production source or whole review files; triage and lanes do that.
- Do no lane work. Keep runner actions, small merges and the held-file edits that must come last.
- Read runner output through `<stage>-brief.txt` and `*-finding-new.json`, in bounded excerpts. Read `./change.ps1 Status` output once per phase, not repeatedly.
- At most two agents run at once, in all phases. Count running agents before starting one.
- Above 70% context, write the state into `report.md` and tell the owner instead of drifting into compaction.

## Triage

4. Run `./change.ps1 Status` and settle any active change as `/change` step 2 says. Then run `python -I tools/review_flags.py record`, which moves the owner's "Not a problem" flags into `dev/mod/mod-review-decisions.md`; if it exits 1, report its errors to the owner and stop.
5. Start two `reviewer` agents, splitting the review files between them; give a large architectural file (organization, loader divergence) an agent of its own when there are several. Brief each: a finding carrying a `**Not a problem (recorded):**` line was rejected by the owner and gets the verdict `rejected: owner: <reason>` without verification; verify every other finding in its files against the current code, `dev/code-review-decisions.md` and `dev/mod/mod-review-decisions.md`, edit nothing, and write `triage-<agent>.md` in the run folder as one Markdown table with columns `id | verdict | files | fix`. The verdict is `confirmed`, `rejected: <reason>` or `needs-owner: <question>`. Use `needs-owner` only for a decision `CLAUDE.md` "Decisions" gives the owner; a finding you cannot prove either way is `confirmed` or `rejected` on your best judgment, with the assumption in the reason or fix. Files lists, separated by semicolons and as checkout-relative paths, every file the fix touches, including tests, each loader's wrappers and docs. Fix is one line. Prefix each id with its review file's short name when ids could repeat.
6. Concatenate the tables into `triage.md`. Change any `needs-owner` row whose question is not a decision `CLAUDE.md` "Decisions" gives the owner to `confirmed` or `rejected` on your own judgment. Ask the owner every remaining `needs-owner` question in one batch (one AskUserQuestion call of up to four questions, repeated only if more remain), with the finding and the evidence in each question. Before asking an API fact, check whether this checkout already answers it (run directories, generated configs, platform notes, existing code); do not decompile anything to find out. Record each answer as the row's new verdict and fix. State any permission the owner grants as the owner's in later briefs.
7. Run `./change.ps1 Begin -Scope '...' -Ownership '...'` once, naming every review file and the confirmed finding ids.

## Lanes

8. Choose the held files: the orientation files, `CHANGELOG.md` or its equivalent, platform notes, the review-decision files, and any file touched by many fixes that no lane should own (such as a central class every lane changes). Run `python -I tools/review_batch.py lanes <run>/triage.md <run> --hold <files...>`. It groups findings that share a file, splits any group larger than an even share so the halves share the fewest files, and writes `partition.md` and `partition.json`. Read `partition.md` before any spawn.
9. Brief one `implementer` per lane, and run them at most two at once. Each brief is self-contained: the lane's triage rows in full, its file list, the cut files it owns, the edits it must report instead of making (with the target files), the owning methods from `dev/mod/orientation-code.md` "Where decisions live" for its area, and the owner's answers that apply. Tell it:
   - Edit only the lane's files. An edit needed elsewhere, including a held or cut file it does not own, comes back as exact text in its report: the file, the anchor text and the replacement.
   - Do not run `./check`, `change.ps1`, Gradle or Git; the coordinator runs `./check` once both lanes are done. This overrides the agent's own `./check` rule.
   - Say when a change in its lane will break a test or caller in another lane's files.
   - For each new or changed test, list its loader-specific risks and the API facts behind them.
   - Write its report to `<run>/lane<X>-report.md` and return one line.
10. When both lanes are done, apply the reported cross-lane edits by script, then the held-file edits that need code facts. Give docs-only work, including trimming orientation files back under their size limits, to one `drafter` with the facts and a size-measuring one-liner it can ask you to run.

## Check, format, review

11. Run `./check` and fix or send back every `BLOCK` line before Format. If a fix can only pass by changing the baseline or exclusions (common with per-loader registration code), stop and ask the owner; agents never change them.
12. Run `./change.ps1 Format`. Run `python -I tools/review_batch.py slice <packet>/change.patch <run>/partition.json <run>` and give every file in `review-unassigned.patch` a lane with `--assign LANE=PATH`, rerunning until it is empty. For a mechanical rename that touched many files, give the reviewer a one-line summary and the list of names instead of those hunks.
13. Start one `reviewer` per lane slice, two at once, plus one for `review-held.patch` when it has code. Each brief: follow "Independent focused review" in `dev/change-workflow.md` for its slice, the lane's triage rows as the objective, and write `<run>/review-<X>.md` with the **In plain English** and **Action in plain English** lines and a standalone verdict line.
14. Send each lane's actionable findings back to that lane's implementer (resume it with SendMessage), then rerun `./check` and Format. Slice the new packet's `since-review.patch` with `--prefix delta-` and send each lane's delta to the same reviewer, resumed, for re-review. Repeat until every lane reads `Verdict: Ready`.
15. Merge the lane reports into `review-Change.md` in the checkout (rename any earlier one to `review-Change-previous.md`), keeping the finding numbers, each lane's final verdict, and one overall standalone verdict line. Run `./change.ps1 Ready -Reviewer 'lane reviewers' -Report review-Change.md`.

## Validate

16. Run `./change.ps1 Analyze` in the background. Run `python -I tools/review_batch.py findings <attempt dir>` for the grouped list of decisions to make. Write `<run>/assess-rules.json`, one rule per group of findings that share a reason, each reason specific to that group (which finding's fix moved the metric, which loader APIs force the repetition); see `tools/review_batch.py` for the format. Run `python -I tools/review_batch.py assess <attempt dir> <run>/assess-rules.json`; it writes nothing while any finding matches no rule. Check its output, then run `./change.ps1 Assess -Reason '...'` as a separate command, never chained after a script.
17. Run `./change.ps1 Finish` in the background. On failure, follow `/change` step 13 through the lanes: each failure goes to the lane that owns its file, with the failure and the lane's current delta, then `./check`, Format, delta re-review and Ready before the retry.

## Close

18. Have a `drafter` add a Verdict line and a Fix line under every finding in each review file, keeping the original text, from `triage.md`, the owner's answers and the lane reports.
19. Write `<run>/report.md`: findings fixed, rejected (with reasons) and left open; owner decisions; runner attempts and their reasons; the in-game checks left for the owner; and token use, the table `python -I tools/token_usage.py <session id> --since <batch start>` prints. Append one row to `dev/mod/fix-review-trials.md`, which compares this skill with `/fix-review-design` (create it with this header when missing): `| date | mode | review files | fixed | rejected or dropped | design-review findings | code-review findings | ./check runs | Finish attempts | effective tokens | effective tokens per fix |`. Mode is `plain` here and design-review findings `-`; code-review findings are the actionable findings of every step 13 and 14 round, ./check runs and Finish attempts come from `token-log.md`, and effective tokens are the table's total. End your final message with the path to `report.md`, since a parent session sees only the start of it.
