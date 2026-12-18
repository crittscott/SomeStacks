# Some Stacks — Quality attributes and design principles (redo)

`PRD-final.md` says what the mod does. `failure-analysis.md` records why the code of 0.8.x (PRD §2) kept producing defects. This document says how good the mod must be and which rules its structure must obey. It does not choose the architecture; the decision records (ADRs) and the architecture document do that, and they must satisfy this document. The code must satisfy all of them.

Every rule has an id. Each is phrased so that a reader can answer "is this obeyed?" from the code and documents alone, not from anyone's intent. A statement that cannot be checked that way is marked **Goal**.

## 1. How decisions are made

A structural decision that is not written down cannot be checked, and a later change can quietly undo it. An AI writing code has the same weakness in concentrated form: its reasoning at the moment of writing is gone unless it was written down. The rules in this section put every structural decision into a document before any code depends on it, where it can be read, reviewed and checked at leisure.

- **GV-1 Document order and precedence.** The documents are, in order: `PRD-final.md`, this document, the ADRs, the architecture document, the process document (`process.md`), the code. Each must satisfy everything before it. When two conflict, the earlier one wins, and the later one is corrected. Code never settles a conflict.
- **GV-2 Strategic decisions are written before code.** A decision is strategic if it does any of the following. It must be recorded in an ADR or the architecture document before code relies on it:
  - adds, removes, renames or moves a package;
  - adds a public class, or gives a governing class a new responsibility (a new operation or query that another package calls);
  - adds a dependency between packages, or on another mod or library;
  - adds a word to the vocabulary (§4);
  - adds mutable state that outlives one call (a field of a long-lived object, a cache, a static), or decides who owns it;
  - adds a route by which the world or stack contents change (§5);
  - adds a mixin, access widener or transformer;
  - registers a new game object (block, block-entity type, sound, payload type, command, key mapping, tag);
  - subscribes to a new event or hook;
  - places code on the client side or the server side only (DS-9);
  - integrates with another mod (AR-21);
  - uses a thread other than the game's own threads (AR-11);
  - changes a saved-data format, a file format or the network protocol;
  - adds a code path specific to a platform or a Minecraft version;
  - departs from any rule in this document.
- **GV-3 Tactical decisions belong to the writer.** Everything inside the boundary that GV-2 draws is decided while writing, without a document:
  - method bodies and their order;
  - private helpers;
  - overrides of Minecraft or loader methods;
  - members that serve a responsibility already recorded;
  - local names that use the vocabulary;
  - the algorithm inside an operation whose result is specified.

  A tactical decision that turns out to need a GV-2 item stops the writing until the document is amended; for a tier-(b) item (GV-5) the writer amends it in the same change. Where an item fits both GV-2 and this list, GV-2 governs. Overrides of the vanilla queries AR-18 lists are governed by AR-18, and adding one is a tier-(b) entry.
- **GV-4 Deviation is written first.** A writer who finds a rule impossible or harmful to follow writes a deviation note naming the rule and the reason. The note goes to the owner before the code works around the rule. A rule with an accepted deviation is amended; rules are not quietly ignored.
- **GV-5 Who decides.**
  - **(a) The owner decides:** the PRD, this document, deviations (GV-4), behavior (GV-6), and the acceptance of each ADR when first issued and of each amendment, after independent review. An accepted amendment edits the body of the document it changes, in place, and adds one dated line to that document's History appendix (DO-4).
  - **(b) The writer decides and records; review checks:** a GV-2 item that falls within a mechanism an accepted ADR already chose. Examples: another registered sound, another payload, another subscription to an event family the ADR named, an AR-18 entry, a static or thread point of a kind the ADR allowed. The writer adds the architecture-document entry in the same change as the code. A tier-(b) entry that changes what an ADR decided is tier (a).
  - **(c) Bookkeeping:** trace entries, DS-5 reasons, the RV-4 call lists and the platform questions a change raised, sent to the Librarian (GV-9), made in the same change as the code.
  - Every GV-2 item is either tier (b), within an accepted ADR, or needs a new ADR or an amendment, which is tier (a). Each ADR lists the kinds of GV-2 item it lets writers add under tier (b). The architecture document records decisions and makes none an ADR has not made.
