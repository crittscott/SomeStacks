# Designing before code

Code conventions say what good code looks like line by line; this file says how to decide what to write. Most defects that reviews find break no local rule. They come from writing before knowing how the code will be called, what state it keeps, and what the platform does around it. Settle those first, in a short design note, then write the code the note describes.

This is the method of the `/fix-review-design` skill, an optional alternative to `/fix-review` that is on trial against it: it costs more tokens, and the trial is to find out whether it pays for them. Ordinary `/change` and `/fix-review` work does not follow this file.

## When a note is needed

| Change | Note |
| --- | --- |
| Literal fix: a typo, a constant, a message, one obvious line | None. |
| Change inside existing code | Brown-field note: a few lines per question below. |
| New feature, new subsystem, new integration, new hook into a platform flow | Green-field note, plus the brown-field questions for every existing owner it touches. |

Each lane writes its note in the run folder (`design-<X>.md`) after the batch's Begin, at the path its brief names, and edits nothing else while designing. A note answers questions with facts found in this checkout, the platform notes, or platform sources `CLAUDE.md` allows or the owner allows for the batch. Where a fact rests on memory, mark it **recalled**; a recalled fact about call frequency or call order is a risk to name in the report, not a detail.

## Facts about the platform come first

For every platform callback, event, or API the change uses or is called from, establish its calling contract before designing around it:

- **How often it runs**: once, per event, per tick per block, per frame per block, per retry. Vanilla often retries a failed operation every tick (a hopper that cannot insert tries again next tick), so a "rare" failure path can be the hottest path in the game.
- **What the caller does with the answer**: whether it stops at the first refusal or tries every slot, whether it asks "is it full?" before inserting, whether a return value suppresses its own work.
- **What surrounds the call**: batching that a switch of render type or buffer breaks, a transaction or snapshot opened for every call, a thread that differs between loaders, a chunk ticket the call adds or drops.
- **Where the loaders differ**: the same goal reached through each loader's own path, traced from that loader's trigger.

Record what you establish in the note, marked with how it is known, and list in your report the facts that belong in the mod's platform notes; the coordinator adds them, since the platform notes are held files. Compilation and GameTests settle signatures; they do not reveal call frequency, batching, or retry, which are what decide cost.

## Brown field: changing what exists

1. **Read the owner and every caller.** List what the existing code assumes: invariants on its state, the order of calls it depends on, what its callers expect back. Find out why it has its current shape before changing the shape.
2. **Name what the change breaks.** For each assumption the change touches, list who relied on it: callers on both loaders, predictions and previews, inverses, saved data, packets, tests, docs.
3. **Find every other place that makes the same decision.** The change is not designed until each one either calls the same code or is removed.
4. **State the new cost.** If the change adds work to a path, give that path's frequency from the platform facts above.
5. **Name the side each class loads on.** For each new or changed class, say whether a dedicated server loads it, and keep client-only types (rendering, vertex consumers, screens) out of the supertypes, fields, signatures and server-run code of every class the server loads, test classes included. Compilation does not catch this; the dedicated test server does, late.
6. **Settle the tests from step 2.** For each existing test that asserts the behavior the change alters, timing included, say whether the test or the design is wrong. A test that conflicts with the design is either a contract to keep or one the note deliberately changes; decide which before code, not when the test fails.

## Green field: making something new

1. **Behavior as cases.** List what the player sees, case by case, including the edges: empty, full, one item, the last item removed, broken mid-operation, chunk unloaded, two players at once, a protected area, and automation as well as players. Mark which cases the request settles and which are player-visible choices for the owner.
2. **Every entry point.** List every path that reaches the feature: player actions, automation and other mods' transfer APIs, commands, loading and saving, chunk load and unload, resource or config reload, network receipt, server start and stop. Give each one's frequency from the platform facts.
3. **State.** For each piece of retained state: what it holds, its owner, its identity key, its lifetime, where it is saved, who it is synced to and when, and the invariants that must hold between operations. Say how each entry point keeps those invariants.
4. **Cost model.** Pick a reference scale (how many of these a busy server or a large build has) and, for each entry point, the work per call times its frequency at that scale. Choose data structures so the common case, which includes the retried failure, is the cheap one: precompute what the hot path asks, cache what never changes until an event changes it, and invalidate on that event. Name what each cache costs to keep correct, and do not add one whose invalidation is harder than the work it saves.
5. **Failure and refusal.** For each operation that can refuse: what is checked, in what order, and what is left unchanged. Validate the whole before changing any part.
6. **Placement.** Name the existing class that owns each decision, and the owning methods, from the "Where decisions live" table in `dev/mod/orientation-code.md` where it has one, otherwise from its code map. A new class needs a reason an existing one cannot hold the decision. Say whether a dedicated server loads each new class, as in the brown-field side step. List the new owners in your report for the orientation file.
7. **Verification.** List the GameTests that will show each case from step 1, each driving the real trigger, and the cases only an in-game check can show. Say which side each new test class runs on, and keep client-only types out of tests the dedicated server runs.

## Checking the note against the review topics

Before writing code, read the topic list in `dev/code-review.md` and ask each topic's question of the note, not of code that does not exist yet. A topic the note cannot answer is a gap in the design. This takes minutes; finding the same gap in review takes a review.

## The note and the review

The independent reviewer reads the note before the patch. Review the design first: wrong frequencies, a missed entry point, state without an owner, a cost model that ignores retries. A design finding found then costs a paragraph; found in the code it costs a rewrite. Then review the code against the note: does it do what the note says, and only that. Where the code departs from the note, either the note was wrong (correct it and say why) or the code is.

When the change lands, what stays true goes where it belongs: platform facts in the platform notes, owners in the orientation file, surprising choices in a comment at the code. The notes stay in the run folder as the batch's record; nothing in the checkout refers to them.
