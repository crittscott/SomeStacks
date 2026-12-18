# Batch 004: block-entity lifetime, ticks, saving and cached lookups (for ADR-2)

Asked by the coordinating session, 2026-12-16. ADR-2 decides how contents are held, how operations and transactions change them, and when a change is published (saved, sent, told to neighbours).

G1. Block entities entering and leaving a level. For every route (setBlock creating one, setBlock replacing or removing one, chunk load, chunk unload, client chunk load/unload, a block entity created on first access, commands, structures), which of `setLevel`, `clearRemoved`, `setRemoved`, and the loaders' `onLoad` / `onChunkUnloaded`, are called, in what order relative to the block's `onPlace`/`onRemove` (and the 1.21.8+ replacements) and to loading the saved data? Is there any route by which one enters or leaves a server level without `clearRemoved`/`setLevel` or `setRemoved`? Do these methods have the same signature everywhere?

G2. End-of-tick hooks. Fabric `ServerTickEvents` (end of level tick, end of server tick), Forge's and NeoForge's tick events: exactly where each fires relative to: scheduled block ticks, the chunk broadcast (PF-29), entity and block-entity ticks, autosave, chunk unloading, and the handling of player packets. Is a player's use-item-on packet handled between ticks, during one, or either? When in a tick does the level's game time advance?

G3. Saving. Where in the server tick do autosave and chunk unload saving run, and does anything save chunks between the end of the block-entity ticks and the end-of-tick hooks in G2? At server stop, what is the last hook before the levels are saved (PF-112)?

G4. `Level.blockEntityChanged(BlockPos)` (or its equivalent): what does it do, is it public and the same in every version, and can it reach mod code or other blocks?

G5. `IItemHandler.getStackInSlot`: what does the javadoc say about modifying the returned stack, and does any loader or vanilla-patch caller modify it? Likewise what does Fabric's `StorageView`/NeoForge's `getResource` return, and can a caller change the storage's contents through it?

G6. `Containers.dropItemStack` / `dropContents` and adding an `ItemEntity` directly: do they depend on the block-drops game rule or on loaders' snapshot restoring? Is spawning an item entity from inside the removal callbacks normal vanilla practice?

G7. Cached lookups. Forge `LazyOptional`, NeoForge `BlockCapabilityCache`/`invalidateCapabilities`, Fabric `BlockApiCache`: when does a cached item storage obtained from a block entity stop being used after that block entity is removed, or its chunk unloads? Could a caller still hold and call it afterwards?