- **GV-6 Behavior is decided in the PRD.** A writer who finds behavior the PRD does not decide adds the question to the PRD's open-questions list (PRD §16), tells the owner that it has done so, and stops the work whose outcome depends on it until the PRD is amended. Questions are answered in batches. Choosing an outcome in code, even provisionally, is a defect. (The owner decides behavior; writers decide programming questions.)
- **GV-7 Platform facts are verified in documents.** Every fact about Minecraft or loader behavior that a decision relies on is checked against source before the decision is accepted, and the document cites where it was checked. This covers what a method does, the order in which events fire, what a transaction promises and which thread calls what. Checking is document work, done before writing (§8), not during it.
  - The check covers every release version and loader the fact applies to: Minecraft 1.20.1, 1.21.1, 1.21.4, 1.21.8, 1.21.11, 26.1, 26.1.1, 26.1.2, 26.2 and 26.3. A fact is read in full on the oldest version it applies to. For each later version, the cited source files are compared mechanically with that version's copies, and the fact is read again only where the cited code differs. The survey records, per fact, the versions where it changes. Comparisons are made between sources in the same names; where a version's sources use other names, as Forge 1.20.1's do, the survey says so and its facts there are read in full.
  - The source checked is the build each release compiles against. A release's declared minimum build is raised to that build, unless the fact is also checked at the minimum. A change of compiled build re-runs the comparison for the facts that build touches.
  - The facts in scope are those a strategic decision (GV-2) relies on. A writer who needs a platform fact for a tactical decision gets it from the survey or asks the Librarian (GV-9); the Librarian enters it with its comparison across versions.
  - A fact source cannot settle, such as runtime order among other mods or cost, is marked so in the survey. Before the decision is accepted, it is settled by measurement or an in-game check, using throwaway code on the same terms as the rendering measurement's prototype (§8), or the decision is made so that it does not depend on the fact.
  - The platform survey (§8) collects these facts. Facts this document states are entered there with citations; a fact the survey contradicts is a GV-4 deviation. An ADR that needs a fact the survey lacks has the Librarian add it first.
  - Do not gather or study the source of graphics mods such as Sodium (QA-4, QA-7).
