# Batch 001: the survey's first pass (step 0)

Asked by the coordinating session, 2026-12-15, for `principles.md` §8 step 0. The questions come from the facts the principles state and the step 0 topic list. Answer each as a survey entry (`INDEX.md` format) and reply with the entry ids. Facts only, no advice.

Versions and loaders, as each release ships them: 1.20.1 (Fabric, Forge), 1.21.1 (Fabric, Forge, NeoForge), 1.21.4, 1.21.8, 1.21.11, 26.1, 26.1.1, 26.1.2, 26.2, 26.3 (Fabric, NeoForge, and Forge where the version's checkout builds it). Each checkout's build files say which loader builds it compiles against.

## Part A. Sources first

A1. For each release version, which platform sources exist: in `../../SomeGooglyEyes/othersource/platform-<version>/`, and as source jars in the Gradle and Loom caches. Extract what exists into the version directory and write its `SOURCES.md` in the 1.20.1 style, naming the exact loader build each release compiles against (GV-7).
A2. Generate what is missing (decompiled Minecraft sources, loader sources, Fabric API modules, integrated mods) with the checkout's source-generation Gradle task, within the limits in the root `CLAUDE.md`, then extract it as in A1. List anything that cannot be produced that way, and why.
A3. Say which versions' sources use names other than Mojang's, so comparisons between them are not mechanical (GV-7).

Part B can start on 1.20.1 at once and extend to later versions as A1 lands. Where sources could not be produced, mark the entry "not yet compared".

## Part B. Questions

### Item storage and transactions
B1. Fabric Transfer API: what a transaction promises on commit and abort; when close and outer-close callbacks run; what may and may not happen while a transaction is open or closing (`openOuter`, nested opens, world edits).
B2. NeoForge 26.x `ResourceHandler` (and its transaction type): the same questions as B1.
B3. Forge and NeoForge `IItemHandler` (1.20.1 to 1.21.x): the simulate flag's contract; what callers do with the simulated and real results. In particular, the hopper path (`VanillaInventoryCodeHooks`) and `ItemHandlerHelper.insertItemStacked`: do they trust the simulation and discard the real result?
B4. Which vanilla and loader callers insert into or extract from a block's storage (hoppers, hopper minecarts, droppers, pipes via the loader API), and on which thread.

### Placement and protection
B5. Vanilla block placement from an item (`BlockItem.place` and its context): the checks made, and the events, advancement triggers, statistics and sounds fired, in order.
B6. Forge and NeoForge place events (`EntityPlaceEvent` and kin): when they fire relative to `setBlock`, what happens on cancel (snapshot capture and revert), and whether the tentative `setBlock` notifies neighbours or runs `onPlace`.
B7. Fabric: which events or callbacks claim mods use to refuse placement and block use (Fabric API events, and the integrated mods' own hooks: FTB Chunks, Open Parties and Claims, Common Protection API).
B8. Forge and NeoForge: which events the integrated claim mods use for the same refusals, and in what order listeners run (what source settles, what it cannot).
B9. Block breaking by a player and by explosions, pistons and fluids: the callbacks a block receives, and their order, per loader.

### Block entities, saving and sync
B10. `BlockEntity.setChanged()`: what it does (saving flag, comparator update via `updateNeighbourForOutputSignal`, anything else), per version.
B11. `Level.setBlock` flags: which flags notify neighbours, send to clients, run `onPlace`/`onRemove`, update shape and light.
B12. Block-entity saving and loading: the methods, when they run, and how saved data reaches the client (update packet, update tag), per version (1.20.5's data components and later registry-aware saving).
B13. How `Clearable` is used by commands and structures (`/setblock`, `/fill`, structure placement), and what happens to a block entity's contents that is not `Clearable`.

### Networking and registration
B14. Custom payloads: how a mod registers and sends one, per loader and version (1.20.1 channels, 1.20.5+ payload types).
B15. Registration of blocks, block-entity types, sounds, commands, key mappings and tags: the mechanism and timing per loader and version.
B16. Config sync on login: what each loader offers (for comparison only; PRD CF-1 to CF-8 rule out using the loaders' config systems).

### Rendering
B17. Item rendering through vanilla's item renderer for an item drawn in the world: entry points per version, and what changed across 1.21.4 (item models) and later.
B18. Block-entity renderers: registration, when they run, culling and view distance, per version.
B19. Withdrawn (principles owner decision 13: graphics mods are not studied).

### Threads
B20. Which threads call into a mod: server thread, client render thread, network threads (payload handlers, disconnect), chunk meshing and light threads. Which callbacks are off-thread per loader and version.
B21. Integrated server: what the client and server threads share in one JVM, and how a mod tells which side it is on.

### Vanilla queries on a block (AR-18)
B22. Every vanilla mechanic that queries a block's state or shape: collision, outline, occlusion, suffocation, fluids and waterlogging (`dynamicShape`, lava destroying blocks), pathfinding, support for blocks placed on or against it, redstone and comparators, pistons, explosions, light. For each, the method vanilla calls on the block.
