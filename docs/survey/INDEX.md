# Platform survey index

The Librarian's record (principles GV-7, GV-9). One line per entry. Check here before asking a platform question; read only the entries you need.

Entries live in topic files in this directory (for example `storage.md`, `events.md`, `rendering.md`). The Librarian adds topic files as needed and lists them below.

## Entry format

Each entry in a topic file:

```
### PF-<n> <the question, as a question>
- Fact: <what the platform does, in plain words; no advice>
- Checked: <version and loader> `<path under platform-<version>/>:<lines>`, one line per source read in full
- Versions: <later versions compared, and where the cited code differs, what changes>; or "not yet compared"
- Unsettled: <only if source cannot settle it: what measurement or in-game check would>
- Asked by: <batch id>; Cited by: <documents that rely on it>
```

A correction edits the entry in place, says "Corrected <date>: <what changed>", and lists the citing documents to recheck.

## Topic files

- `storage.md`: transactions, item handlers, and who calls them (PF-1 to PF-19); returned stacks and resources, cached lookups (PF-138 to PF-142); NeoForge transaction state, registering item storage (PF-268, PF-269); Forge attached capabilities and their invalidation (PF-275); `getLifecycle` in every NeoForge version from 1.21.11 (PF-288)
- `block-entities.md`: `setChanged`, `setBlock`, saving, client sync, `Clearable` (PF-20 to PF-34); entering and leaving a level, `blockEntityChanged`, dropping items (PF-128 to PF-132); lookups during chunk load and unload, what `setBlock` calls (PF-143 to PF-148); game events for content changes and removal, structure mirroring and block-entity data (PF-266, PF-267); `rotate` and `mirror` overrides (PF-277); containers that drop when replaced, `getBlockState` on an unloaded chunk (PF-282, PF-283)
- `placement.md`: placing a block, place events, claim mods, fake players (PF-35 to PF-50); the item-used statistic (PF-270)
- `protection.md`: claim mods' builds, refusals and queries, Common Protection API providers, posting place and break events, the game's own permission checks (PF-149 to PF-159); where Flan and Get Off My Lawn ReServed refuse a click (PF-160); building and posting break events, firing Fabric's after-break event (PF-262 to PF-264); new `ServerPlayer` objects on respawn (PF-281)
- `clicks.md`: right clicks from the use key to the server: order, results, hooks, corrections, sneaking, packet order, hit target, held keys, game modes (PF-161 to PF-175); Forge 1.21.11 packet queue, injection point in `startUseItem`, direct calls of `useItemOn` (PF-176 to PF-178)
- `breaking.md`: how players, explosions, pistons, fluids, commands and mobs remove a block (PF-51 to PF-61)
- `block-queries.md`: what vanilla mechanics ask a block, and what is cached per state (PF-62 to PF-76); level-aware pathfinding hooks (PF-271); `canBeReplaced` with a fluid, the 26.3 tags in place of `blocksMotion`, default sound, skylight and shade (PF-272 to PF-274); slabs and tall shapes in pathfinding, the path type cache, refused bucket fluid (PF-278 to PF-280); the observed lava dispenser result on Forge 1.20.1 (PF-284)
- `networking.md`: payload threads, version checks, first play payload, config sync (PF-77 to PF-85); refused connections and their texts, Fabric version checks, payload definition and failures, block-entity data size and order, tags at login (PF-179 to PF-188); a mod's own version check, block states, item message form, who can receive a message, client saves, full buffers (PF-199 to PF-207); clients of other loaders, payload phases, local connections (PF-208 to PF-211)
- `registration.md`: registries, commands, keys, renderers, client-only code (PF-86 to PF-92); server-side loader names that change by version (PF-289)
- `rendering.md`: item rendering families, block-entity renderers, chunk meshing (PF-93 to PF-107); `PoseStack` (PF-127); item pictures that depend on the stack's data (PF-212); renderer light, item extents, animated sprites, the moving-block render type, Forge render box size, custom geometry timing, special-model items, item submit work, sprites after reload (PF-246 to PF-254); half-written vertices, mod code in feature drawing, item render types and shading, recording loader item geometry, sprite images, Forge render box signature, per-frame hooks (PF-255 to PF-261); the Forge render box in every version (PF-287)
- `threads.md`: which thread calls what, reloads, stops and disconnects, single-player (PF-108 to PF-116); threads that call the shape methods of a `dynamicShape` block (PF-285)
- `ticks.md`: server tick order and hooks, packets, game time, saving, server stop (PF-133 to PF-137); the level tick event after a level's tick (PF-265); level unload events (PF-276)
- `shared-names.md`: which Minecraft names and signatures are the same in every version (PF-117 to PF-126); per-member table in `shared-names-table.csv`
- `client-names.md`: the same for the names used by client code, by topic, with the loaders' client names; physical key state on Fabric (PF-189 to PF-198); text above the hotbar (PF-286); per-member table in `client-names-table.csv`
- `saving.md`: item data, data fixer, `SavedData`, load and save errors, reads and writes of living block entities, world config folder, refusing to start, saved block states, older versions and missing content (PF-213 to PF-228); encoding containers, the 26.3 config folder, unknown world folders, hooks after saving (PF-229 to PF-232)
- `config.md`: TOML library, config, game and world folders, reload hooks and file watching, sending the command tree, joining players and operator levels, client reload listeners and resource packs, writing a file through a temporary copy, loader config sync (PF-233 to PF-241); the old server config folder on NeoForge 26.3, `defaultconfigs`, reload listener order on 1.21.1, night-config parsing and writing (PF-242 to PF-245)

## Batches