- **GV-8 Two tiers for platform source.** The API is known before a plan for using it is made.
  - Both tiers apply to the Librarian (GV-9), the only agent that reads platform source.
  - **Document stages** (the platform survey, the ADRs, the architecture document, and any survey extension later): the Librarian may read platform source in any form: it may open and extract source jars, and decompile compiled jars (for example with the build tools' source-generation tasks), into the version's platform-source directory `SomeGooglyEyes/othersource/platform-<version>/`, beside the SomeStacks directory,, listed in its `SOURCES.md`.
  - **Writing stage:** a writer opens no jar and reads no platform source; it reads the survey. A fact the survey lacks is a survey gap: the work that depends on it stops, and the writer's question goes to the Librarian. Extending the survey is document work whenever it happens, and may extract and decompile under the previous bullet. Writing resumes once the answer is in the survey.
  - This rule governs the redo only. The version checkouts of 0.8.x keep their own `CLAUDE.md` rules. The source tree's agent instructions (`universal/CLAUDE.md`) state this rule. Where a version's sources do not exist yet, the Librarian runs the source-generation Gradle tasks itself, under the exception in the root `CLAUDE.md`. All other Gradle use stays as that file says.
- **GV-9 The Librarian.** One agent answers every question about how Minecraft, the loaders and the integrated mods behave, so that the same source is not read again for each asker.
  - **Only the Librarian reads platform source.** Other agents read the survey. The one exception is review: a reviewer may read the lines an entry cites to check it, and searches no further. This keeps an independent check on the Librarian's answers.
  - **Questions come in batches, planned ahead.** Before starting work, an agent reads its plan, lists every platform question the plan raises, checks the survey index, and sends the rest to the Librarian at once. The Librarian answers a batch together, so one reading of a file serves several questions. A question found during work stops only the work that depends on it.
  - **Facts, not advice.** The Librarian reports what the platform does, with citations. What to do about it belongs to the asker and the ADRs.
  - **The record is the survey.** Every answer is a survey entry with an id (`PF-` plus a number): the question, the fact, the file and line it was checked at for each version, the versions it changes on (GV-7), and "source cannot settle" where that applies. A one-line-per-entry index lets a new Librarian, or any asker, find an existing answer without reading the entries. A repeated question is answered from the index.
  - A Librarian answer later found wrong is corrected in the survey, and every document that cites the entry is checked against the correction.

## 2. Quality attributes

How good the mod must be. Each attribute says how it is judged.

- **QA-1 One behavior on every route.** Every PRD rule holds whichever route reaches it: player gesture, each loader's automation, command, structure, gallery, world load.
  - *Judged by:* traceability. For every PRD id, the architecture document names the one place that *decides* it, and any places that only carry the decision out (AR-1).
  - A change that moves where a PRD id is decided updates its trace entry in the same change. Until the code exists, a trace entry names the deciding ADR section and package; the writer of the deciding class adds it in the same change, and review then checks that every trace entry names a class that exists.
- **QA-2 Platform parity.** Platforms differ only where PRD Appendix A allows. *Judged by:* AR-8. Platform code contains no decisions.
- **QA-3 A fix is made once.** A behavior fix is one change, and it reaches every Minecraft version and loader without being written again. Code that differs by version lives only in the version shims (AR-9).
  - Rendering may sit in shims, one variant per family of versions, because Minecraft's rendering changes deeply between 1.20.1 and 26.3. ADR-1 names the families.
  - The size of each version shim is reported at each port, not limited.
  - *Judged by:* the change history. A behavior fix that has to be written separately per branch or per loader is a defect in the structure.
- **QA-4 Bounded cost.** *Judged by:* AR-14 and the measurement scenes below.
  - **Server:** a stack nobody touches costs nothing per tick. An operation's work is proportional to the piles it touches and their immediate neighbours, with the exceptions AR-14 lists.
  - **Client:** per-frame work is drawing from caches only. Models are resolved and caches rebuilt only when what they depend on changes; the passing of time is not such a change (PRD AP-4c).
  - **Measurement scenes.** Both are kept as a saved world in the repository, with a fixed standing position, render distance and graphics settings. Each is measured on the oldest version of each rendering family (ADR-1): on Fabric and NeoForge (Forge on 1.20.1), with no graphics mod installed. The targets apply to the game with no graphics mod; no graphics mod is required or designed for.
    - **Render scene.** From one standing position, facing one way, the player sees a floor of one layer of full Singles stacks whose items mix all four render modes, measured in four sizes: 4×4, 8×8, 16×16 and 32×32 stacks, all within 64 blocks of the player, the distance up to which Minecraft draws block contents. Facing 180° the other way is a jungle simulant of the same footprint, dense with leaves and logs.
      - *Measured:* average frame rate over 30 seconds, after 30 seconds of warm-up.
      - *Pass:* at each size, the frame rate facing the stacks is at least that of 0.8.3 in the same scene, on the same version, settings and machine. The jungle is measured as a check that the machine and settings are unchanged between runs.
      - 0.8.3 is measured in the same measuring session as the new mod.
    - **Compatibility check, not a target.** Where a Sodium build exists for a rendering family, the owner views the render scene with it installed: stacks draw correctly and are not dramatically slower than without it. A failure means looking for where the mod left the normal rendering routes (AR-6), never adding code for the graphics mod (QA-7).
    - **Automation scene.** A hopper chain feeds an 8-block Storage pile, beside the same chain feeding chests.
      - *Measured:* with the Spark profiler, the time in the mod's own methods for the pile against vanilla's container methods for the chests, over 5 minutes.
      - *Pass:* the pile is within 10% of the chests.
- **QA-5 Items are never lost or duplicated.**
  - *Holds through:* every operation, aborted operation, simulation, concurrent or re-entrant access, and load of an older world (PRD AU-9, CF-12 to CF-14). The one exception is other mods' fluid tools on Forge, and on NeoForge before 26.1.2, which can destroy Singles and Bar stacks; guarding against them would make partial stacks hold banners, stop rain and suffocate (ADR-9 §11.2).
  - *In a crash,* nothing is lost or duplicated that the same crash would not lose or duplicate with a vanilla chest. State the mod keeps outside chunks, such as set-aside storage, is written before a block gives it up or an item leaves the list, and at once when a block holding it is removed (ADR-6 §7).
  - *Judged by:* AR-1, AR-2, AR-17 and AR-20, and review against those PRD ids.
- **QA-6 Nothing outside the mod crashes it.** Bad item models, bad files, bad resource packs, bad configs and bad calls from other mods degrade as the PRD says (AP-4b, CF-3), never into a crash or a lost world. *Judged by:* AR-15.
- **QA-7 Coexistence.** Protection, claim, block-logging and graphics mods work with the mod without special handling. *Judged by:* AR-6 (vanilla routes), AR-21 (optional mods) and PRD PR-2. Code that names a graphics mod is a defect: rendering must work everywhere.
- **QA-8 Reviewable at leisure.** A reader can find, from the documents alone, where any PRD rule is decided and why the code is shaped as it is. A reviewer can check any rule here against the code without running it. *Judged by:* §3 to §7 and the architecture document's package table.
- **Goal QA-9 Small.** The core plus one version's shims is smaller than 0.8.3's 1.21.1 main code, counted in DS-5 lines, even though the PRD adds behavior. Every class traces to a concept in the architecture document, and nothing exists twice (AR-1, AR-5).

### Verification without a test suite

Do not write a test suite. Correctness is established three ways:
- the structure makes whole classes of defect impossible (§5);
- review checks the code against PRD ids and the rule ids in this document (§7);
- in-game checks follow scenarios written from PRD ids.

A scenario list is a later document. AR-16 forbids code that exists only to make checking easier.

## 3. Structure: directories carry meaning

What a reader sees first is the directory tree, then class names, then method names. The structure should say as much as possible at those three levels, before anyone opens a file.

- **DS-1 A package is a concept.**
  - Each package is named for one concept from the vocabulary (§4), in the singular: `pile/`, not `piles/` or `pileutils/`.
  - Packages named for kinds of code are forbidden: `util/`, `helper/`, `misc/`, `impl/`, `base/`, and `common/` as a catch-all.
  - The only non-concept package names allowed are the tree roots of DS-8 and DS-9: the loader roots (`forge`, `neoforge`, `fabric`), the shim roots (`shim`), `client` and `mixin` (ADR-1 §8).
- **DS-2 A large concept gets a package, not a large class.** When a concept needs more than one class, it becomes a package with a **governing class** and its **parts**.
  - The governing class carries the concept's name (`gesture/Gesture`). It is the package's face to the rest of the code. It coordinates; the parts do the work. Where the concept's word is also a Minecraft or Java class the package imports beside it, the name starts with `Stack` (`StackBlock`, `StackCommand`).
  - The parts are named for sub-concepts, not for verbs or for "helping".
  - Parts are package-private, so the compiler stops other packages from reaching them. The exceptions are: Minecraft subclasses that the platform or client code must construct or register (blocks, block-entity types, renderers); interfaces implemented outside their package, and the message classes `network` registers; the classes of `platform`; and value types that a governing class's methods take or return: records, enums, and objects another package keeps and passes back, with no method of their own that another package calls (a record's accessors don't count). Those are public, and the architecture document lists them. Another package reaches a part through the governing class, which passes the call on (ADR-9 §4.1).
  - A subpackage's governing class is public, because Java allows nothing narrower. DS-6's dependency list then allows only its parent package to import it, and the script checks that.
- **DS-3 Split by sub-concept, downward.** A class that grows too large is split into a subpackage along conceptual lines (DS-2). It is not split sideways into sibling classes with verb names (`GestureHelper`, `GestureUtils`, `GestureValidator` beside `Gesture`).
- **DS-4 Fewer, coherent classes.** A class holds one concept's state, or plays one concept's role, in full. Splitting a coherent class into single-method classes is a defect, as is merging unrelated concerns into one. The test is whether the class's name, taken from the vocabulary, describes everything in it.
- **DS-5 Size triggers.** These trigger a review question, "does it hold more than one concept?":
  - a governing class or any other class over **200** lines;
  - a package with more than **8** classes.

  Lines are non-blank, non-comment lines, imports excluded. A class over the trigger stays as it is if a one-line reason sits in the architecture document's package table. The writer adds the reason, and review checks it.
- **DS-6 Declared dependencies.** The architecture document lists which packages each package may import. An import not in that list is a defect. There are no dependency cycles between packages. A script checks both.
- **DS-7 Shallow tree.** The domain packages sit at most three levels below the mod's root package. Depth must mean a concept containing its parts. If a split would go deeper, the sub-concept is promoted to a sibling package instead. Depth is counted from the concept level: from the mod's root package in the core, and from the tree root in the loader, version and client trees.
- **DS-8 Platform code mirrors the core.** Loader and version code lives in separate trees whose packages are named for the core concept they serve. For example, the Fabric automation adapter sits in the Fabric tree under the same concept name as the core's automation package. Where a platform piece lives is predictable from the concept it translates. The one exception is a loader's entry classes, which start each concept's loader code and decide nothing: they sit in the loader's tree root, and nothing else does.
- **DS-9 Sides.**
  - Code that references client-only Minecraft or loader classes (rendering, key mappings, screens, the client instance) lives under a `client` tree that mirrors the concept packages, as DS-8's trees do.
  - Common code reaches client code only through an interface registered at client start-up, so a dedicated server never loads a client class.
  - Mixin classes live in the package each mixin configuration names, mirrored by concept beneath it.

## 4. Vocabulary

The mod uses a closed vocabulary.

- **VO-1 One word per concept, one concept per word.**
  - Domain words are PRD §2's glossary, plus the PRD concept names the architecture document adopts, each defined once there: for example policy, protection, automation, gesture, gallery, admission, headroom.
  - No synonyms are allowed. "Run" is out. "Column" means only Singles' visible column. "Cell" and "cube" are out as words for a slot. "Cache" is never the name of a model. "Handler" names nothing except a loader type (VO-3).
  - A **shim** is the package that holds code for one thing that changes between Minecraft versions (ADR-1 §2). "Layer" means only a level of slots or bars, as in the PRD.
- **VO-2 Verbs from the PRD.** Operations and their methods use the PRD's verbs:
  - deposit, extract, place, grow, overflow, remove, clear;
  - rotate, toggle permanence;
  - settle, compact, topple, join, split; and arrange, the mod's own name for doing those five together after blocks appear, go or turn (ADR-2 §5).

  A method that performs one of these uses that word, and the word is not used for anything else. The exception is overrides of Minecraft or loader methods, which keep their names (`onPlace`, `onRemove`).
- **VO-3 Minecraft's own nouns where code extends Minecraft.**
  - A class that implements a Minecraft or loader type uses that type's role word in full, in Mojang's official names as every build uses them: `StackBlock`, `StackBlockEntity`, `…BlockEntityRenderer`, `…Packet`. It keeps its name when a later version renames the type.
  - A loader storage adapter is named for its loader's type: `…ItemHandler`, `…Storage`, `…ResourceHandler`.
- **VO-4 A short list of the mod's own role words.** For roles that are neither domain words nor Minecraft types, the architecture document keeps a list of at most about ten words, each defined once. The list:
  - `Operation`: one of the VO-2 verbs as an object;
  - `Rules`: the checks a concept enforces;
  - `View`: a read-only face of a model for one consumer, such as automation or rendering;
  - `Platform`: the interface the core calls into platform code through;
  - `Table`: maps inputs to an answer;
  - `Check`: refuses what does not match;
  - `Sender`: sends to the other side;
  - `Side`: the route from common to client code;
  - `Files`: the reading and writing of one concept's files.

  Adding a role word is a strategic decision (GV-2).
- **VO-5 No abbreviations** except those Minecraft or Java already use in their own API names (`id`, `nbt`, `uv`, `gui`). `Pkt`, `Idx`, `BER` and `BE` are out.
- **VO-6 The vocabulary lives in one place.** The architecture document holds the full vocabulary list: PRD words, adopted concept names, role words, and each package's concept. Code adds no word that is not on it.

## 5. Architecture rules

These turn `failure-analysis.md`'s drivers into checkable rules. Each names the failure it prevents. How each is achieved is for the ADRs.

- **AR-1 One mutation route** (prevents failure cause 1).
  - Every change to stack contents or stack blocks, and every world change the mod makes, goes through one set of operations, as in VO-2.
  - Each operation takes an actor (a player or the automation identity) and applies every PRD rule that governs it: admission, policy, height, support, protection, obstruction, attribution, sounds, drops.
  - Player gestures, every loader's automation, commands, structures and galleries only *call* operations.
  - Changes the game starts reach the mod as callbacks: breaking, explosions, fluids, pistons, commands, structures. Each callback calls an operation and does nothing else. The one exception is reading saved block data, which is AR-4's load boundary.
  - *Check:* the compiler where possible, because the pile model's mutating methods are visible only to the operations. That requires the operations and the pile model to share one package; ADR-2 says whether they do, and if not, the DS-6 script restricts who imports the mutating type. Otherwise review using the per-version call list (RV-4).
- **AR-2 Simulation is the same operation, discarded** (prevents cause 1, failure D07).
  - "Would this succeed?" and "do it" run the same code against the pile model.
  - An operation runs inside a change that is either committed or discarded, and a simulation is a change that is always discarded.
  - On loaders with transactions, the change joins the caller's transaction. On loaders with a simulate flag, the change is opened and discarded within the call.
  - There is no separate prediction of an operation's outcome anywhere. The client's limited role is AR-10.
  - A simulation's answer equals what the real call would do in the same state, for insertion and extraction alike. On some loader versions hoppers ignore the real result, so a difference destroys or creates an item (PF-11, PF-12). Where a refusing check is an event other mods observe (Forge's place events), ADR-3 states per loader how a simulation settles it without other mods seeing a placement that does not happen, and still gives the exact answer. If ADR-3 finds no way, that is a GV-4 deviation or a PRD question for the owner, not a writer's choice. Posting a place event early is not a silent check: every listener sees it (PF-42, PF-43).
