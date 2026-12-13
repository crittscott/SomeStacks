---
name: change
description: Implement a code, resource, build, or instruction change in this 1.20.1 checkout through dev/change-workflow.md and the change.ps1 staged runner, from Begin through Finish. Use for any implementation request here, such as fixing review findings or adding a feature; not for discussion or read-only review.
---

# Implement a change through the staged workflow

The task: $ARGUMENTS

Follow `dev/change-workflow.md`; this skill is its checklist, not a replacement. Run every command from this checkout. The runner is authorized here; Git and GitHub are not.

## Before any edit

1. Read `dev/model-profiles.md`, `CLAUDE.md`, `dev/mod/mod-notes.md`, `dev/change-workflow.md`, `dev/code-conventions.md`, `dev/design-before-code.md`, `dev/mod/mod-conventions.md`, `dev/code-review-decisions.md`, and `dev/mod/mod-review-decisions.md`, plus the `orientation-*.md`, `dev/platform-notes.md`, and `dev/mod/mod-platform-notes.md` parts the task touches.
2. Run `./change.ps1 Status`. If the active change is not `ready-for-manual-testing`, finish it, or ask the owner whether this task replaces it; a replacement needs `-Reason`.
3. Delete any `.validation/design.md` a previous change left. Design the change under `dev/design-before-code.md`: establish the platform calling contracts it depends on, then write `.validation/design.md` (brown-field or green-field, scaled to the change; none for a literal fix), naming the owning methods, alternatives, consumers on both loaders, removals and verification, and check it against the topics in `dev/code-review.md`.
4. Run `./change.ps1 Begin -Scope '...' -Ownership '...'` with what step 3 found. Begin comes before the first edit: its baseline is what the reviewer and `Status` compare against.

## Edit, format, review

5. Complete the whole batch: callers, both loaders, tests, resources, docs, and orientation files (within their size limits). Search for every renamed or removed name.
6. If the change touches `change.ps1` or `tools/`, run `./tools/tests/validation-runner.tests.ps1` first, since Format already uses the changed runner, and update `dev/runner-guide.md` to match. Then run `./change.ps1 Format`, which prepares the review packet; resolve any missing before-evidence before Ready.
7. Delegate one independent focused review to a subagent using the configured `default` profile. Brief it with the design note, the generated packet, full change patch, verified since-review delta when present, objective, ownership findings and declared caller evidence; tell it to review the design before the patch, to follow the "Independent focused review" section of `dev/change-workflow.md`, write `review-Change.md` with an **In plain English** line and an **Action in plain English** line for every finding, end with a standalone verdict line, and not edit code or run Gradle. For a trivial literal change, perform and record the short check yourself instead.
8. Fix every actionable finding, rerun Format, and send the corrections back to the same reviewer until it returns `Verdict: Ready`.
9. Run `./change.ps1 Ready -Reviewer '...' -Report review-Change.md`.

## Validate

10. Run `./change.ps1 Analyze` in the background. Read each stage's `<stage>-brief.txt` and `<stage>-finding-new.json` first; assess every new or changed finding. Known findings need not be re-reviewed; not-observed compiler findings are not resolved. Assess (step 11) merges the accepted diagnostics into the next change's baseline.
11. Fill the generated `.validation/runs/<attempt>/assessment-decisions.json`: a supported disposition and plain-English reason for every new/changed finding; unresolved fixes/evidence gaps block advancement. Run `./change.ps1 Assess -Reason '...'`; it validates the decisions and generates `review-Analysis.md`. Do not hand-write an Accepted verdict to bypass this gate.
12. Run `./change.ps1 Finish` in the background.
13. On any failure: inventory every distinct failure, fix them all, rerun Format, get the corrections re-reviewed, record Ready, and retry with `-Reason`. Never retry an unchanged failure without a new diagnostic hypothesis.

## Hand off

14. Move what the design note established to its homes (platform notes, orientation files, code comments) and delete `.validation/design.md`. Run `./change.ps1 Status` and report the state, attempts and their reasons, diagnostic decisions, recalled API facts the change depends on, and the in-game checks left for the owner. Keep compilation, automated tests, and manual verification distinct.
15. When the task fixes review findings, add Verdict and Fix lines to each finding in that review file without removing the original text.
