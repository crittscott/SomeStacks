# ADR-1: Version strategy and core boundary

## 1. The question

The mod ships for ten Minecraft versions and up to three loaders each. This decision says how the versions share code, what the shared code may touch, and where code that differs by version goes. It must satisfy QA-3 (a fix is made once), AR-8 (platform code translates, never decides) and AR-9 (version differences are confined).

## 2. Decision in brief

1. **One source tree, one branch, all ten versions.** A commit is a commit for every version.
2. **One shared core holds the mod's behavior.** Its source is the same for every version and every loader. It uses only Java, Minecraft's own classes and the libraries that come with Minecraft, and only names that are valid in all ten versions. It never uses a loader's classes. The core is source code, not one finished file: each version compiles it again against its own Minecraft.
3. **Loaders are still used.** A mod can't run without one. Each loader has its own small body of code that starts the mod, registers its blocks, receives the loader's events, and gives the core what only a loader can, such as item storage for automation. That code calls the core, and the core calls it through one interface, `Platform`.
4. **Code that must differ between Minecraft versions is kept in version shims** ("shims" below). A shim is a small package for *one* thing that Minecraft changes, such as saving and loading. There are many shims, not one per version. A shim holds one variant for each time Minecraft changed that thing.
5. **Every version keeps its own Gradle build**, in its own directory. That directory holds no Java.

**Example.** Suppose Minecraft changes feature X in 1.21.1 and again in 1.21.11. The shim for X has three variants:

| Variant | Versions that use it |
| --- | --- |
| `1.20.1` | 1.20.1 |
| `1.21.1` | 1.21.1, 1.21.4, 1.21.8 |
| `1.21.11` | 1.21.11 and all of 26.x |

Nothing is copied for 1.21.4, 1.21.8 or 26.x. The finished jar for 1.21.8 on Fabric holds the core, the `1.21.1` variant of X, the right variant of every other shim, and the Fabric code.

### Glossary

These words describe how the code is organized. The PRD's glossary holds only words for what the mod does. The architecture document's vocabulary list (VO-6) holds these too.

- **0.8.x** — the last released versions of the mod, one branch per Minecraft version, before the redo.
- **Build** — the Gradle project for one Minecraft version. It produces one jar per loader.
- **Core** — the shared source that holds the mod's behavior, the same for every version and loader.
- **Loader code** — the source for one loader (Fabric, Forge or NeoForge), shared by all the versions that loader supports. It is not a shim: it does everything needed to run on that loader, not one thing that changed.
- **Platform** — in general, a Minecraft version and a loader together. Written `Platform`, the interface through which the core calls loader code.
- **Port** — the work of making the mod run on a new Minecraft version.
- **Version shim**, or **shim** — a package for one thing that Minecraft changes between versions. Where a loader changes something between versions, the loader code has shims of its own, built the same way.
- **Loader shim** — a loader's own shim, for a loader name or signature that changes between the versions that loader supports.
- **Variant** — one form of a shim's code, named for the first Minecraft version it serves. Each build compiles one variant of each shim.
- **Shared code of a shim** — the part of a shim that is the same in every version, in its `shared/` directory.
- **Tree** — the code of one kind with its own root package: the core, the core's shims, one loader, or that loader's shims (§8).
- **Tree root** — the package a tree's packages sit under.
- **`<root>`** — the mod's root package, `com.github.crittscott.somestacks`.

## 3. Evidence

**Most of the Minecraft names the mod uses never change.** Of the 334 Minecraft members that 0.8.x's non-client common code calls or overrides (PF-118 to PF-121):

| Group | Members | Share |
| --- | --- | --- |
| Valid as written in all ten versions | 264 | 79% |
| Also valid from 1.21.1 on, missing in 1.20.1 | 25 | 7% |
| Only renamed or moved | 18 | 5% |
| Changed shape or replaced | 27 | 8% |

The loaders don't alter any of these signatures (PF-126). The changes are in a few areas: saving and loading, item data, block callbacks, permissions and identifiers.

"Valid" means it compiles. It does not mean it behaves the same: `ItemStack.CODEC` exists everywhere but writes a different format in 1.20.1 (PF-122).

**Build forms and Java.** There are two build forms: remapped up to 1.21.11, unremapped from 26.1. Java is 17 for 1.20.1, 21 for 1.21.x and 25 for 26.x (PF-123).

## 4. What not to do