- **AR-3 Derived state is published in one place, once per committed change** (prevents cause 2).
  - Comparator signal, light, collision and outline shape, client sync, automation's advertised slots and render caches are functions of a pile's model. Where the platform fixes a value per block state, as it does emitted light on Fabric, and light blocking and occlusion everywhere from 1.21.4, the publish step sets a block-state property that carries it (PF-62, PF-67).
  - One step recomputes and publishes them for each pile that committed changes touched, after the commit and no later than the end of that level's tick, or of its next tick if the change was made during or after this tick's publish step. Several commits to one pile in a tick may share one publication. On transactional loaders nothing is published before the outermost transaction closes. A discarded change publishes nothing.
  - World edits an operation decides on (placing or removing blocks, drops) take effect only if its change commits. A discarded change leaves the world as it was. A placement that the loader's own pattern makes and then reverts when its event is cancelled, as Forge and NeoForge do, counts as not taking effect, including the sound, trigger and game event that pattern does not undo (PF-41).
  - No world edit and no publication runs while a transaction is open or closing on the thread (on Fabric, while `Transaction.isOpen()` is true), because either can reach code that opens an outer transaction, which throws (PF-3, PF-8). World edits wait until the outermost transaction has fully closed. Fabric's close and outer-close callbacks run too early for this; NeoForge's `onRootCommit` does not (PF-7, PF-8).
  - A committed change cannot fail. Every check that can refuse, protection included, is settled before the commit. The one exception is the place event for a block that automation adds (ADR-3 §8). An edit that can still be blocked afterwards (an entity or a block now in the space) has an outcome stated in ADR-2 that loses no item.
  - ADR-2 and ADR-3 state, per loader, when world edits and protection events happen relative to the transaction or call.
  - `setChanged` and any `setBlock` that notifies neighbours count as publishing.
  - *Check:* no other code sends a block update, notifies neighbours, changes light, publishes a signal or calls those vanilla methods for a stack. The calls are those in the per-version call list (RV-4). The tentative placement and its revert, in the pattern the third bullet allows, settle protection and are not publishing; the call list marks them so.
