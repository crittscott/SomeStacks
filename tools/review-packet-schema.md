# Review packets: schema 1

`review_packet.py` assembles source-review evidence. It uses standard Python libraries and runs no Git or build tasks. It neither judges code nor automatically approves a change.

## Input capture

Begin's existing input manifest remains authoritative: checkout-relative paths and raw-byte SHA-256 hashes, in the same order used by the runner's fingerprint. Every input's actual bytes are captured under `.validation/review-objects/<hash>`. An existing object must still match its hash; corruption is never silently overwritten. Snapshots record the change, fingerprint, paths, hashes and object bindings. Binary resources are copied as bytes, never unpacked or interpreted as source.

Older active changes can have only their original manifest. Format builds an explicitly incomplete packet when changed/removed inputs have no matching old bytes. Matching immutable objects or unchanged current files can supply exact originals. `ReviewPacket -BeforeDirectory <directory>` imports additional originals by relative path only if their raw hashes match Begin. A wrong file is not accepted as a guess. Imports preserve the original baseline and attempts. Missing changed-input bytes block Ready.

## Packet files

Format creates an immutable content-derived packet directory under `.validation/review-packets`. Its hash-bound `packet.json` records:

- Change/fingerprint and scope/ownership text.
- Original/current input snapshots, changed paths and missing-before coverage.
- A prior reviewed packet and preserved report when available; mismatched legacy report hashes are labelled explicitly.
- Declared reference ranges/reasons and every available required policy/orientation input.
- Copies of available prior diagnostic artifacts, each labelled with its original input fingerprint and whether it matches current source. Missing historical artifacts remain unknown; they are not successful validation evidence.
- Output hashes for the summary and patches.

`change.patch` includes the complete available text change from Begin, with normal unified-diff context and no-newline markers; binary changes list hashes and retain exact bytes. It is not truncated. `since-review.patch` is generated only from a verified prior reviewed source snapshot. It may span an earlier completed change when its reviewed packet is retained at Begin. No line-number, hash-only or current-code reconstruction supplies missing old content.

The human summary `packet.md` is bounded to 12,000 characters and identifies omitted path/reference lists; full metadata, declared excerpts and source objects remain available. Required policies are indexed in full. The packet does not override instructions requiring them to be read, prove that declarations cover every caller, or replace semantic ownership review. Reference discovery and correctness remain review judgments.

## Reference plan

A plan under `.validation` has `schema: 1`, `change` (the active ID) and `references`. Each reference names a current fingerprinted input `path`, a nonempty `reason`, and optional positive `startLine`/`endLine`. Ranges must exist. The exact plan hash is bound into the packet, and subsequent edits invalidate approval. Use `change.ps1 ReviewPacket -ReviewPlan <path>` after current Format to regenerate without Gradle. A plan cannot pull arbitrary outside files into the review scope.

## Review binding

Ready validates packet completeness, source fingerprint, scope/ownership, all stored evidence and the current plan. The last standalone source-review verdict must be Ready; superseded earlier verdicts do not authorize progression. The live report is hash-bound and a complete immutable copy is preserved for later review deltas/findings. Existing finding numbers/text and subsequent verdicts remain the reviewer's responsibility and evidence, rather than being rewritten by the packet tool.

Status and subsequent validation check the reviewed packet, frozen report and live report bindings. Changed source, output patches, snapshot objects or plans invalidate Ready. Repeated identical generation is deterministic and cannot repair altered packet evidence by overwriting it. Generated Javadoc, logs and other excluded outputs remain outside the source input fingerprint; their captured historical evidence retains its original provenance.

## Checks

`python tools/tests/review-packet.tests.py` covers bytes, add/remove/binary changes, exact imports, unknown legacy evidence, prior report preservation, correction deltas, reference ranges, stale scopes/plans/packets and corrupt objects. `tests/validation-runner.tests.ps1` exercises packet-backed Ready, last-verdict selection, rejection before Gradle, and legacy recovery without resetting change history.