- **Do not keep a branch per version,** even with fixes merged forward: a fix would be ten commits with ten chances of a conflict or an omission, and the branches would keep growing apart (QA-3).
- **Do not use a preprocessor** such as Stonecutter, with version conditions in comments: the conditions would sit inside behavior code, which AR-9 forbids, and a reader would see several versions of a method at once.
- **Do not hide Minecraft's classes from the core behind interfaces.** This mod works mostly on Minecraft's own objects (item stacks, block positions, levels, players); the core would need its own version of each, and code in every version to convert, to avoid names of which 79% never change (AR-6, QA-9). The core *may* use Minecraft's classes; it is not required to. Logic that doesn't need them is written without them, and needs no interfaces to keep it separate.
- **Do not have the build rename names** (such as `ResourceLocation` to `Identifier`) before compiling: the source on disk would no longer be what is compiled, and only 18 of 334 members are pure renames.
- **Do not put the core in a repository of its own:** a fix that touches the core and a shim would be commits in two or more repositories, and a version's build would no longer say which core it was built with.

## 5. The core

- The core is the mod's behavior: the pile, the operations, the rules, the gesture table, commands, configuration, and the client logic that doesn't depend on drawing calls.
- It may import a Minecraft class or call a Minecraft member only if the same source is valid in all ten versions. Compiling against all ten is what proves it. `survey/shared-names-table.csv` is a guide for writers, not the proof.
- Where a member compiles everywhere but the survey says it *behaves* differently (for example `ItemStack.CODEC`, PF-122), the core uses it only if the difference can't affect the mod. Otherwise it goes through a shim.
- It imports no loader class. It calls loader code through `Platform` (VO-4), an interface that each loader implements and hands to the core when the game starts.
- It uses only language features and library classes that Java 17 has, because 1.20.1 uses Java 17. Later Java versions compile the same source. Records, sealed types and `switch` expressions are available. Pattern matching in `switch` is not.
  - No jar mixes Java versions. Each build compiles everything in its jar (core, shims and loader code) with that Minecraft version's Java: 17, 21 or 25.
  - A shim variant that only later versions compile may use those versions' newer Java.
- It never tests which Minecraft version is running. The data versions of old saved worlds are a different thing, and the code that loads old worlds may name them (AR-20).

## 6. Version shims

**What a shim is.** A shim is a package for one concept whose Minecraft calls change between versions. Each variant of a shim declares the same classes, with the same names and the same members as far as the core uses them. A build compiles exactly one variant, so the core simply calls the class. There is no interface, registration or run-time choice.

**One variant per change.** A variant is named for the first version it serves and applies until the next one. Saving and loading, for example, has three variants: `1.20.1`, `1.21.1` and `1.21.8`. The 26.x builds use `1.21.8`; nothing is copied for them. A build takes, for each shim, the newest variant not later than its own version. A variant must compile in every version it serves. A shim may have no variant for versions older than its first one; those builds compile nothing from it, so only code in the same situation may use it.

**A missing variant may cause no error.** If a version needs a new variant and nobody wrote one, the build uses the older one. Code then usually fails to compile, but a wrong resource (a model, tag or text file) does not. The build therefore checks resources itself (§8).

**Dependencies run one way** (DS-6).
- The core imports shims. The core's shims never import the core. A loader's own shims may import it, as other loader code does.
- Code of a shim that doesn't vary sits in that shim's `shared/` directory and is compiled into every version. The mod's own identifier value is an example.
- A shim uses another shim only where the architecture document lists it.

**Callbacks.** Some changes are in methods Minecraft calls on the mod (PF-121). For those, the shim holds a superclass between Minecraft's class and the core's. It overrides the version's method and passes the call to an abstract method of its own, whose parameters never change. There is still one block class and one block-entity class with behavior, in the core (AR-5).

**Small shims, so variants don't copy each other.** A shim covers one thing that changes. Where several callbacks change at different versions, each callback gets its own superclass, and each superclass extends the one before: Minecraft's `Block`, then light, then removal, and so on, then the core's `StackBlock`. ADR-9 §7.2 fixes this order, since each superclass depends on the one it extends. When 26.1 renames the light method, only the light superclass gets a new variant. Code two variants would share goes in `shared/`.

**A shim translates and never decides** (AR-8). It has no condition on stack type, policy, contents, game rules or version.

**Code that only one version needs** is core if its logic can compile everywhere, as the JSON policy migration can (PRD CF-15). Only the call that starts it is in a shim, with an empty variant elsewhere.