- `batch-001.md` (2026-12-15): step 0 first pass; sources inventory and 21 questions (B19 withdrawn). Part A done 2026-12-15 (`sources.md`: what exists per version, names used, what is missing). Part B run in three groups: (1) B1-B4, B10-B13 (done 2026-12-15: PF-1 to PF-34); (2) B5-B9, B22 (done 2026-12-15: PF-35 to PF-76); (3) B14-B18, B20, B21 (done 2026-12-15: PF-77 to PF-116).
- `batch-002.md` (2026-12-15): what a shared core could rely on, C1 to C6. Done 2026-12-15: PF-117 to PF-126.
- `batch-003` (2026-12-15, raised by the ADR-1 proof build): E1 `CameraRenderState` package and renderer-interface types, corrected PF-101; E2 `PoseStack` methods, PF-127. Done 2026-12-15.
- `batch-004.md` (2026-12-16): block-entity lifetime, ticks, saving and cached lookups, G1 to G7 (for ADR-2). Done 2026-12-16: PF-128 to PF-142; settled the world-generation point in PF-33 and PF-34.
- `batch-005` (2026-12-16, raised by `adr/ADR-2-review-round-1.md` M2 and M5, for ADR-2 draft 2): H1 lookups from `setLevel`, `clearRemoved` and `setRemoved` during chunk load and unload; H2 lookups that never load or wait; H3 what `setBlock` with flags 2 + 16 calls, and the calls that do the rest afterwards. Done 2026-12-16: PF-143 to PF-148.
- `batch-006` (2026-12-16): protection and actors, K1 to K7 (for ADR-3). Done 2026-12-16: PF-149 to PF-159; corrected PF-46 to PF-50.
- `batch-007` (2026-12-16): where Flan and Get Off My Lawn ReServed refuse a click on a block (for ADR-3). Done 2026-12-16: PF-160; settled the open point in PF-155.
- `batch-008` (2026-12-16): right-click gestures, L1 to L9 (for ADR-4). Done 2026-12-16: PF-161 to PF-175; made PF-35 more exact.
- `batch-009` (2026-12-16): M1 Forge 1.21.11 packet queue, M2 `startUseItem` on Fabric (for ADR-4). Done 2026-12-16: PF-176 to PF-178.
- `batch-010` (2026-12-16): sides and networking, N1 to N7 (for ADR-5). Done 2026-12-16: PF-179 to PF-198; corrected PF-78, settled the open point in PF-115.
- `batch-011` (2026-12-16): P1 to P8, raised by `adr/ADR-5-review-round-1.md` (for ADR-5 draft 2). Done 2026-12-16: PF-199 to PF-207; corrected PF-179 and PF-82, added to PF-180.
- `batch-012` (2026-12-16): Q1 to Q5, raised by `adr/ADR-5-review-round-2.md` (for ADR-5). Done 2026-12-16: PF-208 to PF-212; corrected PF-200.
- `batch-013` (2026-12-16): J1 to J8, and questions 27 to 31 of `adr/ADR-6-old-formats.md` (for ADR-6). Done 2026-12-16: PF-213 to PF-228; added a pointer to PF-27.
- `batch-014` (2026-12-16): Q1 to Q3 and a save hook, raised by `adr/ADR-6-review-round-1.md`. Done 2026-12-16: PF-229 to PF-232.
- `batch-015` (2026-12-17): K1 to K8, for ADR-8 (configuration and files). Done 2026-12-17: PF-233 to PF-241.
- `batch-016` (2026-12-17): Q1 to Q4, raised by `adr/ADR-8-review-round-1.md`. Done 2026-12-17: PF-242 to PF-245.
- `batch-017` (2026-12-17): L1 to L9, raised by `adr/ADR-7-old-rendering.md` section 7.2. Done 2026-12-17: PF-246 to PF-254.
- `batch-018` (2026-12-17): questions 1 to 7, raised by `adr/ADR-7-review-round-1.md`. Done 2026-12-17: PF-255 to PF-261.
- `batch-019` (2026-12-17): L1 to L9 and T6, raised by `architecture.md` sections 9.6 and 11. Done 2026-12-17: PF-262 to PF-271; added pointers to PF-34 and PF-71.
- `batch-020` (2026-12-17): Q-1 to Q-6, raised by `adr/ADR-9-blocks-commands-and-structure.md` section 20. Done 2026-12-17: PF-272 to PF-277.
- `batch-021` (2026-12-18): questions 1 to 6, raised by `adr/ADR-9-review-round-1.md`. Done 2026-12-18: PF-278 to PF-283; added a pointer to PF-272.
- `batch-022` (2026-12-18): why a lava dispenser ejects the bucket at a stack on Forge 1.20.1 (owner observation). Done 2026-12-18: PF-284; added pointers to PF-70 and PF-280.
- `batch-023` (2026-12-18): questions 1 to 5, raised by `architecture-review-round-1.md`. Done 2026-12-18: PF-285 to PF-289; added the owner's test to PF-284.

## Entries

