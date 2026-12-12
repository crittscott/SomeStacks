---
name: fix-javadoc
description: Fix all source Javadoc defects in this checkout using a complete inventory, bounded drafting batches and one final change workflow. Ordinary Finish remains nonblocking for Javadoc warnings.
---

# Fix all Javadocs

Follow the checkout's `/change` skill and `dev/change-workflow.md`. Read `dev/model-profiles.md`. This is an implementation request authorizing the documented runner actions, not permission for Git/GitHub actions. Work on this checkout only. Do not change Javadoc visibility, disable doclint, suppress warnings, drop source sets or alter runtime behavior to make the count fall.

## Discover once

1. Read the normal project policies and relevant ownership/orientation. Run `./change.ps1 Status`, finish any active change according to `/change`, then Begin this coherent documentation cleanup with its ownership and intended verification before editing.
2. Run `./change.ps1 Javadoc` to generate the initial complete inventory. This explicit discovery action is permitted before the source batch/review is finished; Javadoc may compile classpath prerequisites. It provides documentation evidence only and does not approve compilation, analysis or Finish. Do not run the ordinary full validation loop for every drafting batch.
3. Read the printed `inventory.json`: `issues` groups exact source-position/message duplicates across production and GameTest loader scopes, retaining each observation. Coverage must be fresh for every enabled scope. Inspect prerequisite diagnostics and annotation metadata separately; an inventory failure, unknown diagnostic or missing scope needs diagnosis, not acceptance as clean.

## Fix the complete batch

4. Group issues by source class/declaration and related callers. Use scripts to extract declarations, parameter names, return/type-parameter/throws requirements, existing comments and bounded implementation/caller evidence. Reuse `tools/model_dispatch.py` for explicit configured profiles. Do not send the full checkout/history to each worker or create one worker per warning.
5. Give `low` only bounded Javadoc drafts with exact output IDs and known implementation facts. It returns proposed comments, without source edits or approval. Route unclear API behavior, ownership questions, invalid links needing diagnosis and any required source-code change directly to `default`, preserving partial work. Never invent parameter meanings or in-game reproduction instructions merely to fill a tag.
6. Apply the complete related drafts. Deterministically check output/declaration coverage, tag names, links where locally resolvable and Java code-token equality for comment-only edits. Default handles any necessary explicit constructor declaration, preserving the implicit constructor's effective accessibility and behavior; identify these as code edits requiring ordinary review and validation. Do not remove an API or make it private just to silence documentation warnings.
7. Complete all known source-only corrections before compilation. Run Format and the normal independent focused `default` review, preserving findings and sending corrections to the same reviewer. Review the documentation against its implementation; do not repeat the author's task or audit unrelated source. Then record Ready.

## Verify once, with a bounded correction cycle if needed

8. Run Javadoc again after the completed/reviewed batch, with `-Reason` identifying the corrections or diagnostic hypothesis. Read the full current inventory and compare counts with the preserved earlier inventory; issue IDs identify positions within one run, not stable declarations after line movement. Fix every remaining actionable issue in one coherent correction batch, then Format/re-review/Ready. Retain the previous inventory and proposals; never loop on an unchanged failure.
9. Run `./change.ps1 JavadocCheck`. It succeeds only for fresh, unchanged evidence on the current source fingerprint with zero source Javadoc issues. Missing source locations and unrecognized Javadoc warnings still block. The narrow missing Fabric `EnvType.CLIENT` annotation-metadata notice is reported separately, with its count; it is not a source-documentation defect. Other warnings require diagnosis. Do not present a capped, stale or partial inventory as complete.
10. Run the ordinary Analyze, Assess and Finish workflow once for the final reviewed batch. Finish retains its ordinary nonblocking Javadoc-warning behavior. If any source changes, repeat the necessary source/review steps and obtain fresh audit evidence; `JavadocCheck` must pass on the final input fingerprint.
11. Report unique source issues before/after, raw observations by loader scope, separately retained metadata/prerequisite diagnostics, actual profiles used, validation outcome and any unresolved questions. A cleanup is complete only when JavadocCheck passes and the normal change workflow is ready for manual testing. If blocked, preserve the inventory and state exactly what remains; never declare a partial batch to be "all Javadocs fixed."