**The shims needed for non-client code, from the survey.** ADR-9 §7.1 gives their package names.

| Shim | Variants begin at | Why |
| --- | --- | --- |
| Saved data | 1.20.1, 1.21.1, 1.21.8 | load and save methods, tag reading (PF-26, PF-120, PF-121) |
| Item data | 1.20.1, 1.21.1 | NBT against components: equality, copying, packet form (PF-122) |
| Block use | 1.20.1, 1.21.1, 1.21.4 | `use`, then `useItemOn` (PF-121) |
| Block shape update | 1.20.1, 1.21.4 | `updateShape` (PF-121) |
| Block light | 1.20.1, 1.21.4, 26.1 | light block, skylight and shade (PF-121, PF-274) |
| Block removal | 1.20.1, 1.21.1, 1.21.8 | `playerWillDestroy`, `onRemove` and its successors (PF-24, PF-121) |
| Block comparator | 1.20.1, 1.21.11 | `Direction` added (PF-121) |
| Block construction | 1.20.1, 1.21.4, 26.2, 26.3 | registry key, block-entity type, push reaction (PF-88, PF-119) |
| Identifiers and registry lookup | 1.20.1, 1.21.1, 1.21.4, 1.21.11 | construction, `getValue`, `ResourceLocation` to `Identifier` (PF-117, PF-119, PF-123) |
| Permissions | 1.20.1, 1.21.11 | levels became checks (PF-120) |
| Player messages | 1.20.1, 26.1 | overlay message (PF-120) |
| Item drops to a player | 1.20.1, 26.3 | `drop` (PF-120) |
| Advancement triggers | 1.20.1, 1.21.11, 26.2 | trigger classes moved (PF-119) |
| Payload form | 1.20.1, 1.21.1 | packets against typed payloads (PF-117) |

- The update tag also changes at 1.21.1 (PF-121) and joins the saved-data shim. Pathfinding has its own shim, `pathfinding` (ADR-9 §7.1, §11.3).
- **The identifier's type name changes**, so the core can't write it in a field or parameter. It uses the mod's own small identifier value from that shim's `shared/` directory. `ItemStack`, `BlockPos`, `Level`, `Player` and `Component` keep their names and are used directly.
- **The client shims** are in ADR-9 §7.3, and drawing in §7 below.

**Loader shims.** Each loader's tree has its own shims, laid out as the core's are. From PF-289 and the entries cited:

| Loader | Shim (concept) | Variants begin at | Holds | Source |
| --- | --- | --- | --- | --- |
| Fabric | `pile` | 1.20.1, 26.1 | the level tick events (`END_WORLD_TICK`, then `END_LEVEL_TICK`) | PF-289 |
| Fabric | `network` | 1.20.1, 1.21.1, 26.1 | payload registration and sending | PF-289 |
| Fabric | `client/network` | 1.20.1, 1.21.1 | payload receivers | PF-198 |
| Fabric | `client/appearance` | 1.20.1, 1.21.11, 26.1 | reload-listener registration; client command registration (26.1) | PF-198 |
| Fabric | `client/gesture` | 1.20.1, 26.1 | key-mapping registration | PF-198 |
| Forge | each concept with a Forge listener, server or client | 1.20.1, 1.21.8 | adding listeners: one bus, then each event's own `BUS` and cancelling by return value | PF-49, PF-289 |
| Forge | `pile` | 1.20.1, 1.21.1, 1.21.8, 1.21.11 | the tick events: `phase`, then `.Pre` and `.Post`, own bus, no `Phase` | PF-265, PF-289 |
| Forge | `network` | 1.20.1, 1.21.1, 1.21.11 | the channel and sending (`NetworkRegistry`, then `ChannelBuilder`; `Identifier` from 1.21.11); putting `ClickState` into the click queue from 1.21.11 | PF-289, ADR-4 §7 |
| Forge | `protection` | 1.20.1, 1.21.8 (PF-262); a 1.21.11 variant only if the interface change alters the call text | making and posting `BlockEvent.BreakEvent` | PF-262 |
| NeoForge | `pile` | 1.21.1, 1.21.11 | the storage adapter (`…ItemHandler`, then `…ResourceHandler`) and its capability (`Capabilities.ItemHandler.BLOCK`, then `Capabilities.Item.BLOCK`) | ADR-2 §6, PF-6, PF-269, PF-289 |
| NeoForge | `protection` | 1.21.1, 26.1.2 | the break event (`BlockEvent.BreakEvent`, then `BreakBlockEvent`) | PF-263, PF-289 |
| NeoForge | `client/network` | 1.21.1, 1.21.8 | sending to the server (`PacketDistributor`, then `ClientPacketDistributor`) | PF-198, PF-289 |
| each | `protection.<claim mod>` | as the survey shows for that claim mod | the claim mod's class | ADR-3 §10 |
| each | `block`; `client/appearance` (frame-start event) | as PF-86, PF-87 and ADR-7 §4.4 show | registration calls; the frame-start event | PF-86, PF-87, ADR-7 §4.4 |