- **AR-4 Invariants hold at every commit** (prevents cause 2).
  - Every committed change leaves every pile's model invariants true: no gap in a Singles visible column, no unsupported bar. The world matches the model after the publish step (AR-3).
  - The one exception is Storage settlement, which completes by the next game tick (PRD SG-3).
  - Repair after the fact happens at exactly one boundary: data loaded from outside, meaning saved worlds, commands and structures (PRD CF-12, SB-14).
- **AR-5 One engine, three type definitions** (prevents cause 1).
  - Each stack type is one definition holding its data (grid, capacity, admission) and its type-specific rules (settle, compact, topple, support).
  - The engine, the block class and the block entity are each one class used by all three types, and the automation adapter is one class per loader storage API. They ask the type definition and never test which type they hold.
  - Rendering may have one drawing part per type, because Bar draws cuboids, not items.
  - *Check:* no `switch`, `instanceof` or equality test on the stack type outside the type definitions and rendering.
- **AR-6 Vanilla routes first** (prevents cause 3). The mod uses vanilla's machinery wherever it does the job:
  - the interaction result and click flow;
  - vanilla's placement checks and placement context. Because stack blocks have no block item, the mod starts placement itself. It calls the same checks and fires the same events, triggers and statistics that vanilla's placement would, in one order for every loader, which ADR-4 §8 gives.
  - container drop helpers;
  - the item renderer, with one item transform written once and shared by measuring and drawing;
  - resource-pack ordering and reload listeners;
  - data packs for tags;
  - for the policy file, one mod-owned TOML reader and writer shared by all loaders. PRD CF-1 to CF-8 rule out the loaders' config systems.

  A parallel pipeline is allowed only by an ADR that names what vanilla cannot do. ADR-7's cached geometry is such an exception: vanilla's item renderer is slower than 0.8.3's drawing on every version measured (§8). It is still subject to QA-7.
