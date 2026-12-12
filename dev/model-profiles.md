# Two worker profiles

Use exactly two profile names: `default` and `low`. Each resolves to an explicit model and reasoning effort in the owner's local settings. `low` is a work-profile name; it may use Medium effort. Do not build a ranking of model/effort combinations or silently update those mappings.

The settings file is `~/.config/modkit/model-profiles.json`, or the path named by `MODKIT_MODEL_PROFILES` / `--profiles`. It has schema 1 and a `hosts` object containing `codex` and/or `claude`; each configured host must have exactly `default` and `low` entries, each with `model` and `effort`. An optional `minimum_cli_version` belongs to a selection whose command-line client has a known minimum. Model identifiers and machine-specific choices stay in this local file, outside release checkouts.

## Assign work

`default` handles programming, design, substantive diagnosis, API/ownership judgments and independent source review. Use `low` for bounded documentation drafts, summaries of established evidence and inspection against an explicit checklist. Scripts handle extraction, counts, identities, comparison and coverage. Batch related work; do not spawn one worker per warning.

An ambiguous or contradictory task returns directly to `default` with its evidence and unresolved questions. Preserve partial proposals. There are no intermediate profiles or automatic retry/model ladders. An unavailable model or unsupported setting is a recorded blocker; the implementing agent can prepare an explicit default fallback job with that reason. Never label fallback work as a successful low dispatch.

Workers return proposals. Neither profile selection nor a worker's complete response authorizes source approval, diagnostic acceptance or validation. The implementing agent applies the relevant existing change workflow and gives any required independent review to `default`. Review the focused result without repeating its authoring task or auditing unrelated source.

## Prepare a bounded job

Write a JSON job under `.validation` with `id` (lowercase letters/digits/underscores), `kind`, `objective`, `requirements` (nonempty strings), and `evidence` entries. Each entry supplies a checkout-relative text `path`, a `reason`, and optional one-based `startLine`/`endLine`. Include all applicable instructions, the necessary source and callers, and exact output expectations. Optional job fields can carry a declaration list or checklist. A packet is limited to 100000 characters; narrow oversized work.

Supported low kinds are `documentation-draft`, `evidence-summary` and `checklist-inspection`. Other supported kinds (`implementation`, `diagnosis`, `source-review`, `design`) require default. Do not relabel an uncertain behavioral decision as a checklist task to force low.

From the checkout, run `python tools/model_dispatch.py prepare --host codex --profile low --job .validation/job.json --dispatch .validation/dispatch/job_id`. The helper writes the prompt, response schema and hash-bound request. It refuses missing model/effort values, escaped/cache/archive evidence, invalid ranges and reused job directories. Source, prompt, schema or profile changes invalidate consumption.

## Invoke the selected host

For a Codex desktop/native worker, run `python tools/model_dispatch.py native-request --dispatch .validation/dispatch/job_id`. The controller must call the named native tool with the returned arguments, including explicit `model`, `reasoning_effort` and `fork_turns=none`. The worker reads the prepared packet without inheriting the whole conversation. Save its exact JSON response and consume it with `python tools/model_dispatch.py consume --dispatch .validation/dispatch/job_id --result .validation/worker-result.json --agent-id <returned-agent-reference>`.

For a Claude native worker, prepare with `--host claude` and use the same `native-request` action. It supplies the non-fork `Agent` arguments with explicit `model` and `effort`. This requires a host supporting per-invocation effort (Claude Code 2.1.292 or later). Conflicting `CLAUDE_CODE_EFFORT_LEVEL` or forced-subagent-model environment settings block dispatch. Native results use the same consume command and returned agent reference. Do not launch a nested Claude CLI from a Claude session.

For a command-line worker, run `python tools/model_dispatch.py run --dispatch .validation/dispatch/job_id`. Codex receives explicit model/effort arguments and a read-only sandbox; Claude receives explicit model/effort arguments and no built-in tools. Prompts travel over stdin; the helper never builds a shell command from job text or bypasses host permission controls. A profile minimum is checked before a model request. Each prepared CLI job runs once; corrections or fallbacks need a new preserved job.

CLI and native receipts record requested settings, provider-reported model/usage where exposed, source/result hashes and escalation status. Each consumed response is preserved byte-for-byte as `consumed-response.json` within its dispatch directory; the receipt names and hashes that artifact, so reusing an external input filename loses no proposals or questions. An unreported model or effort is `null`, not inferred from the prompt or the worker's self-description. A reported model mismatch blocks consumption. Host-internal behavior cannot be attested where the host exposes no metadata. Account allowance snapshots are separate, coarse measurements; do not call them exact task tokens or dollars.

These adapters control delegated workers. They do not retune an already-running main chat. Start the main session with the owner's configured default selection; verify the host's actual controls before claiming a main-session model/effort change. A native host can support a model that an older installed CLI cannot; record the adapter actually used.

The worker response has exactly `status` (`complete` or `escalate`), `summary`, `items` (unique `id`/`text` proposals) and `questions`. Complete responses have no unresolved questions; escalations preserve them. The receipt explicitly grants proposal authority only. Source review and `Ready`/`Assess`/`Finish` remain separate.

For a correction review, prepare a new source-bound job and pass `--continue-from <prior-dispatch-directory>` to `native-request`. The helper reuses only the recorded native agent with the same host, profile, model, effort and mapping hash, and binds its prior receipt. This preserves the same independent reviewer without copying the whole main conversation. A changed profile selection requires a fresh worker.