- Payload handler signatures per version are not compared in the survey (PF-289). A writer of a `network` loader-shim variant asks the Librarian first.
- A loader shim that a survey entry supports may be added under tier (b) (§11). One that no survey entry supports needs an amendment.

## 7. Rendering families (QA-3, QA-4)

Two things change at different versions, so they are two shims, not one list of families.

| Item render (PF-93, PF-97) | Versions |
| --- | --- |
| A: baked model, then `render` | 1.20.1, 1.21.1 |
| B1: render state with `leftHand` | 1.21.4 |
| B2: render state without it | 1.21.8 |
| C: `submit`, `ItemOwner` | 1.21.11 |
| D: as C, with different model parts underneath | 26.1, 26.1.1, 26.1.2, 26.2, 26.3 |

| Block-entity renderer (PF-101) | Versions |
| --- | --- |
| `render` | 1.20.1, 1.21.1, 1.21.4 |
| `render` with camera position | 1.21.8 |
| extract, then submit | 1.21.11 |
| the same; one parameter's class moved | 26.1 to 26.3 |

- ADR-7 §5 gives the variants: shims `itemrender` (A, B1, B2, C, D), `capture`, `drawoutput` and `blockentityrenderer`.
- The last two renderer variants differ by one import (PF-101). Everything else they need goes in `shared/`.
- Client names do change in small ways: turning the drawing position, for example, is a different call in 26.3 (PF-127).
- **The renderer passes what items are drawn into to `itemrender`** as a `DrawOutput`, the one class of shim `drawoutput` (ADR-7 §5).
- What is drawn (which items, where, at what scale and rotation) is decided in the core. Only the calls that draw it are in shims.
- **QA-4 measures the oldest version of each family:** 1.20.1, 1.21.4, 1.21.8, 1.21.11, 26.1 and 26.3. On two loaders with two scenes that is 24 measurements.

## 8. Repository, builds and releases

The tree is in `universal/` under the SomeStacks root:

```
core/                                shared code and resources
shim/<concept>/shared/               shim code that doesn't vary
shim/<concept>/<version>/            one directory per variant
loader/<loader>/                     shared loader code, mixins, and the metadata template
loader/<loader>/shim/<concept>/...   the loader's own shims, laid out the same way
gradle/                              the build logic, once, including the variant rule
version/<version>/                   that version's numbers, a settings file and short stubs. No Java.
```