| Id | Topic | Question | Versions done | Status |
| --- | --- | --- | --- | --- |
| PF-1 | storage.md | Fabric: what does a transaction promise on commit and on abort? | Fabric all | answered |
| PF-2 | storage.md | Fabric: when do the close and outer-close callbacks run, and in what order? | Fabric all | answered |
| PF-3 | storage.md | Fabric: what may and may not happen while a transaction is open or closing? | Fabric all | answered |
| PF-4 | storage.md | Fabric: what does `SnapshotParticipant` do, and when is `onFinalCommit` called? | Fabric all | answered |
| PF-5 | storage.md | Fabric: how do `StorageUtil.move` and the simulate helpers call a storage? | Fabric all | answered |
| PF-6 | storage.md | NeoForge: which versions have `ResourceHandler` and transactions? | NeoForge 1.21.1-26.3 | answered |
| PF-7 | storage.md | NeoForge: what does a transaction promise, and when does `onRootCommit` run? | NeoForge 1.21.11-26.3 | answered |
| PF-8 | storage.md | NeoForge: what may and may not happen while a transaction is open or closing? | NeoForge 1.21.11-26.3 | answered |
| PF-9 | storage.md | NeoForge: what is the `ResourceHandler` insert and extract contract? | NeoForge 1.21.11-26.3 | answered |
| PF-10 | storage.md | Forge and NeoForge: what does `IItemHandler`'s simulate flag promise? | Forge all, NeoForge all | answered |
| PF-11 | storage.md | Does hopper and dropper insertion trust the simulation and discard the real result (Forge all versions, NeoForge 1.21.1)? | Forge all, NeoForge 1.21.1 | answered |
| PF-12 | storage.md | What does hopper extraction do with the simulated and real results (Forge all versions, NeoForge 1.21.1 to 1.21.8)? | Forge all, NeoForge 1.21.1-1.21.8 | answered |
| PF-13 | storage.md | How does NeoForge's hopper code treat a handler from 1.21.4 on? | NeoForge 1.21.4-26.3 | answered |
| PF-14 | storage.md | Do `ItemHandlerHelper.insertItem` and `insertItemStacked` discard the real result? | Forge all, NeoForge all | answered |
| PF-15 | storage.md | Which vanilla code moves items in and out of a block's storage, and on which thread? | all | answered |
| PF-16 | storage.md | Fabric: which of those callers reach a `Storage`? | Fabric all | answered |
| PF-17 | storage.md | Forge: which of those callers reach an `IItemHandler`, and in what order? | Forge all | answered |
| PF-18 | storage.md | NeoForge: which of those callers reach the item capability, and in what order? | NeoForge all | answered |
| PF-19 | storage.md | On which thread, and how, do other mods' pipes call a block's storage? | n/a | open: needs a pipe mod |
| PF-20 | block-entities.md | What does `BlockEntity.setChanged()` do? | all | answered |
| PF-21 | block-entities.md | Which blocks does the comparator update from `setChanged()` reach? | all | answered |
| PF-22 | block-entities.md | What does each `Level.setBlock` flag control? | all | answered |
| PF-23 | block-entities.md | What does `setBlock` do whatever the flags, in 1.20.1 to 1.21.4? | 1.20.1-1.21.4 | answered |
| PF-24 | block-entities.md | What replaced `onRemove` in 1.21.8 and later, and what controls it? | 1.21.8-26.3 | answered |
| PF-25 | block-entities.md | Forge and NeoForge: what changes in `setBlock` while the level is capturing block snapshots? | Forge all, NeoForge all | answered |
| PF-26 | block-entities.md | Which methods save and load a block entity's data, per version? | all | answered |
| PF-27 | block-entities.md | When do a block entity's load and save run for chunks, and on which thread? | all | answered |
| PF-28 | block-entities.md | How does block-entity data reach the client? | all | answered |
| PF-29 | block-entities.md | When in the tick are changed blocks broadcast? | all | answered |
| PF-30 | block-entities.md | What does the client do with received block-entity data? | all | answered |
| PF-31 | block-entities.md | What do the loaders store in a block entity's saved data? | all | answered; Fabric part not compared |
| PF-32 | block-entities.md | How do `/setblock` and `/fill` treat the old contents, in 1.20.1 to 1.21.4? | 1.20.1-1.21.4 | answered |
| PF-33 | block-entities.md | How do `/clone` and structure placement treat the old contents, in 1.20.1 to 1.21.4? | 1.20.1-1.21.4 | answered |
| PF-34 | block-entities.md | How do commands and structures treat the old contents, in 1.21.8 and later? | 1.21.8-26.3 | answered |
| PF-35 | placement.md | Which checks and events run between a use-block packet and the item's placement code? | all | answered |
| PF-36 | placement.md | What does `BlockItem.place` do, in order? | all | answered |
| PF-37 | placement.md | How does a placement choose its position, and when does it replace the clicked block? | all | answered |
| PF-38 | placement.md | What do the survival and obstruction checks see before placement? | all | answered |
| PF-39 | placement.md | Forge and NeoForge: when does the place event fire relative to `setBlock`? | Forge all, NeoForge all | answered; null player on Forge 1.21.1+ open |
| PF-40 | placement.md | Forge and NeoForge: what is replayed when the place event is allowed? | Forge all, NeoForge all | answered |
| PF-41 | placement.md | Forge and NeoForge: what is undone when the place event is cancelled, and what is not? | Forge all, NeoForge all | answered |
| PF-42 | placement.md | Forge and NeoForge: which placements post no place event, and can a mod post one itself? | Forge all, NeoForge all | answered |
| PF-43 | placement.md | Forge and NeoForge: what do a place event's `getPlacedBlock` and `getPlacedAgainst` report? | Forge all, NeoForge all | answered |
| PF-44 | placement.md | Forge and NeoForge: which events can refuse a click on a block, and in what order? | Forge all, NeoForge all | answered |
| PF-45 | placement.md | Fabric: which Fabric API events can refuse placement or block use? | Fabric all | answered |
| PF-46 | placement.md | What does Common Protection API offer? | Fabric all | answered; corrected 2026-12-16 |
| PF-47 | placement.md | Fabric: how does FTB Chunks refuse placement, block use and breaking? | Fabric 1.20.1, 1.21.1, 1.21.11, 26.1.x | answered; corrected 2026-12-16 |
| PF-48 | placement.md | Fabric: how does Open Parties and Claims refuse placement, block use and breaking? | Fabric all | answered; corrected 2026-12-16; mixins not compared |
| PF-49 | placement.md | Forge and NeoForge: which events do claim mods use, and in what order do listeners run? | Forge all, NeoForge all | answered; corrected 2026-12-16; bus version per loader build not checked |
| PF-50 | placement.md | Which loaders provide a fake player? | all | answered; corrected 2026-12-16 |
| PF-51 | breaking.md | Vanilla and Fabric: what runs, in order, when a player breaks a block? | all | answered |
| PF-52 | breaking.md | What does a block receive when a player starts to break it? | all | answered |
| PF-53 | breaking.md | Forge: how does the player break order differ? | Forge all | answered |
| PF-54 | breaking.md | NeoForge: how does the player break order differ? | NeoForge all | answered |
| PF-55 | breaking.md | What does `Block.dropResources` do, and what can stop the drops? | all | answered |
| PF-56 | breaking.md | What does `Level.destroyBlock` do, and which vanilla code uses it? | all | answered |
| PF-57 | breaking.md | What does an explosion do to a block? | all | answered; detonate event open |
| PF-58 | breaking.md | What does a piston do to a block it meets? | all | answered |
| PF-59 | breaking.md | What does flowing water or lava do to a block it flows into? | all | answered |
| PF-60 | breaking.md | What do mobs and fire do to a block they take or destroy? | all | answered |
| PF-61 | breaking.md | Forge and NeoForge: what can refuse a mob's change to a block? | Forge all, NeoForge all | answered |
| PF-62 | block-queries.md | Which answers are fixed per block state, and so cannot depend on block-entity contents? | all | answered |
| PF-63 | block-queries.md | Which block methods receive the level and position on every call? | all | answered |
| PF-64 | block-queries.md | What does the `dynamicShape` property change? | all | answered |
| PF-65 | block-queries.md | Collision: what does entity movement ask? | all | answered |
| PF-66 | block-queries.md | Outline and ray tests: what do they ask? | all | answered |
| PF-67 | block-queries.md | Occlusion and light: what do they ask, and when? | all | answered; threading in PF-109 |
| PF-68 | block-queries.md | Suffocation: what does vanilla ask? | all | answered |
| PF-69 | block-queries.md | Can flowing water or lava replace a non-full block? | all | answered |
| PF-70 | block-queries.md | Waterlogging and buckets: what do they ask and do? | all | answered |
| PF-71 | block-queries.md | Pathfinding: what does it ask? | all | answered |
| PF-72 | block-queries.md | Support: what do blocks placed on or against another block ask of it? | all | answered |
| PF-73 | block-queries.md | Redstone and comparators: what do they ask? | all | answered |
| PF-74 | block-queries.md | Pistons: what do they ask? | all | answered |
| PF-75 | block-queries.md | Explosions: what do they ask? | all | answered |
| PF-76 | block-queries.md | Height maps and mob spawning: what do they ask? | all | answered |
| PF-77 | networking.md | How does vanilla move a received packet to the game thread? | all | answered |
| PF-78 | networking.md | Fabric: on which thread does a payload handler run? | Fabric all | answered |
| PF-79 | networking.md | Forge: on which thread does a payload handler run? | Forge all | answered |
| PF-80 | networking.md | NeoForge: on which thread does a payload handler run? | NeoForge all | answered |
| PF-81 | networking.md | Fabric: how is a missing or different mod on the other side noticed? | Fabric all | answered |
| PF-82 | networking.md | Forge: how is a missing or different mod on the other side noticed? | Forge all | answered |
| PF-83 | networking.md | NeoForge: how is a missing or different mod on the other side noticed? | NeoForge all | answered |
| PF-84 | networking.md | When can a server first send a play payload to a joining player? | all | answered |
| PF-85 | networking.md | For comparison: do the loaders sync configs at login? | all | answered |
| PF-86 | registration.md | Fabric: when does a mod register blocks, block-entity types and sounds? | Fabric all | answered; client freeze point not compared after 1.21.1 |
| PF-87 | registration.md | Forge and NeoForge: when does a mod register blocks, block-entity types and sounds? | Forge 1.20.1, NeoForge 1.21.1 | answered; later order not compared; FML source absent |
| PF-88 | registration.md | What must a block and a block-entity type be given when constructed? | all | answered; Forge 1.21.4-1.21.11 access open |
| PF-89 | registration.md | When and where are commands registered? | all | answered; thread from 1.21.1 open |
| PF-90 | registration.md | When and where are key mappings registered? | all, partly by search | answered |
| PF-91 | registration.md | How is a block-entity renderer registered? | all | answered; Fabric 26.x access widener not found |
| PF-92 | registration.md | How is client-only code kept off a dedicated server? | Fabric 1.20.1, 26.3; Forge 1.20.1, 1.21.1; NeoForge 1.21.1 | answered; Forge and NeoForge refusal open (FML source absent) |
| PF-93 | rendering.md | Which versions share the same calls from an `ItemStack` to drawn geometry? | all | answered |
| PF-94 | rendering.md | 1.20.1 and 1.21.1: what do resolving and drawing an item do? | 1.20.1, 1.21.1 | answered |
| PF-95 | rendering.md | 1.21.4 and 1.21.8: what do resolving and drawing an item do? | 1.21.4, 1.21.8 | answered |
| PF-96 | rendering.md | 1.21.11: what do resolving and submitting an item do? | 1.21.11 | answered |
| PF-97 | rendering.md | 26.1 to 26.3: what differs from 1.21.11 below the same calls? | 26.1-26.3 | answered |
| PF-98 | rendering.md | Which parts of a resolved item can be kept, and what makes them stale? | all | answered |
| PF-99 | rendering.md | How do compasses, clocks and other changing items get their look? | all | answered; 1.21.4 not compared line by line |
| PF-100 | rendering.md | What do the loaders change between an item and its geometry? | Fabric all; Forge, NeoForge to 1.21.8 | answered; Forge and NeoForge from 1.21.11 not compared |
| PF-101 | rendering.md | What is the block-entity renderer interface in each version? | all | answered; corrected 2026-12-15 (CameraRenderState package) |
| PF-102 | rendering.md | When is a block-entity renderer skipped? | all | answered |
| PF-103 | rendering.md | Forge and NeoForge: what box is tested against the view? | Forge all, NeoForge all | answered |
| PF-104 | rendering.md | What causes a section to be meshed again? | all | answered |
| PF-105 | rendering.md | What does chunk meshing see, and on which thread does it run? | all | answered |
| PF-106 | rendering.md | Forge and NeoForge: how does block-entity data reach a block's mesh? | Forge all, NeoForge all | answered; Forge worker thread read, not measured |
| PF-107 | rendering.md | Fabric: how does block-entity data reach a block's mesh? | Fabric 1.20.1, 1.21.1 | answered; later hook code not compared |
| PF-108 | threads.md | Which threads call into a mod? | 1.20.1, 26.3; others in part | answered |
| PF-109 | threads.md | On which thread does the light engine ask blocks questions? | all but 1.21.4, 1.21.8 | answered |
| PF-110 | threads.md | On which thread do resource and data-pack reload callbacks run? | all | answered |
| PF-111 | threads.md | On which thread do config-file reload callbacks run? | n/a | open: FML source absent |
| PF-112 | threads.md | What runs when a server stops, and on which thread? | all | answered; logout events during a stop open |
| PF-113 | threads.md | On which thread do disconnect callbacks run? | all | answered |
| PF-114 | threads.md | Single-player: what do the client and server threads share? | all | answered |
| PF-115 | threads.md | Single-player: do packets over the local connection share objects between the two threads? | all | answered; 1.20.1 mod payloads open |
| PF-116 | threads.md | How does a mod tell which side it is on? | all | answered; `EffectiveSide` on workers open |
| PF-117 | shared-names.md | Which scope-list classes exist under the same full name in every version? | all | answered |
| PF-118 | shared-names.md | How many scope-list members are valid in every version? | all | answered; same signature only, behaviour not compared |
| PF-119 | shared-names.md | Which scope-list members were only renamed or moved? | all | answered |
| PF-120 | shared-names.md | Which scope-list calls and fields changed shape? | all | answered |
| PF-121 | shared-names.md | Which methods the mod overrides have the same signature in every version? | all | answered |
| PF-122 | shared-names.md | How does an `ItemStack`'s data differ between 1.20.1 and later? | all | answered |
| PF-123 | shared-names.md | What else does 1.20.1 lack that the later versions share? | all | answered; library changes open |
| PF-124 | shared-names.md | What differs in vanilla Minecraft between 26.1, 26.1.1 and 26.1.2? | 26.1-26.1.2 | answered; one jar on all three not run |
| PF-125 | shared-names.md | What differs in Fabric API and NeoForge between 26.1, 26.1.1 and 26.1.2? | Fabric and NeoForge 26.1-26.1.2 | answered; FML source absent |
| PF-126 | shared-names.md | Do Forge and NeoForge change the source signature of any scope-list member? | Forge all, NeoForge all | answered |
| PF-127 | rendering.md | Which public `PoseStack` methods exist in each version, and what can `PoseStack.Pose` rotate? | all | answered |
| PF-128 | block-entities.md | In vanilla, which of `setLevel`, `clearRemoved` and `setRemoved` run on each route into and out of a level, and in what order? | all | answered |
| PF-129 | block-entities.md | When do the loaders' block-entity load and unload callbacks run? | all | answered |
| PF-130 | block-entities.md | By which routes does a block entity enter or leave a level without the usual calls, or out of order? | all; world generation 1.20.1, 26.3 | answered |
| PF-131 | block-entities.md | What does `Level.blockEntityChanged(BlockPos)` do, and what can it reach? | all | answered |
| PF-132 | block-entities.md | What do `Containers.dropItemStack`, `dropContents` and adding an `ItemEntity` depend on? | all | answered |
| PF-133 | ticks.md | In what order does a server tick run, and where do the tick events fire? | all | answered |
| PF-134 | ticks.md | Is a player's use-item-on packet handled between ticks or during one? | all | answered |
| PF-135 | ticks.md | When in a tick does a level's game time advance? | all | answered |
| PF-136 | ticks.md | Where in the server tick are chunks saved? | all | answered |
| PF-137 | ticks.md | At server stop, what is the last hook before the levels are saved? | all | answered |
| PF-138 | storage.md | May a caller modify the stack from `IItemHandler.getStackInSlot`, and does any loader code do so? | Forge all, NeoForge 1.21.1-26.2 | answered; other mods open |
| PF-139 | storage.md | What do Fabric's `StorageView.getResource` and NeoForge's `ResourceHandler.getResource` return, and can a caller change the contents through it? | Fabric all, NeoForge 1.21.11-26.3 | answered |
| PF-140 | storage.md | Forge: when does a cached `LazyOptional` storage stop being used? | Forge all | answered |
| PF-141 | storage.md | NeoForge: when does a `BlockCapabilityCache` stop using a storage? | NeoForge all | answered |
| PF-142 | storage.md | Fabric: when does a `BlockApiCache` stop using a storage? | Fabric all | answered |
| PF-143 | block-entities.md | What happens if a block entity looks up another position in its own chunk from `setLevel` or `clearRemoved` while the chunk is loading? | all | answered; read, not run |
| PF-144 | block-entities.md | What happens if a block entity looks up another position in its own chunk from `setRemoved` while the chunk is unloading? | all | answered; read, not run |
| PF-145 | block-entities.md | Which lookups on the server thread never load a chunk or wait for one? | all | answered |
| PF-146 | block-entities.md | What is the client equivalent, and what does it return while a chunk arrives or is dropped? | all | answered; map behaviour not run |
| PF-147 | block-entities.md | A server `setBlock` with flags 2 + 16, placing a block with a block entity over air: which calls can reach other code before it returns? | all | answered |
| PF-148 | block-entities.md | Which public calls do afterwards what flag 1 and the absence of flag 16 would have done? | all | answered |
| PF-149 | protection.md | For which of our versions and loaders do FTB Chunks and Open Parties and Claims have a build? | all | answered; FTB Chunks on Fabric 26.2, 26.3 not run |
| PF-150 | protection.md | FTB Chunks: what refuses using, placing and breaking a block, and what does it test? | 1.20.1, 1.21.1, 1.21.11, 26.1.x | answered; last two from GitHub, in part |
| PF-151 | protection.md | Open Parties and Claims: what refuses using, placing and breaking a block, and what does it test? | all | answered; releases before 0.29.2 not read |
| PF-152 | protection.md | FTB Chunks: is there a query that fires no event and tells the player nothing? | 1.20.1, 1.21.1, 1.21.11, 26.1.x | answered |
| PF-153 | protection.md | Open Parties and Claims: is there a query that fires no event and tells the player nothing? | all | answered; older releases' API open |
| PF-154 | protection.md | How does an administrator give a non-player actor permission in the two mods? | as PF-150, PF-151 | answered; OPAC name lookup open |
| PF-155 | protection.md | Which claim mods register a provider with Common Protection API, and is there a Forge or NeoForge build? | all | answered; corrected 2026-12-16 |
| PF-156 | protection.md | Forge and NeoForge: what do the claim mods do when a mod posts the place event itself? | Forge all, NeoForge all | answered; read, not run |
| PF-157 | protection.md | Forge and NeoForge: what else does the helper that posts the break event do? | Forge all, NeoForge all | answered; Forge 1.21.8, 1.21.11 cancellation not run |
| PF-158 | protection.md | What do the game's own permission checks cover, and does a fake player pass them? | all | answered |
| PF-159 | protection.md | What happens beyond an answer when a mod posts a second use-block event for another position in the same click? | all | answered; read, not run |
| PF-160 | protection.md | Where do Flan and Get Off My Lawn ReServed refuse a player's click on a block? | Fabric all in part; Flan Forge 1.20.1, NeoForge | answered; read, not run |
| PF-161 | clicks.md | Client: what runs, and what is sent, from the use key to the last packet? | all | answered |
| PF-162 | clicks.md | Which click results exist, and what does each do on the client? | all | answered |
| PF-163 | clicks.md | Forge and NeoForge, client: which events can stop a right click, and what still happens? | Forge all, NeoForge all | answered |
| PF-164 | clicks.md | Fabric, client: which callbacks can stop a right click, and what still happens? | Fabric all | answered |
| PF-165 | clicks.md | What does the server do when its answer to a click differs from the client's? | all | answered |
| PF-166 | clicks.md | Which corrections does a client get after a click? | all | answered; wrong stack count not run |
| PF-167 | clicks.md | How can a listener for a block click be the last one, and on which sides is it called? | all | answered |
| PF-168 | clicks.md | When does sneaking skip the block's own use, and what does a sneak-click with a torch reach first? | all | answered |
| PF-169 | clicks.md | If a client sends a payload and then a block click, does the server handle them in that order? | all | answered; Forge 1.21.11 order not run |
| PF-170 | clicks.md | Which packet carries the sneak state, and is it handled before the click? | all | answered; exceptions not run |
| PF-171 | clicks.md | What is in the hit result sent to the server, and what does the server check? | all | answered |
| PF-172 | clicks.md | How does the client pick the target block, and what if the nearer outline has a hole? | all | answered |
| PF-173 | clicks.md | Client: what happens to a held key mapping when a screen opens, the window loses focus, or two mappings share a key? | all | answered; key release on focus loss open |
| PF-174 | clicks.md | What tells a client mod that it joined or left a server? | all | answered; return to configuration not run |
| PF-175 | clicks.md | Where do game mode, cooldown and an item in use stop a right click on a block? | all | answered |
| PF-176 | clicks.md | Forge 1.21.11: can a payload handler put its work in the same queue as the click packets? | Forge 1.21.11 | answered; read, not run |
| PF-177 | clicks.md | `Minecraft.startUseItem`: is there one injection point before the target is looked at, valid in all versions? | all | answered; no mixin run |
| PF-178 | clicks.md | What does a direct caller of `MultiPlayerGameMode.useItemOn` skip that `startUseItem` does? | all | answered |
| PF-179 | networking.md | Forge: what does the player see when the mod is missing or its version differs? | Forge | answered; read, not run |
| PF-180 | networking.md | NeoForge: what does the player see when the mod is missing or its version differs? | NeoForge | answered; read, not run |
| PF-181 | networking.md | Fabric: what does the player see when the mod is missing or its version differs? | Fabric | answered; read, not run |
| PF-182 | networking.md | Can a disconnect text name the side to update, and can it be read without the mod's language file? | all | answered |
| PF-183 | networking.md | Fabric: how can a mod compare a version before play? | Fabric, all | answered; read, not run |
| PF-184 | networking.md | Can one payload class and one encoder serve all loaders and versions? | all | answered |
| PF-185 | networking.md | When and where are payloads encoded and decoded, and what if that fails? | all | answered |
| PF-186 | networking.md | What limits the size of block-entity data sent to a client? | all | answered; read, not run |
| PF-187 | networking.md | A block is placed and its data set in the same tick: what does the client get, in which order? | all | answered |
| PF-188 | networking.md | When do item tags reach the client, and what tells a client mod? | all | answered |
| PF-189 | client-names.md | Which vanilla classes and members of the client list are the same in every version? | all | answered |
| PF-190 | client-names.md | Client names: key mappings | all | answered |
| PF-191 | client-names.md | Fabric: is the key bound to a mapping physically down now? | Fabric, all | answered; SDL mouse state not tested |
| PF-192 | client-names.md | Client names: screens and messages | all | answered |
| PF-193 | client-names.md | Client names: resource reload | all | answered |
| PF-194 | client-names.md | Client names: models and item drawing | all | answered |
| PF-195 | client-names.md | Client names: block-entity renderers | all | answered |
| PF-196 | client-names.md | Client names: textures | all | answered |
| PF-197 | client-names.md | Client names: client commands | all | answered |
| PF-198 | client-names.md | Which loader client names change? | all | answered |
| PF-199 | networking.md | Forge: when can a mod's own code first know whether the other side has the mod and which protocol number, and disconnect with its own text? | Forge all | answered; read, not run |
| PF-200 | networking.md | NeoForge: when can a mod's own code first know whether the other side has the mod and which protocol number, and disconnect with its own text? | NeoForge all | answered; read, not run |
| PF-201 | networking.md | What can a mod that replaces the disconnect screen in `ScreenEvent.Opening` read for its own text? | Forge, NeoForge | answered |
| PF-202 | networking.md | Does a loader notice that the two sides have different block state properties, and what does the client do with an unknown state number? | all | answered; read, not run |
| PF-203 | networking.md | Is `level.registryAccess()` there and right when a block entity writes its update tag and when the client reads it? | all | answered |
| PF-204 | networking.md | Does an item's message form need a real connection, and does it refuse or change anything? | all | answered |
| PF-205 | networking.md | How does each loader tell whether a given player, or the server, can receive a given message? | all | answered; read, not run |
| PF-206 | networking.md | Does client code call a block entity's save methods? | all | answered |
| PF-207 | networking.md | What happens when an item is written into a buffer with a fixed maximum and the buffer is full? | all | answered; exception class not read in source |
| PF-208 | networking.md | Forge: who is refused when a channel accepts "missing" and every version but not "vanilla"? | 1.21.1-1.21.11 Forge | answered; not run |
| PF-209 | networking.md | How far does a vanilla client or a client of another loader get when all messages are optional? | all Forge and NeoForge | answered; not run |
| PF-210 | networking.md | NeoForge: are configuration and play payloads negotiated separately, and where does `hasChannel` answer? | 1.21.1-26.3 NeoForge | answered; not run |
| PF-211 | networking.md | Do the channel checks run on a local connection, and how does a client know that it is local? | all | answered; not run |
| PF-212 | rendering.md | Which vanilla item pictures depend on container, bundle, book or other stack data? | all | answered; item model files not gathered |
| PF-213 | saving.md | Which call saves and reads one `ItemStack`, and what happens to bad data? | all | answered; not run |
| PF-214 | saving.md | Can unreadable raw data be kept exactly and written back? | all | answered; not run |
| PF-215 | saving.md | How is Minecraft's data fixer run on one saved item, and what does it convert? | all | answered; some later steps not read, not run |
| PF-216 | saving.md | Does Minecraft's chunk upgrade change a mod's block-entity data, and when does a mod learn the old data version? | all | answered; not run |
| PF-217 | saving.md | How is a mod's data stored for a level or world (`SavedData`), per version? | all | answered; not run |
| PF-218 | saving.md | When are `SavedData` files written, on which thread, in which order to the chunks, and how safely? | all | answered; not run |
| PF-219 | saving.md | What happens if a `SavedData` file cannot be read? | all | answered; not run |
| PF-220 | saving.md | What becomes of the data if a block entity's load throws, or its type is unknown? | all | answered; not run |
| PF-221 | saving.md | What happens to the chunk if a block entity throws while it is saved? | all | answered; not run |
| PF-222 | saving.md | When does a block entity first know its server level, and may it use the level's storage then? | all | answered; not run |
| PF-223 | saving.md | Which vanilla routes read a living block entity's saved data, and which write into one? | all | answered; 1.21.8-26.3 list read in part |
| PF-224 | saving.md | Where is `<world>/serverconfig`, and which event comes first once the world's folder is known? | all | answered; not run |
| PF-225 | saving.md | How can a mod stop the server from starting, with a message? | all | answered; event buses of 1.20.1, 1.21.1 and 1.21.11 read; not run |
| PF-226 | saving.md | What does Minecraft do with a saved block state that lacks a property or has an unknown one, and what is the facing property's saved name? | all | answered; not run |
| PF-227 | saving.md | What happens when a world is opened in an older Minecraft? | all | answered; loader patches not read in full |
| PF-228 | saving.md | What happens when a world was saved with a mod, block or item that is now missing or has another version? | all | answered; not run |
| PF-229 | saving.md | When one item inside a container component cannot be encoded, does encoding the outer item keep the other items? | 1.21.1-26.3 | answered; not run |
| PF-230 | saving.md | NeoForge 26.3: is an existing `<world>/serverconfig` folder read or moved now that the folder is `syncedconfig`? | 26.3 NeoForge | answered (PF-242); not run |
| PF-231 | saving.md | Does any world upgrade or vanilla action delete or move unknown folders in the world folder? | all | answered; loaders not searched |
| PF-232 | saving.md | Which hook fires after the levels are saved in a full save (autosave, `/save-all`)? | all | answered; not run |
| PF-233 | config.md | Which TOML library does each loader ship, and what does it keep when it writes a file back? | all | answered; bundled copies not read |
| PF-234 | config.md | Which calls give the config folder, the game folder and the world folder? | all | answered; not run |
| PF-235 | config.md | Which hooks run on `/reload`, and do the loaders watch config files by themselves? | all | answered; not run |
| PF-236 | config.md | How is the command tree sent again after a permission change, and is `requires` checked again? | all | answered; not run |
| PF-237 | config.md | Which event says a player has joined, and how is a player's operator level read? | all | answered; not run |
| PF-238 | config.md | Which client hook runs on each resource reload, and when relative to model baking? | all | answered; Forge and NeoForge order in PF-244 |
| PF-239 | config.md | How does a client mod learn the selected resource packs, whether a server or world pack is active, and another mod's version? | all | answered; ModList methods not read |
| PF-240 | config.md | Does Minecraft have a helper for writing a file through a temporary copy, and what does it do when the target is open elsewhere? | all | answered; Windows behaviour not run |
| PF-241 | config.md | Does any loader send server configs to clients by itself? | all | answered; not run |
| PF-242 | config.md | NeoForge 26.3: does FML's `ConfigTracker` read or move an existing `<world>/serverconfig/<name>.toml`? | 26.3 NeoForge | answered; not run |
| PF-243 | config.md | Forge and NeoForge: what does `defaultconfigs/<name>.toml` do, and does anything use it for a file the config system does not know? | Forge, NeoForge | answered; other mods' use not searched |
| PF-244 | config.md | Forge and NeoForge 1.21.1: where does a mod's client reload listener run relative to the model manager? | Forge, NeoForge | answered; not run |
| PF-245 | config.md | night-config `TomlParser` and `TomlWriter`, versions 3.6.4 to 3.9.0: methods, comments, order, lists, strings, duplicate and dotted keys, and differences in written text | Forge, NeoForge | answered; run outside the game |
| PF-246 | rendering.md | What light value does a block-entity renderer receive: the block's own position or a neighbour's? | all | answered; not run |
| PF-247 | rendering.md | From 1.21.11, does `ItemStackRenderState.visitExtents` include special-model geometry, or only baked quads? | 1.21.8 and later | answered; not run |
| PF-248 | rendering.md | Do quads with an animated sprite show the animation when drawn as custom geometry from an atlas? | all | answered; not run |
| PF-249 | rendering.md | Does `solidMovingBlock` (1.21.11 to 26.3) cull back faces and shade by normal? | 1.21.11-26.3 | answered; not run |
| PF-250 | rendering.md | Forge 1.21.1 to 1.21.11: is a block entity whose collision shape is smaller than what it draws culled by the default render box? | Forge 1.21.1-1.21.11 | answered; not run |
| PF-251 | rendering.md | K3 (1.21.11 to 26.3): when is a `submitCustomGeometry` callback run, and are its pose and light still valid? | 1.21.11-26.3 | answered; not run |
| PF-252 | rendering.md | Which vanilla items draw something other than item quads? | all | answered; listed from model files |
| PF-253 | rendering.md | 26.3: what does `ItemStackRenderState.submit` do per call for a plain item model? | 26.3 | answered; not run |
| PF-254 | rendering.md | Is an atlas sprite replaced by a new object on every resource reload? | all | answered; not run |
| PF-255 | rendering.md | 1.20.1 to 1.21.8: if an item's draw throws after writing some vertices, what is left in the buffer, and does a later write or the end of the batch throw? | 1.20.1-1.21.8 | answered; not run |
| PF-256 | rendering.md | 1.21.11 to 26.3: which code that other mods supply runs later, during feature drawing, and not inside `submit`? | 1.21.11-26.3 | answered; Forge and NeoForge extensions not searched |
| PF-257 | rendering.md | Which render type does vanilla give a plain item's quads, are those batches sorted, and does the shader light by the normal? | all | answered; not run |
| PF-258 | rendering.md | 1.20.1 Fabric and Forge: does recording what `ItemRenderer.render` writes into a buffer source capture loader-added geometry with its render type and tint? | 1.20.1 Fabric, Forge | answered; Indigo only |
| PF-259 | rendering.md | After an atlas is uploaded, is a sprite's decoded image still held, and how is it read on each loader? | all | answered; not run |
| PF-260 | rendering.md | Forge 1.21.1 to 1.21.11: is `getRenderBoundingBox()` still `public AABB getRenderBoundingBox()` on the block entity? | Forge 1.21.1-1.21.11 | answered; not run |
| PF-261 | rendering.md | Is there a per-frame call before block-entity renderers run that a mod can use without a mixin? | all | answered; not run |
| PF-262 | protection.md | Forge 1.20.1 to 1.21.11: how does a mod build and post `BlockEvent.BreakEvent` itself? | Forge 1.20.1-1.21.11 | answered; not run |
| PF-263 | protection.md | NeoForge 1.21.1 to 26.3: how does a mod build and post the break event itself? | NeoForge 1.21.1-26.3 | answered; not run |
| PF-264 | protection.md | Fabric: how does a mod fire `PlayerBlockBreakEvents.AFTER` itself? | Fabric all | answered; not run |
| PF-265 | ticks.md | Forge and NeoForge: which level tick event is posted after `ServerLevel.tick`? | Forge, NeoForge | answered; not run |
| PF-266 | block-entities.md | Which game event does vanilla send when stored contents change with no state change, and which goes with removing a block? | all | answered; not run |
| PF-267 | block-entities.md | What does a structure placed with a `Mirror` do to `facing` and to block-entity data, and what does NeoForge 26.1.2 add? | all | answered; not run |
| PF-268 | storage.md | NeoForge 1.21.11 to 26.3: can code ask whether a transaction is open or closing on the current thread? | NeoForge 1.21.11-26.3 | answered; not run |
| PF-269 | storage.md | How does each loader register a block entity's item storage? | all | answered; not run |
| PF-270 | placement.md | Which call awards the `ITEM_USED` statistic for a placed item? | all | answered; not run |
| PF-271 | block-queries.md | Pathfinding: which level-aware hooks are there per loader? | all | answered; not run |
| PF-272 | block-queries.md | What is the signature of `canBeReplaced(BlockState, Fluid)`, and do the bucket and dispenser call it as PF-70 says? | all | answered; not run |
| PF-273 | block-queries.md | 26.3: which block tags replace `blocksMotion`, and does a mod's tag file add its block? | 26.3 | answered; not run |
| PF-274 | block-queries.md | What are the default sound type, `propagatesSkylightDown` and `getShadeBrightness` of a block, with `dynamicShape`? | all | answered; not run |
| PF-275 | storage.md | Forge: is `AttachCapabilitiesEvent` posted for a mod's own block entities on both sides, and does `setRemoved` invalidate what it attached? | Forge 1.20.1-1.21.11 | answered; not run |
| PF-276 | ticks.md | Is there an event when a server level is unloaded before the server stops? | all | answered; not run |
| PF-277 | block-entities.md | Are `Block.rotate(BlockState, Rotation)` and `Block.mirror(BlockState, Mirror)` the same overrides in every version? | all | answered; not run |
| PF-278 | block-queries.md | Pathfinding: what do slabs and stairs answer, and where is a node accepted next to a block with a tall collision shape? | all | answered; not run |
| PF-279 | block-queries.md | Pathfinding from 1.20.5: are path types kept between searches, and does `sendBlockUpdated` with the same state start a new path? | 1.21.1-26.3 | answered; not run |
| PF-280 | block-queries.md | Buckets and dispensers: where does refused fluid go, and what else calls `canBeReplaced(BlockState, Fluid)`? | all | answered; not run |
| PF-281 | protection.md | Players: do respawning and leaving the End make a new `ServerPlayer`, and what stays the same? | all | answered; not run |
| PF-282 | block-entities.md | Which vanilla containers drop their contents when `setBlock` puts another block in their place? | all | answered; not run |
| PF-283 | block-entities.md | What does `Level.getBlockState` do on the server thread for a chunk that is not loaded or not generated? | all | answered; not run |
| PF-284 | block-queries.md | Forge 1.20.1: why would a dispenser with lava eject the bucket at a Singles or Bar stack instead of destroying it? | Forge 1.20.1; compared all | open; owner tested 2026-12-18 |
| PF-285 | threads.md | On which threads are the shape methods of a `dynamicShape` block called? | all | answered; not run |
| PF-286 | client-names.md | Which client call shows text above the hotbar on the client itself? | all | answered; not run |
| PF-287 | rendering.md | Forge 1.20.1 to 1.21.11: is the block entity's render box the same in every version? | Forge 1.20.1-1.21.11 | answered; not run |
| PF-288 | storage.md | NeoForge 26.1.1, 26.1.2 and 26.2: is `Transaction.getLifecycle()` the same? | NeoForge 1.21.11-26.3 | answered; not run |
| PF-289 | registration.md | Which server-side loader names change by version? | all | answered; not run |