- **AR-7 One gesture table** (prevents cause 4). One pure classifier maps keys, hands, mode and target to an outcome, as PRD CT-7 does. Client prediction, server handling and every loader's click hook call it, and none decides a click outcome on its own. One exception: the client may stop a repeat of a held button (ADR-4 §6).
- **AR-8 Platform code translates, never decides** (prevents causes 1 and 5).
  - Loader and version code converts events, storage APIs and registrations into core calls, and core results back.
  - It contains no conditional on game rules, policy, stack type, item or contents.
  - *Check:* every branch in platform code is about the platform's API, never about the mod's behavior.
- **AR-9 Version differences are confined** (prevents cause 5). Code that differs between Minecraft versions sits only in the version shims (QA-3). How the core is shared across versions is ADR-1.
- **AR-10 The server decides** (PRD NW-2).
  - The client computes only two things:
    - the gesture from the AR-7 table, which tells vanilla's click flow whether the mod consumes the click;
    - mode cycling from the synced enable flags (PRD CT-2, CT-4, CF-6).
  - It shows no deposit, extract or refusal outcome until the server sends one.
  - The client holds no other policy.
- **AR-11 Threads** (prevents failures in `issues.md`: off-thread light and meshing reads, a client disconnect handled on the network thread).
  - Game state is read and written only on the game's own server or client thread.
  - Code that runs elsewhere gets an immutable snapshot, or hands its work to the game thread. This covers light, chunk meshing and model data, network handlers, disconnect callbacks, configuration reload and file I/O (PF-106, PF-113). Data put into a packet is a copy (PF-115).
  - Server-side and client-side state are never shared, even in single-player, where both run in one process. No mutable object is reachable from both the server thread and the client thread.
  - During world generation, mod code uses only the level accessor it is given and defers anything else (housekeeping, joining) to a scheduled tick.
  - Each off-thread point is listed in the architecture document.
- **AR-12 One way to read and write each of the mod's own files** (prevents cause 3's file defects).
  - Each file the mod itself reads or writes (the policy files, last-good copies, client files) has one load path and one save path.
  - Writes are atomic. A failure leaves the previous file intact and reaches the explicit failure state the PRD describes (CF-3).
  - World data is AR-20's.
- **AR-13 State has an owner and a lifetime** (prevents the lifecycle and timing failures: reload, logout, stop and dimension-unload bugs).
  - Every piece of mutable state belongs to one declared scope: the game instance (immutable after start-up), the player's game while it runs (only for the player's own authoring state, ADR-8 §7), a server, a level, a loaded pile, a client session, a player connection, a resource-reload generation, or a data-pack-reload generation.
  - It is created when its scope starts and dropped when its scope ends.
  - Registration objects (blocks, block-entity types, sounds, payload types, key mappings) are exempt as a class.
  - Any other static mutable state is forbidden outside a short list in the architecture document.
- **AR-14 Work is bounded** (prevents the "unbounded work" failures).
  - No per-tick work for idle stacks.
  - No work proportional to more than the touched piles and their neighbours.
  - No per-frame model resolution or cache rebuild.
  - The exceptions are admin and authoring commands (galleries, `/ss write`), resource reloads (measurement) and chunk loads (set-aside checks, and one check of each pile). These are spread over ticks or frames and report progress where the PRD says so.
- **AR-15 Errors are caught at boundaries only.**
  - Exceptions from outside code are caught where the mod meets that code: other mods' item models, files, resource packs, network input, and other mods' calls through the item-storage APIs. They are turned into the failure the PRD specifies.
  - Inside the mod's own code nothing catches broadly. A bug there fails loudly, as a crash report, rather than being hidden.