Each of the code directories (the core, a shim's `shared/` or variant, a loader) holds up to three source roots: `java/`, `client/java/` and `resources/`.

- **Builds.** Each `version/<version>/` is its own Gradle build. It has a common module with the core and its shims, compiled against vanilla, and one module per loader. That separation stops the core from using a loader's additions to Minecraft's classes by accident (PF-126).
- **Choosing variants.** The build script computes them by the rule in §6. They are never listed by hand.
- **A test mod.** Where a build declares a test mod, starting a Forge client compiles it first: Forge loads every mod the build declares.
- **Client code and mixins** keep DS-9's rules: a `client` tree in the core, in shims and in loader code, and mixins in the package their configuration names.
- **The build checks resources.** Minecraft reads resources only when the game runs, so the compiler can't find a mistake in one. A Gradle task, part of every version's normal check, fails the build instead. It examines the resources that go into each jar:
  - Every file is valid JSON, and is in a directory that this Minecraft version reads. This finds a tag left in `tags/blocks` when the version reads `tags/block`, which the game would ignore without a message.
  - Every reference leads to something that exists: from block state to model, from model to texture, from sound event to sound, from code to translated text.
  - The files in the mod's own formats (render overrides and bar textures) are read by the mod's own reader, and any error fails the task. Running that reader outside the game is untested. If it can't be done, a script checks the format.
  - What this can't find is a file that is well formed but that Minecraft rejects. Before a release or at the end of a port, each version's development server starts once, and any error it logs about the mod's files is a failure. A server doesn't read models or textures, so the owner's look in game covers those.
  - **Effect on the code:** the mod needs no checks of its own for the resources it ships. It still handles errors in files that players and pack authors write, as the PRD requires, and both kinds go through the same reader.
- **Resources follow the same rule as code.** Shared ones are in `core/`. Ones Minecraft changes, such as the tag directory names, are in a shim variant. Version and pack-format numbers are filled into one shared template per loader from the version build's properties.
- **26.1, 26.1.1 and 26.1.2 stay separate builds.** Their vanilla code is all but identical (PF-124), but NeoForge's API changed at 26.1.2, and whether one jar loads on all three is unproven (PF-125). Because the source is shared, three builds take more computer time but no more work.

**Java packages.**

| Tree | Tree root | A concept package | Its client tree |
| --- | --- | --- | --- |
| core | `<root>` | `<root>.pile` | `<root>.client.gesture` |
| core shims | `<root>.shim` | `<root>.shim.blockuse` | `<root>.shim.client.itemrender` |
| a loader (`forge`, `neoforge`, `fabric`) | `<root>.<loader>` | `<root>.forge.pile` | `<root>.fabric.client.gesture` |
| a loader's shims | `<root>.<loader>.shim` | `<root>.neoforge.shim.pile`; a claim mod's: `<root>.fabric.shim.protection.<claim mod>` | `<root>.fabric.shim.client.network` |
| mixins of a loader | `<root>.<loader>.mixin` | — | `<root>.fabric.client.mixin.gesture` |

- **Every variant of a shim declares the same package,** with no version in its name; one variant is compiled in each build (§6). A shim's `shared/` directory has the same package.
- **`client` comes directly under each tree root,** and the client tree mirrors the concept packages (DS-9). A client package is a different Java package from the concept package it mirrors, so `ClientClick` in `<root>.client.gesture` can't reach `GestureTable` in `<root>.gesture`.
- **Loader code is in other packages than the core,** so it reaches a core package only through its governing class and the public classes of ADR-9 §4.1. Java without modules lets any source file declare any package, so the compiler alone does not stop a class outside the core from declaring a core package. ADR-2 §12's script stops it: no class outside `core/` declares a core package, since that would give it package-private access.
- **Mixins** are in a package of their own under the loader's `mixin` (or `client.mixin`) root, mirrored by concept, as each mixin configuration names it (DS-9).
- DS-7 counts depth from each tree root. DS-6's script finds a class's tree from its package's first segments.

**Git.** The code lives in `universal/` on the branch `universal` of the mod's repository. That branch has its own history and shares no commit with the 0.8.x branches. The owner creates it and runs all Git. When code starts, the PRD, principles, ADRs, architecture document and survey move into `universal/`, so a change and its document entries are one commit (GV-5).

**Releases.**
- All ten versions are worked on together, and the redo is released for all ten at once, when all are done. Nothing of the redo is released before that.
- One mod version number covers all ten Minecraft versions. A release is a tag on the branch.
- After that release, an urgent fix for one Minecraft version goes in the shared tree and may be released for that version alone. All ten must still compile.
- If the branch isn't releasable at that moment, a short-lived branch starts from the last release tag, and its fix is merged back.
- Retiring a version deletes its `version/` directory and every variant no remaining version uses.
- **The 0.8.x branches** are maintained until the redo's release. Until then, a fix both need is made twice; that is the one accepted exception to QA-3. No 0.8.x release changes a saved form or settings file.

**A new Minecraft version** is ported by adding its `version/` directory and compiling. Each error is a Minecraft change. It is fixed by adding a variant to the shim concerned, or, if the core used a name that has just changed, by moving that use into a shim.

**When to compile.** Compiling is part of finishing a change, not of writing each line. A writer finishes a coherent piece, compiles it on one version, and fixes that. All ten are compiled once, when the change is complete, and again only for the versions a fix affects. The runner reports only the first errors per version, not whole logs.

## 9. Consequences

**Better**
- A behavior fix is one change, one review and one commit.
- Core code has no second copy, so copies can't come to differ. Duplication between a shim's variants is checked at review.
- The work of a port is mostly writing its new variants.

**Worse, or needing care**
- **Every core change can break any version.** All ten must compile before a change is done. §8 says when that is done.
- **All versions move together.** A risky change can't be tried on one version alone.
- **The core can use only what 1.20.1 has:** Java 17, and names that exist there. Seven of the fifteen non-client shims (ADR-9 §7.1) change at 1.21.1, so they have a variant only 1.20.1 uses.
- **Same name, different behavior** is an error the compiler can't find. The survey lists the known cases, and review checks every core use of a member the survey marks.
- **There are several superclasses between `StackBlock` and `Block`,** and a reader may need to look at each.
- **An editor shows one version at a time:** open one `version/` directory as the project.

## 10. The tree's own build setup and tooling

- **Do not use or change modkit for the redo.** `universal/` has its own build setup and tooling, written for it:
  - one source tree with ten version builds, and the variant rule (§6);
  - the resource check (§8);
  - the check scripts (§11; `process.md` §3);
  - one check, one review and one change record, run from the top of the tree, with ten compiles below it; the tools read source anywhere in the tree;
  - a staged runner without a GameTest stage, since the redo has no test suite;
  - the tree's own `CLAUDE.md`.
- Which shims exist is decided for each mod. The structure is meant to serve the owner's other mods too. Whether any of this setup is carried back to modkit is decided after the plan has worked here.

## 11. What writers may add, and how it is checked

**Under tier (b)** (GV-5), each recorded in the architecture document in the same change:
- a new variant of an existing shim, citing the survey entry for the change;
- a member added to a shim, in every variant at once;
- moving a Minecraft name from the core into an existing shim;
- a `version/` directory for a new Minecraft release the owner has decided to support;
- a loader shim for a loader name or signature that a survey entry shows changing, or a new variant of a listed one, recorded in the architecture document's loader-shim table with its PF entry (§6).

None of these covers a mixin, access widener or access transformer. A new core shim, a loader shim that no survey entry supports, or a new interface between core and loaders needs an amendment, which is the owner's.

**Checks**
- All ten versions compile. This is the proof for §5's main rule.
- A script checks that `core/` imports no loader class; that shims import neither the core nor an unlisted shim; that `version/` holds no Java; that no class exists both in the core and in a shim; that no class outside `core/` declares a core package (ADR-2 §12); and that nothing outside a `client` directory imports client code (ADR-5 §8).
- Review checks that shims translate and don't decide, and that variants don't repeat each other.
- The resource check in §8 passes for every version.
- At each port, the size of every new variant is reported (QA-3).

## Appendix. History

- **Accepted** by the owner, 2026-12-16 (draft 4), after the proof build. Drafts 2 and 3 applied `ADR-1-review-round-1.md` and the owner's answers.
- **The proof build** (`proof-adr-1/`, 2026-12-15) built seven jars (1.20.1, 1.21.11 and 26.3, on their loaders) from source outside each version's directory, with the variant rule and two stacked shim superclasses. Each loaded on a development server, and the owner checked all seven development clients and the two packaged 1.20.1 jars in game on 2026-12-16. It was built before shims had that name, so its files say "layer".
- **The owner's answers, 2026-12-15:** 1.20.1 stays and must be supported; one directory and one branch; agents may run Gradle for the proof build; compiling has no time limit, and what matters is when it happens; the structure is also for the owner's other mods.
- **2026-12-18, ADR-9:** §6 (pathfinding and the update tag) and §7 (shim names).
- **2026-12-18, wording** corrected from `architecture-review-round-1.md`; no decision changed.
- **2026-12-18, structure amendments** (drafted as ADR-10 from `architecture-review-round-1.md`, `architecture-review-round-2.md` and the Librarian's batch 023, PF-285 to PF-289; the owner answered "Accept all"): the Java packages (§8), the `blocklight` row and the loader-shim table (§6), and loader shims under tier (b) (§11). The same amendments are in ADR-2 §4 and §12, ADR-3 §5, ADR-4 §7 and §8, ADR-5 §8 and §9, ADR-7 §5, ADR-9 §4.3, §5, §6.2, §6.3, §7.3, §11.1 and §11.4, `architecture.md`, and principles DS-1 and QA-1. ADR-10 was then folded into those sections and removed.
- **2026-12-18, the owner's decisions:** the redo does not use or change modkit, and `universal/` gets its own build setup and tooling (§10); the code lives in `universal/` on branch `universal`, with its own history, and the owner runs all Git (§8); all ten versions are worked on together and released at once, the 0.8.x branches are maintained until then, and no 0.8.x release changes a saved form or settings file (§8).
- **2026-12-18:** made ahistorical; the evidence of 0.8.x's commits and diffs, the options narrative and the proof's results moved out of the body.
