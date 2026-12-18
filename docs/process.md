# Some Stacks — Process

This document says how the redo's code comes into being: in stages that each add one level of detail, from the class hierarchy down to method bodies, with each part reviewed on its own before the next stage. It decides no design (principles GV-5). The design is in `PRD-final.md`, `principles.md`, the ADRs and `architecture.md`; where this document seems to disagree with one of them, that document wins.

Do not copy or reuse 0.8.x's code, documents or change workflow. Its behavior is in the PRD. The one exception is drawing: 0.8.3's drawing is the model for the redo's, and writers of the drawing packages read its code and follow it as ADR-7 §1 says, without copying it. Do not use or change modkit: the source tree has its own build setup and tooling (§1; ADR-1 §10).

## Glossary

- **0.8.x** — as in the PRD glossary: the 0.8 releases of Some Stacks.
- **Source tree** — the redo's one source tree, in `universal/` (ADR-1 §8: `core/`, `shim/`, `loader/`, `gradle/`, `version/`). A "tree" alone means one of its trees of ADR-1 §2 (the core, the core's shims, a loader, a loader's shims).
- **Stub** — a class file that declares a class but carries no logic. In stage 1 it holds only the package, name, superclass, interfaces and a one-line purpose, plus the constructors and abstract-method overrides the compiler demands. From stage 2 it also holds fields, records and method signatures; each method body only throws `UnsupportedOperationException`, so that the source tree compiles.
- **Subsystem** — one package of `architecture.md` §2.2 or §2.3, or one of these named groups: the block shim chain; the block-entity shim chain; the data shims (`blockentitydata`, `itemdata`); the drawing shims (`itemrender`, `capture`, `drawoutput`, `blockentityrenderer`); the other core shims, each with the package that uses it; and each loader's tree with its loader shims.
- **Interaction check** — one check per subsystem, run once everything it may use (`architecture.md` §3) is stubbed: that its calls match the stubbed governing classes and interfaces of those packages, and that it meets the contracts it implements for others (`Platform`, `ServerSender`, `ClaimMod`, `DrawOutput`, the shim superclass chains). Do not check pairs of subsystems: each subsystem gets one check. A flow that crosses packages in an ADR, such as the publish step, is checked within the subsystem that owns it.
- **Probe mod** — a small throwaway mod that checks one platform behavior or measures one cost before the real code depends on it (GV-7).
- **Review point** — the point where one stage or unit of work ends and the next that depends on it begins. (The PRD's "seam" is the boundary between two blocks of a pile; it is not used here.)
- **Trace entry** — the line of `architecture.md` §7 that names where a PRD id is decided (QA-1). **Port** — making the mod run on a new Minecraft version (ADR-1 §2).

## 1. Stage 0: the source tree and its build

- The owner creates the directory `universal/` under the SomeStacks root and its branch `universal`, with its own history that shares no commit with 0.8.x's (ADR-1 §8). The owner runs all Git.
- At the owner's request, an agent writes in `universal/` its own build setup and tooling (ADR-1 §10): one source tree with ten version builds and the variant rule; the resource check; the check scripts of §3; a staged runner without a GameTest stage; and the source tree's own `CLAUDE.md`, which allows agents to run Gradle there and contains no rule from 0.8.x's checkouts on GameTests, orientation files or guessing platform facts.
- The accepted documents (`PRD-final.md`, `principles.md`, the ADRs, `architecture.md`, this document, `survey/`) and the redo's agent rules in `redo/CLAUDE.md` move into the source tree, so a stage's output and its document entries are one commit. Debate records, reviews and proofs stay in `redo/`.
- **Done:** all ten versions build an empty mod on each loader.

## 2. The stages

Each unit of work below is one agent with a small brief: the stubs it writes or reviews and the document sections that govern them, never the whole source tree. Before starting, it lists its platform questions and sends the unanswered ones to the Librarian in one batch (GV-9). Programming questions it decides and records; tier (a), deviations and undecided behavior go to the owner (§5). The §3 scripts and a compile of all ten versions run on every unit's output before review. Every reviewer first reads `review-decisions.md` in the source tree, the ledger of decided findings (RV-5): each finding's id, what it cited, and its verdict. A rejected finding is not raised again unless what it cites has changed.

**The owner reads the output at every review point** between stages and units: the stage-1 tree, each subsystem's stage-2 stubs after its review and interaction check, the probe results, and each subsystem's code in stage 4.

At most two agents run at once, the Librarian included. Each agent's model, tool calls and tokens are logged in the root `token-usage-notes.md`.

**Stage 1. The directory and class hierarchy.**
- *Output:* every package and class `architecture.md` names, every shim variant, every loader tree and loader shim, as stage-1 stubs, with the resources directories they need. Four units, each written by one agent: the core and its client tree; the core shims; the drawing shims; the loader trees.
- *Review:* one agent per unit checks it against `architecture.md` §2, §3 and §6 (every class present, nothing extra, each in its package and tree, the shim chains in their order). Then the owner reads the whole source tree.
- *Done:* the scripts pass, all ten versions compile, and the owner accepts the source tree. A class the stubs show to be missing or misplaced is an amendment to `architecture.md` (§5), not a quiet change.

**Stage 2. Methods and data structures, one subsystem at a time.**
- *Order:* the cycle-check order of `architecture.md` §3, so each subsystem is stubbed after everything it may use.
- *Output:* for one subsystem, its fields, records, enums and method signatures, with a comment citing the PRD or rule id where DO-2 asks for one. Trace entries name the class that will decide each PRD id.
- *Review:* one agent per subsystem, against that subsystem's ADR sections, its `architecture.md` rows, its trace entries and the AR-18 contract where it applies. Then one agent makes the subsystem's interaction check, given only its stubs, the stubbed governing classes and interfaces it uses, and the sections that define them. Then the owner reads the subsystem's stubs and what the reviewers flagged.
- *Done:* every subsystem reviewed and its interaction check made, findings applied, scripts and compile passing.

**Stage 3. Probe mods.**
- *Output:* a list, `probes.md`, of what must be seen running before code depends on it: each ADR's "open", "source only" and "to be tried in the first build" items (ADR-3 §13, ADR-4 §12, ADR-5 §12, ADR-8 §10), the two Librarian questions of `architecture.md` §11 if source has not settled them, the rendering cost of ADR-7's method on each `itemrender` and `blockentityrenderer` variant against 0.8.x (QA-4), and, beside chests fed by the same hoppers, the costs ADR-2 accepts (a new contents value at each transfer; a Forge hopper asking about every slot). The full QA-4 automation scene measures the written pile, so it stays a release condition (§4). Then one probe mod per item or small group of items, built and run.
- *Who runs them:* agents build and run probes only in `redo/probe/`, and there only Gradle builds and development servers with no window. For the automation probe an agent chooses a Spark build and may download it from Spark's official page, saying which build and where it came from. The owner runs what needs a game window and the render measurements (the `proof-render/` kit, adapted).
- *Done:* every item has a result recorded in `probes.md` and in the survey where it is a platform fact, and the owner has read the results. A result that contradicts a document is handled under §5 before stage 4.

**Stage 4. Writing.** Only after stages 1 to 3 are done for the whole mod. Each subsystem's bodies are written against its stubs, in the same order, one subsystem per change, each reviewed by one agent against its stubs and ADR sections, then read by the owner. This stage is planned in detail when stage 3 is done.

Do not write the whole code first and review it afterwards.

## 3. Mechanical checks

Scripts, written in stage 0 for the source tree, run on every unit's output from stage 1 on, stubs included. Each reads its list from the `architecture.md` table that holds it (DO-3); where a cell is prose, stage 1's review compares what the script reads with the table once. They check the dependency table and cycles, public classes of the allowed kinds and each class's tree (DS-2, DS-6, DS-9); the tree rules of ADR-1 §11 and ADR-2 §12; DS-5's line counts (reported; review decides); VO-5's abbreviations; AR-5's stack-type tests; the static fields of AR-13; the RV-4 call lists of `architecture.md` §9; and the script and search lines of each ADR's check section.

## 4. In-game checks and release

- **`checks.md`**, in the source tree, written during stage 3: one line per in-game check of an ADR's check section, and one per PRD id no ADR check reaches (principles §2, "Verification without a test suite"). Each line names its loaders and versions and has a result column. The owner runs them during and after stage 4.
- **Release.** All ten versions are worked on together, and the redo is released for all ten at once, when all are done; nothing is released before (ADR-1 §8). Before it: all ten versions build on every loader they support and start a development server with no error about the mod's files; `/ss samples` loads every sample; every trace entry names a class that exists; every script passes; every line of `checks.md` has passed, including a world and settings file from the last released 0.8.x of each loader and version opened with nothing lost (ADR-6 §12); the QA-4 render pass mark, automation scene and Sodium look pass; the release notes and administrator documentation carry what ADR-6 §13 and ADR-3 §13 promise for them.
- Until then, each version's 0.8.x branch is maintained, and a fix both need is made twice. No 0.8.x release changes a saved form or settings file (ADR-1 §8).
- Unfixed problems are recorded in the root `issues.md` under a "redo" section.

## 5. Changing the documents after acceptance

- **Tier (a)** (GV-5): work that depends on it stops. The document concerned is amended in place, and one dated line is added to its History appendix (GV-5, DO-4). One agent reviews the amendment and the owner accepts it with a date. Do not write amendment ADRs.
- **Deviations** go to the owner as GV-4 says, **behavior questions** into the PRD as GV-6 says. Tier (b) and (c) entries are made with the stubs or code they describe.
- **Wording corrections** that change no decision are made in place, with one dated line in the document's History appendix. **Survey corrections** are the Librarian's (GV-9). This document changes by the owner's acceptance.

## 6. Porting to a new Minecraft version

The owner decides to support it (ADR-1 §11). The Librarian gathers its sources and compares every survey entry's cited files (GV-7). The source tree gets its `version/` directory, and every compile error becomes a new shim or loader-shim variant citing the survey entry, or a core use moved into a shim (ADR-1 §8); each new variant is stubbed, reviewed and written as in §2, one shim at a time, and the call lists are updated. A probe or render measurement runs where a variant changes what stage 3 measured. The owner runs the `checks.md` lines that name the previous newest version, on the new one.

## Appendix. History

- **Accepted** by the owner, 2026-12-18 (draft 5). Drafts 1 to 3 (`process-review-round-1.md`, `-2.md`) planned writing first and reviewing the whole code afterwards; the owner rejected that, and draft 4 was rewritten around staged detail. Draft 5 applied `process-review-round-3.md`.
- **The owner's answers, 2026-12-18:** the code lives in `universal/` on branch `universal` with a new history, not tied to 0.8.x's; all versions are worked on together and nothing is released before all are done; no 0.8.x release changes a saved form or settings file; agents may build and run probes in `redo/probe/` and choose and download any Spark build; the owner monitors at every stage seam.
- **2026-12-18, the owner's decisions:** the redo does not use or change modkit, and stage 0 writes the source tree's own build setup and tooling (§1); the owner creates `universal/` and runs all Git (§1); release for all ten versions at once, with 0.8.x maintained until then (§4); the owner reads the output at every seam between stages and units (§2); agents build and run probes in `redo/probe/` only (stage 3).
- **2026-12-18:** drawing named as the exception to not reusing 0.8.x (owner: 0.8.3's rendering is the model, as the rendering measurement showed; its code is read and followed, not copied).
- **2026-12-18:** the "Words" section renamed "Glossary"; "seam" renamed "review point", since the PRD uses "seam" for the boundary between blocks; "0.8.x" defined as in the PRD.
- **2026-12-18:** made ahistorical; amendments are made in place with a history appendix (§5); the cost estimate in agents and tokens left the document.