- **AR-16 No code for checking's sake.** No production code, hook, flag or guard exists only to let tests or tools reach inside. The one exception is the sample check, `/ss samples` (ADR-9 §10.4), which ships in the released mod. Do not make a separate developer build for it: two builds would confuse.
- **AR-17 Slot identity** (prevents cause 2, 20/C 17).
  - A slot number given to automation names a position in the pile model, not a block.
  - Slot numbers change only when a Storage pile settles, or when a pile gains or loses blocks. Settlement never runs inside a call or transaction; it runs at most once per pile per tick, after the changes that need it. Between calls in the same tick, numbers stay valid unless a block was added or removed.
- **AR-18 Contract with vanilla for stack blocks** (prevents cause 2, 20/C 23, 24, 54).
  - The architecture document lists every vanilla mechanic that queries a stack block's state or shape: collision, outline, occlusion, suffocation, fluids and waterlogging, pathfinding, support for blocks placed on or against it, redstone, pistons, explosions, light.
  - For each, it says what the block answers and why.
  - A stack-block override of a vanilla query that is not on that list is a defect.
- **AR-19 Protocol** (prevents cause 5).
  - Every payload's content is defined once. If ADR-1 keeps Minecraft classes out of the core, the version shims only encode that definition.
  - One protocol version, shared by every Minecraft version and loader, is bumped by any payload change. Where the loader does not compare versions, as on Fabric, the mod does (PF-81; PRD NW-1).
  - Server-bound payloads are validated at the boundary (AR-15).
- **AR-20 Saved-data format** (prevents D49-style data loss; serves PRD CF-12 to CF-14).
  - Every saved stack record carries the mod's format version and the data version of the Minecraft that wrote it.
  - The single load boundary (AR-4) accepts every earlier format, and saves always write the current one.
  - Vanilla's data fixers do not reach item data held in the mod's block entities, so the mod converts it itself at that boundary.
