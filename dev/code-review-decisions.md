# Code review decisions

Settled review policy and accepted behavior for this project. Read this before reviewing or implementing a finding. These decisions override general preferences in the review prompt, CLAUDE.md, and dev/code-conventions.md where they conflict. A new, demonstrated defect may justify revisiting a decision; preference, speculation, and a different architecture do not.

This mod's accepted behavior and decisions are in `dev/mod/mod-review-decisions.md`; read both, and a specific decision there overrides a general one here.

These decisions apply across release checkouts where the relevant behavior exists. API names, implementation observations, follow-up work, and verification claims in these files come from the checkout that recorded them unless explicitly scoped otherwise; they do not establish another checkout's implementation or verification status. Preserve that checkout's working APIs, target versions, and optional-mod settings, and consult its platform notes. An accepted integration placement does not require adding an integration to versions where it is absent.

## Review scope

- Preserve review findings, their original numbering, and follow-up items for cross-version handoff. Add a verdict to each assessed finding; when fixed, describe the implemented fix, relevant invariants, and verification status. Retain rejected findings with their reasons and qualify superseded claims explicitly rather than deleting or silently rewriting them. The verdict distinguishes the original review from the current code. A later verdict or correction takes precedence over the retained original summary, consequence, and proposed action; those original passages are not instructions to implement rejected work. This retention policy follows the owner's instruction and supersedes the earlier removal policy.
- The owner rejects a periodic-review finding by adding `- **Not a problem:** <reason>` to it in its review file. `tools/review_flags.py record` copies each flagged finding into `dev/mod/mod-review-decisions.md` under "Findings the owner judged not a problem" and marks the flag recorded. Such an entry settles the defect it names wherever that defect recurs; it does not cover other defects in the same code. Do not reword or generalize an entry; the reason is the owner's.
- Trust our code, Minecraft, loaders, and other mods unless a relevant behavior is known to be unreliable or unguaranteed. Filesystem operations and reflective integration boundaries can need failure handling. A client or server across the network remains untrusted.
- Keep effort proportional to a Minecraft mod. A theoretical edge case is not an actionable defect without a realistic consequence.
- A working deliberate choice is not a finding merely because another implementation is more conventional. General principles do not override the specific decisions below or in `dev/mod/mod-review-decisions.md`.
- Distinguish a demonstrated behavioral defect, a maintenance risk, and an implementation preference. State what the project code establishes and which additional platform fact the claimed consequence depends on. A confirmed code shape does not make a recalled runtime consequence confirmed.
- Keep implementation status separate from verification status. A fix may be implemented while its runtime consequence remains unverified. Compilation, callback tests, complete lifecycle tests, and multiplayer observation establish different things.

## Development and build

- Implementation in a release checkout follows dev/change-workflow.md autonomously: provisional edits, independent focused review, then staged validation through change.ps1. Batch all known work before each compilation attempt and record a substantive reason for retries. The owner retains manual in-game testing. This authorization overrides older manual-only Gradle instructions; Git/GitHub restrictions remain.
- Error Prone stays a routine advisory review alongside Spotless where configured. Keep its findings as warnings, leave `-Werror` off, and do not promote checks to errors. Fix demonstrated problems and document positively justified exceptions locally using the annotation guidance in `dev/code-conventions.md`; automatic source rewriting remains off.
- Manual play-testing uses MultiMC, not the development runServer environment. The GameTest development world is disposable and may be deleted by the test helper.
- Keep build environments as close across Minecraft versions as reasonable. Inactive cross-version Gradle branches, plugin declarations, pack-format fields, and separate Mixin Java settings are acceptable consequences.

## Organization and naming

- Do not require a rewrite, a universal platform holder, or a merger of services solely to reduce file count. Preserve coherent responsibilities, forced Architectury implementations, and optional-library loading boundaries. Consolidate demonstrated duplicated decisions where they belong.

## Commands and player experience

- There is one command root, the mod's own. Keep the client/server routing needed to support it. Do not propose a second root to simplify the code.
- Code complexity may support a simpler player interface.

## Rendering and integration

- Do not remove third-party integration guards on an unverified contract.

## Data and networking

- Do not add required dependencies, including Forge Config API Port.

## Tests and logging

- Existing access to production logic retained for headless tests is accepted where the ordinary entry point requires a live client or connection. This permits access to the existing behavior, not test-only production behavior, configurable lifetimes, fake clocks, or permanent refusal listeners. Keep test fixtures and adapters in test source.

## Evidence and remaining work

The decisions above do not prove an unexamined API contract. The individual review reports retain implementation follow-up and explicitly unverified checks. Preserve working behavior until permitted source or an in-game check justifies a change. Successful builds do not settle an unverified runtime claim.
