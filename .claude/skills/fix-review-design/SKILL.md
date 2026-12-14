---
name: fix-review-design
description: Fix a batch of periodic-review findings as /fix-review does, but with a reviewed design note per lane before any code, following dev/design-before-code.md. An optional, costlier mode on trial against /fix-review; use it only when the owner asks for it by name.
disable-model-invocation: true
---

# Fix a batch of review findings, designed first

The review files: $ARGUMENTS

Follow `/fix-review` (`.claude/skills/fix-review/SKILL.md`) step by step, with the changes below. Everything it says that this file does not change still holds: the setup, the coordinator's rules, at most two agents at once, triage, lanes, validation and close. Read `dev/design-before-code.md` with `CLAUDE.md`'s required files.

This mode exists to be measured. It spends more tokens than `/fix-review` on the bet that defects found in a design cost less than defects found in code, tests or play. Record what each phase found, so the bet can be judged.

## Changes to /fix-review

**Setup.** Name the run folder `tmp/review-batch-<yyyymmdd-hhmm>-design/`.

**Lanes: replace step 9 with three phases.** The same `implementer` and the same `reviewer` stay with a lane from design to the end: resume them with SendMessage instead of starting new ones, since what they learned designing is what makes the code right.

- **Design.** Brief one `implementer` per lane to design, not code, at most two at once: the lane's triage rows in full, its file list, the owning methods from `dev/mod/orientation-code.md`, the owner's answers that apply, `dev/design-before-code.md`, and the note's path, `<run>/design-<X>.md`. It edits nothing but that note. It establishes the calling contract of every platform path its fixes touch (from `dev/platform-notes.md`, `dev/mod/mod-platform-notes.md`, or platform sources `CLAUDE.md` allows or the owner allows for the batch), writes the note: a brown-field or green-field note per finding (findings that share state or a path share one note), checks it against the topics in `dev/code-review.md`, lists the facts that belong in held files, and returns one line.
- **Design review.** Start one `reviewer` per lane on its design note, with the lane's triage rows, at most two at once. It reviews the design as `dev/design-before-code.md` "The note and the review" says, reading the code the note names, and writes `<run>/design-review-<X>.md` with the **In plain English** and **Action in plain English** lines for each finding and a standalone verdict line. Send its findings back to the same implementer to correct the note, and the corrected note to the same reviewer, until it reads `Verdict: Ready`. A finding that needs a decision `CLAUDE.md` reserves for the owner goes to the owner in one batch, as triage questions do.
- **Implementation.** Resume each lane's implementer with step 9's brief and its rules, adding: write the code the reviewed note describes; where the code must depart from it, add the change and its reason under "Changed during implementation" in the note; list in the report the facts the note established that belong in platform notes, orientation files or code comments.

**Step 10.** The held-file edits include the facts the lanes listed: platform facts in `dev/mod/mod-platform-notes.md` (general ones under "For modkit"), owners in the orientation file.

**Step 13.** Resume each lane's design reviewer for its code review. Its brief adds the lane's design note and design review: check the code does what the note says, and only that. Review `review-held.patch` with a new `reviewer` as step 13 says; it has no design note.

**Step 17.** A Finish failure that contradicts a note goes back to that lane's implementer to correct the note first, then the code; its reviewer re-reviews both.

**Step 19.** The report adds, per lane and in total: design-review findings (and how many would have reached code), code-review findings, `./check` rounds, Finish attempts and the cause of each failure, and what escaped the design review. Then append the batch's row to the trial ledger as `/fix-review` step 19 says, with mode `design` and its design-review findings.