- **AR-21 Optional mods** (prevents D47's churn).
  - An integration with another mod lives in the platform tree under the concept it serves, such as protection.
  - It is loaded only after the other mod's presence is checked, and no other class references its classes.
- **AR-22 Platform API contracts** (prevents the port-time misreadings, about 15 one-commit fixes).
  - Each platform API the mod implements or relies on has its contract summarized, with source references, in the ADR that uses it: item storage and transactions per loader, protection events, payload registration, block-entity saving.
  - ADR summaries cite survey entries rather than restating them. The code follows that summary, not memory.

## 6. Documentation

- **DO-1 Document only what is not obvious.** No blanket Javadoc, and no comment that restates the code. A comment explains a choice a reader would otherwise question: a vanilla quirk, a platform constraint, an ordering requirement.
- **DO-2 Cite the rule, don't restate it.** Where code is shaped by a PRD or rule id in a way the reader would not guess, a comment names the id, for example `// PRD SB-10: housekeeping is allowed whenever the emptying action was`. Specifications are written once, in the documents.
- **DO-3 Structure is documented once.** The architecture document is the only place for package purposes, governing classes, allowed dependencies, the vocabulary, the PRD trace, the thread points, the static-state list, the AR-18 contract, the per-version call lists and the register of tier-(b) entries (each GV-2 item, with the ADR whose mechanism it uses). No per-package copies exist to drift.
- **DO-4 Planning documents state current decisions only.** The documents of §8 say what holds, in the present tense. A decision not to do something is written as a rule, "Do not do X", with a short reason where a reader needs it to apply the rule. An owner decision is written as a rule where it governs, without citing the decision.
  - Each document ends with an appendix titled "History": its status and acceptance date, one dated line for each amendment, the owner's answers that shaped it (one line each), and its review files. Drafts, reviews, options considered, owner quotes, old wording and comparisons that are not requirements go there or nowhere.
  - An amendment edits the body in place and adds one dated line to the History appendix. Do not write an ADR whose subject is amending other documents.
  - Cross-references point to the section that states the rule, never into a History appendix.

## 7. Review

- **RV-1 Reviews check against ids.** A defect finding cites the PRD id or rule id it violates, and the code that violates it.
- **RV-2 A finding without an id is a proposal.** It proposes a new or amended rule, which the owner decides under GV-5. It is not counted as a defect.
- **RV-3 No convention topics.** Javadoc completeness, magic numbers, logging wording and formatting are not review categories. A formatter handles formatting.
- **RV-4 Mechanical checks where possible.**
  - The compiler checks DS-2 (package-private parts) and, where ADR-2 arranges it, AR-1.
  - Scripts check DS-6 (imports and cycles) and DS-5 (line counts).
  - Searches check VO-5. AR-1 and AR-3 are checked by search against a per-version list of the vanilla and loader calls that write stack state or publish derived state. The list is kept in the architecture document and updated at each port.
  - Review covers what cannot be checked mechanically: AR-8, DS-4, AR-18 and the PRD trace.
- **RV-5 Decided findings stay decided.** A finding the owner has rejected is recorded with its verdict, and it is not raised again unless the code it cites has changed.

## 8. The document set

The planning documents, in order (GV-1):

1. `PRD-final.md`: what the mod does.
2. This document: how good it must be, and the rules its structure obeys.
3. The ADRs, in `adr/`, one subject each; `README.md` lists them. They decide the design within this document.
4. `architecture.md`: the structure the ADRs decided. It holds the package tree, with each package's concept, governing class and public Minecraft subclasses; the allowed dependencies; the vocabulary; the PRD trace; the thread points; the static-state list; the AR-18 contract; the per-version call lists; and the register of tier-(b) entries.
5. `process.md`: the stages in which the code is written from those documents. It decides no design.

### Inputs

These are evidence the documents cite. They decide nothing.

- **Platform sources.** Readable source for every release version: vanilla Minecraft, each loader, Fabric API, and each integrated claim or protection mod per loader, for the builds each release compiles against. `survey/sources.md` lists them and what is missing; each version's directory lists its own in `SOURCES.md` (GV-8).
- **Platform survey** (GV-7, GV-9), in `survey/`, with its index in `survey/INDEX.md`. `PF-` numbers are its entries. For each API and mechanic the mod uses, it holds the facts the decisions rely on, checked in source for each release version and loader, with citations. It covers item storage and transactions, payloads, block-entity saving and loading, item models, block-entity renderers, registration, events and their order, protection hooks, client and server threading, what each transactional loader allows while a transaction is open and during its close callbacks, and the vanilla mechanics of AR-18. It is AR-22's source.
- **Rendering measurement.** 0.8.3 and a minimal prototype that draws through vanilla's item renderer, in the QA-4 render scene, on 1.20.1 and 26.3, Fabric, no graphics mod. The prototype was slower on both, so ADR-7 starts from 0.8.3's drawing method (AR-6). The kit is in `proof-render/`. The prototype is throwaway: it is not subject to this document, and none of it is kept.
- **`failure-analysis.md`** (in `redo/`): the causes of 0.8.x's defects, which §5's rules prevent.

## Appendix. History

- **Status:** draft 19, 2026-12-18. Drafts 3 to 19 applied three review rounds (`principles-review-round-*.md`, `principles-lead-round-*.md`), the survey's corrections (`principles-survey-corrections.md`) and the amendments below.
- **2026-12-14, the owner's answers to draft 1:** size trigger 200 lines for every class, package trigger 8 (DS-5); the render scene compared against a jungle, not chests (QA-4); the VO-4 role words accepted as a starting list; singular concept packages with the governing class named for the concept (DS-1, DS-2); no test suite (§2).
- **2026-12-15, the owner's answers to rounds 1 and 2:** QA-4's 30-second averages after 30 seconds of warm-up and the 10% automation bar; GV-6 accepted; platform facts checked before writing, on every release version (GV-7); GV-5's three tiers, the owner deciding tier (a); PRD CF-6 limited to the enable flags; two tiers for reading platform source, and survey extension is document work at any time (GV-8); one Librarian (GV-9); no graphics mod required or designed for, Sodium only as an in-game compatibility check, graphics mods' source not studied (QA-4, QA-7, GV-7); the survey's eight wording corrections in AR-2, AR-3, AR-6, AR-11 and AR-19; compasses and clocks stay still while stacked (PRD AP-4c); the word "shim", replacing "version layer" (VO-1).
- **2026-12-16:** with ADR-2, AR-3's next-tick publication and AR-14's chunk-load check; with ADR-3, AR-3's exception for automation's place event; with ADR-4, AR-6's single placement order and AR-7's held-button exception.
- **2026-12-17:** with ADR-6, QA-5's crash rule for state outside chunks; with ADR-8, AR-13's scope for the player's game. The render scene was given four sizes after a single 64×64 floor dropped every renderer to 1 to 4 frames per second. The second measurement (16, 64, 256 and 1,024 stacks; 1.20.1: 0.8.3 at 367, 106, 28, 6.9 fps, the vanilla-renderer prototype at 264, 72, 18, 4.6; 26.3: 0.8.3 at 630, 243, 59, 15.5, the prototype at 114, 9, 0.2; the jungle at about 1,600 and 900 fps) set the pass mark to 0.8.3's frame rate and ADR-7's starting point to 0.8.3's cached geometry (QA-4, AR-6). An earlier measurement on 26.1.2 showed per-frame model resolution taking 120 fps to 5 (QA-4's client rule).
- **2026-12-18:** with ADR-9, AR-16's sample-check exception, QA-5's fluid-tool exception, DS-2's public-class kinds and `Stack` prefix, VO-2's "clear" and "arrange", and five role words (VO-4). The structure amendments, recorded in ADR-1's History appendix: the package roots (DS-1, ADR-1 §8) and the trace before code exists (QA-1). The body was made ahistorical: the owner-decision list and the plan of §8 moved here or became rules, DO-4 was added, and GV-5(a) sends amendments to the History appendix.
- **2026-12-18:** GV-1 places the process document after the architecture document; GV-6 names PRD §16 and requires telling the owner when a question is added.
- **2026-12-18:** DS-8 places each loader's entry classes in its tree root (owner).
