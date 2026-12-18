# Block entities and world edits

Format and rules: `INDEX.md`. Paths are under `platform-<version>/`, shortened: `MC/` = `minecraft/net/minecraft/`; `F/` = `forge/net/minecraftforge/`; `FP/` = `forge/minecraft-patched/net/minecraft/`; `N/` = `neoforge/net/neoforged/neoforge/`; `NP/` = `neoforge/minecraft-patched/net/minecraft/`. "All versions" means every release version in `sources.md`, at the loader builds there; lower declared minimum builds are not checked.

### PF-20 What does `BlockEntity.setChanged()` do?
- Fact: If the block entity has a level, it does two things: marks its chunk as needing saving (if the chunk is loaded), and, if its state is not air, calls `level.updateNeighbourForOutputSignal` (PF-21). It does the second whether or not the block has a comparator output. It does not send anything to clients, touch light, or make ordinary neighbour updates. With no level it does nothing.
- Checked: 1.20.1 vanilla `MC/world/level/block/entity/BlockEntity.java:137-148`, `MC/world/level/Level.java:726-730`
- Versions: same in all versions and loaders. From 1.21.4 the chunk also tells a listener the first time it becomes unsaved.
- Asked by: batch-001 B10; Cited by: none yet

### PF-21 Which blocks does the comparator update from `setChanged()` reach?
- Fact:
  - Vanilla and Fabric: the four horizontal neighbours. A comparator there, or a comparator behind one redstone-conducting block, gets `neighborChanged`. Other blocks are not told.
  - Forge and NeoForge: every loaded neighbour, in all six directions, gets `onNeighborChange`, whatever block it is. Behind a redstone conductor, a block whose `getWeakChanges` is true (by default only comparators) is updated too. The default `onNeighborChange` does nothing. The comparator's passes the call to its `neighborChanged`, only on the server and only at the same height.
  - On a client `Level.neighborChanged` does nothing, so there is no comparator effect there.
  - The comparator does not change at once: if its output would differ it schedules a block tick 2 ticks later.
- Checked: 1.20.1 vanilla `MC/world/level/Level.java:320-324, 878-894`, `MC/world/level/block/ComparatorBlock.java:122-132`, `MC/world/level/block/DiodeBlock.java:72-84`
- Checked: 1.20.1 Forge `FP/world/level/Level.java:955-970`, `F/common/extensions/IForgeBlock.java:464, 487`; 1.21.8 NeoForge `NP/world/level/Level.java:1013-1028`; 1.21.1 NeoForge `N/common/extensions/IBlockExtension.java:503, 526`; the `ComparatorBlock` patch in 1.20.1 Forge, 1.21.1 and 26.3 NeoForge
- Versions: vanilla 1.21.4 and later pass no source position; otherwise the same. Forge 1.21.1 and later use another direction order and `onNeighborChange` for the second step too. NeoForge 1.21.8 and later skip comparators directly above or below in the second step.
- Asked by: batch-001 B10; Cited by: none yet

### PF-22 What does each `Level.setBlock` flag control?
- Fact: `setBlock` returns false if the position is outside the build height, the state is already there, or the block was replaced again during the change. Otherwise, after the chunk is changed (PF-23, PF-24):
  - 1 (neighbours): ordinary neighbour updates, and a comparator update if the new state has a comparator output. Server only.
  - 2 (clients): `sendBlockUpdated`, which on the server queues the block for the next broadcast (PF-29) if its chunk is at least block-ticking, and on the client redraws.
  - 4 (invisible): stops the client redraw. No effect on a server.
  - 8 (immediate): on the client, redraw on the main thread.
  - 16 (known shape): skips the shape updates of neighbours.
  - 32 (suppress drops): a block destroyed by a shape update drops nothing. `setBlock` passes shape updates on without flags 1 and 32.
  - 64 (moved by piston): passed as the "moved" argument to the removal and placement callbacks. From 1.21.8 it also lets `affectNeighborsAfterRemoval` run without flag 1.
  - 128 (from 1.21.4): skips shape updates of neighbouring redstone wire (`NeighborUpdater.java:38`).
  - 256 (from 1.21.8): skips `preRemoveSideEffects` (PF-24).
  - 512 (from 1.21.8): skips `onPlace`.
  - 816 (from 1.21.8) is 16 + 32 + 256 + 512, "skip all side effects".
- Checked: 1.20.1 vanilla `MC/world/level/block/Block.java:80-92, 173`, `MC/world/level/Level.java:209-260`, `MC/server/level/ServerLevel.java:984-1013`; 1.21.8 vanilla `MC/world/level/block/Block.java:86-102`, `MC/world/level/Level.java:220-271`
- Versions: compared in all versions; new flags as marked. `Block.UPDATE_NONE` is 4 up to 1.21.4 and 260 (4 + 256) from 1.21.8. `UPDATE_LIMIT`, also 512, is the unrelated recursion limit. Forge and NeoForge keep the same flag logic (PF-25).
- Asked by: batch-001 B11; Cited by: none yet

### PF-23 What does `setBlock` do whatever the flags, in 1.20.1 to 1.21.4?
- Fact: `LevelChunk.setBlockState` always writes the state, updates height maps, marks the chunk unsaved, and creates the block entity or gives the existing one the new state. It queues a light check if light blocking or emission differs, or if either state uses its shape for light.
  - On the server it always calls the old state's `onRemove` and then the new state's `onPlace`, even when only properties of the same block changed. No flag prevents either. At `onRemove` the new state is already in the chunk and the old block entity is still there.
  - The default `onRemove` removes the block entity if the block changed. Nothing else on the server removes it, so a block that overrides `onRemove` without calling super must do it itself.
  - If `onRemove` itself replaces the block, `onPlace` is skipped and `setBlock` returns false.
  - On a client neither callback runs; the block entity is removed if the block changed.
- Checked: 1.20.1 vanilla `MC/world/level/chunk/LevelChunk.java:236-301`, `MC/world/level/block/state/BlockBehaviour.java:168-172`, `MC/world/level/lighting/LightEngine.java:43-50`
- Versions: 1.21.1 (238-308) and 1.21.4 (260-332) same, except that they also remove and replace a block entity whose type does not fit the new state. Later versions: PF-24.
- Asked by: batch-001 B11; Cited by: none yet

### PF-24 What replaced `onRemove` in 1.21.8 and later, and what controls it?
- Fact: `Block.onRemove` is gone. Writing the state, light, height maps and marking unsaved are still unconditional. In this order:
  1. If the block (not just its properties) changed and the old state had a block entity: on the server, without flag 256, `blockEntity.preRemoveSideEffects(pos, oldState)`; then the block entity is removed, on both sides, whatever the flags. The default `preRemoveSideEffects` drops the contents if the block entity is a `Container`.
  2. If the block changed (or the new block is a rail), on the server, with flag 1 or 64: `oldState.affectNeighborsAfterRemoval(level, pos, moved)`. The block entity is already gone by then.
  3. On the server, without flag 512: the new state's `onPlace`. This runs also when only properties changed.
- Checked: 1.21.8 vanilla `MC/world/level/chunk/LevelChunk.java:263-346`, `MC/world/level/block/entity/BlockEntity.java:248-252`
- Versions: 1.21.11 to 26.3: step 1 is skipped when the new state says it keeps the old block entity (`shouldChangedStateKeepBlockEntity`). 26.2 and 26.3: the new block entity is set up only if the block is still there after `onPlace`. Otherwise the same (26.3: 267-350).
- Asked by: batch-001 B11; Cited by: none yet

### PF-25 Forge and NeoForge: what changes in `setBlock` while the level is capturing block snapshots?
- Fact: While `level.captureBlockSnapshots` is set, `setBlock` records a snapshot and skips `markAndNotifyBlock`, which holds the client, neighbour and shape steps. `LevelChunk.setBlockState` also skips `onPlace`. The removal callbacks are not skipped. The loaders set it around an item's `useOn` (never for bucket items), before firing the placement events. When not capturing, the flag behaviour is vanilla's, plus a call to the new state's `onBlockStateChange`.
- Checked: 1.20.1 Forge `FP/world/level/Level.java:231-300`, `FP/world/level/chunk/LevelChunk.java:257-322`, `F/common/ForgeHooks.java:584-617`; 1.21.1 NeoForge `NP/world/level/Level.java` from 272, `NP/world/level/chunk/LevelChunk.java:250-320`
- Versions: `Level` and `LevelChunk` same in all later Forge and NeoForge versions. The code that sets the flag is in all versions of both loaders. When it runs: PF-39. Replay of the skipped steps: PF-40. Cancel: PF-41. Corrected 2026-12-15: the bucket exception was given as Forge 1.20.1 only; it holds in every Forge and NeoForge version.
- Asked by: batch-001 B11; Cited by: none yet

### PF-26 Which methods save and load a block entity's data, per version?
- Fact:
  - 1.20.1: override `load(CompoundTag)` and `saveAdditional(CompoundTag)`. No registries are passed.
  - 1.21.1 and 1.21.4: override `loadAdditional(CompoundTag, HolderLookup.Provider)` and `saveAdditional(CompoundTag, HolderLookup.Provider)`. Data components exist: `saveWithoutMetadata` and `saveWithFullMetadata` add them and `loadWithComponents` reads them; `saveCustomOnly` and `loadCustomOnly` leave them out. `applyImplicitComponents` and `collectImplicitComponents` carry data from and to an item's components. `saveToItem` exists in 1.20.1 and 1.21.1 only.
  - 1.21.8 to 26.3: override `loadAdditional(ValueInput)` and `saveAdditional(ValueOutput)`. Registries come with those objects. `loadWithComponents` on data without a components entry resets the components to empty.
  - `getUpdateTag` returns a `CompoundTag` in every version; from 1.21.1 it takes a `HolderLookup.Provider`.
- Checked: 1.20.1 vanilla `MC/world/level/block/entity/BlockEntity.java:59-163`; 1.21.1 vanilla same file `:82-147, 217, 269-298`; 1.21.8 vanilla same file `:102-198, 226`
- Versions: 1.21.4 compared with 1.21.1, and 1.21.11 to 26.3 with 1.21.8; same apart from what is stated.
- Asked by: batch-001 B12; Cited by: none yet

### PF-27 When do a block entity's load and save run for chunks, and on which thread?
- Fact:
  - Load: when the chunk becomes a full chunk, on the server thread. `loadStatic` creates the block entity and loads its data before `setLevel`, so `level` is null during the load. An entry marked `keepPacked` is kept as raw data and loaded on first access. If loading throws, the error is logged and the block entity is dropped. More on load and save errors: PF-220, PF-221.
  - Save: only when the chunk is marked unsaved. Block entities are written to tags on the server thread, with position and type id. From 1.21.4 the tags are gathered on the server thread, and only the encoding of that copy happens in the background.
- Checked: 1.20.1 vanilla `MC/world/level/chunk/storage/ChunkSerializer.java:332, 384-408`, `MC/server/level/ChunkMap.java:740-766, 827-857`, `MC/world/level/chunk/LevelChunk.java:388-403, 528-550`, `MC/world/level/block/entity/BlockEntity.java:108-135`; 1.21.4 vanilla `MC/world/level/chunk/storage/SerializableChunkData.java:539-558`, `MC/server/level/ChunkMap.java:783-821`
- Versions: 1.21.1 as 1.20.1; 1.21.8 to 26.3 as 1.21.4.
- Asked by: batch-001 B12; Cited by: none yet

### PF-28 How does block-entity data reach the client?
- Fact: Two ways.
  - With the chunk packet: the block entity's `getUpdateTag` is included. By default that tag is empty, and then only the block entity's type and position are sent.
  - After a change: something must call `sendBlockUpdated` (`setBlock` with flag 2 does; `setChanged` does not). At the next broadcast the block state is sent, and, if the state has a block entity, its `getUpdatePacket()` if not null. The default is null, so nothing is sent. `ClientboundBlockEntityDataPacket.create(be)` builds its packet from `getUpdateTag`.
- Checked: 1.20.1 vanilla `MC/world/level/block/entity/BlockEntity.java:159-163`, `MC/network/protocol/game/ClientboundLevelChunkPacketData.java:144-149`, `MC/network/protocol/game/ClientboundBlockEntityDataPacket.java:22-28`, `MC/server/level/ServerChunkCache.java:447-454`, `MC/server/level/ChunkHolder.java:172-270`
- Versions: same in all versions. 26.3 also sends the block and its `getUpdatePacket()` directly for blocks just below a player who is standing on air (`MC/server/network/ServerGamePacketListenerImpl.java:1243-1267`).
- Asked by: batch-001 B12; Cited by: none yet

### PF-29 When in the tick are changed blocks broadcast?
- Fact: Once per level per tick, in the chunk source's tick. That is after scheduled block and fluid ticks, and before block events, entity ticks and block-entity ticks. A change made by a block-entity tick (a hopper, say) is sent in the next tick. The block entity's data is read at broadcast time, so several changes before one broadcast give one packet with the final data.
- Checked: 1.20.1 vanilla `MC/server/level/ServerLevel.java:340-397`, `MC/server/level/ServerChunkCache.java:406`, `MC/server/level/ChunkHolder.java:208-254`
- Versions: same order in all versions (26.3 `ServerLevel` 397-458).
- Asked by: batch-001 B12; Cited by: none yet

### PF-30 What does the client do with received block-entity data?
- Fact: On the client main thread it finds the block entity at the position and, only if it is of the type sent, loads the data into it: `load` in 1.20.1, `loadWithComponents` later. Data from a chunk packet is loaded the same way when the chunk arrives. Empty data in an update packet: up to 1.21.4 the load is skipped; from 1.21.8 the load runs with empty data.
- Checked: 1.20.1 vanilla `MC/client/multiplayer/ClientPacketListener.java:1265-1278`, `MC/world/level/chunk/LevelChunk.java:455-476`; 1.21.8 vanilla `MC/client/multiplayer/ClientPacketListener.java:1438-1461`
- Versions: 1.21.1 (1285) and 1.21.4 (1374) skip empty data; 1.21.11 to 26.3 as 1.21.8. Forge and NeoForge route the two cases through `onDataPacket` and `handleUpdateTag`, whose defaults do the load (`F/common/extensions/IForgeBlockEntity.java`, `N/common/extensions/IBlockEntityExtension.java`).
- Asked by: batch-001 B12; Cited by: none yet

### PF-31 What do the loaders store in a block entity's saved data?
- Fact: On Forge and NeoForge the base `load`/`loadAdditional` and `saveAdditional` also read and write loader data, so an override that does not call super loses it. Forge 1.20.1: `ForgeData` and `ForgeCaps`. Later Forge: `ForgeCaps`. NeoForge: `NeoForgeData` and `neoforge:attachments`. In vanilla the base methods store nothing. Fabric's data attachments are added by a mixin around the reading and writing methods, not in the base `saveAdditional`.
- Checked: 1.20.1 Forge `FP/world/level/block/entity/BlockEntity.java:58-77`; 1.21.1 Forge same file `:79-102`; 1.21.1 NeoForge `NP/world/level/block/entity/BlockEntity.java:85-113`
- Versions: Forge 1.21.4 (81-100) and 1.21.11 (102, 117), and NeoForge 1.21.8 (104-127) and 26.3 (106-129), have the same entries. Fabric (`fabric-data-attachment-api-v1`, `BlockEntityMixin`): not yet compared across versions.
- Asked by: batch-001 B12; Cited by: none yet

### PF-32 How do `/setblock` and `/fill` treat the old contents, in 1.20.1 to 1.21.4?
- Fact: `Clearable` has one method to implement, `clearContent()`. Every `Container` is `Clearable`; campfires and lecterns are too. Before placing, the commands call `Clearable.tryClear` on the block entity there, which does nothing if it is not `Clearable`. Then they place with flag 2 and load any NBT given.
  - Not `Clearable`, block changes: the old block's `onRemove` runs with the contents still in the block entity, so whatever that block does on removal (dropping them, say) happens.
  - Not `Clearable`, same block: the block entity stays, with its contents.
  - `Clearable`, and placing fails because the state is already there: the contents have been cleared anyway, though `/setblock` reports failure.
  - `destroy` mode does not use `Clearable`: the block is first destroyed with its drops.
- Checked: 1.20.1 vanilla `MC/world/Clearable.java`, `MC/server/commands/SetBlockCommand.java:83-106`, `MC/server/commands/FillCommand.java:151-153`, `MC/commands/arguments/blocks/BlockInput.java:60-78`
- Versions: 1.21.1 and 1.21.4 same. Forge and NeoForge do not patch these. Later versions: PF-34.
- Asked by: batch-001 B13; Cited by: none yet

### PF-33 How do `/clone` and structure placement treat the old contents, in 1.20.1 to 1.21.4?
- Fact: Both call `Clearable.tryClear` and then first replace the block with a barrier, so an old block entity of the same block does not survive with its contents.
  - `/clone`: at each target, and at each source in `move` mode, after the source's data has been saved. The barrier is set with flag 2.
  - Structure placement: only where the template's block has NBT. The barrier is set with flag 20 (4 + 16). Where it has no NBT, the state is set directly, with no clearing.
  - Not `Clearable`: the old block's `onRemove` runs with the contents still in the block entity, as in PF-32. In `move` mode the contents are by then also saved for the copy, so a block that drops them on removal duplicates them.
  - Afterwards the saved data is loaded into the new block entity and `setChanged()` is called.
- Checked: 1.20.1 vanilla `MC/server/commands/CloneCommands.java:236-329`, `MC/world/level/levelgen/structure/templatesystem/StructureTemplate.java:222-335`
- Versions: 1.21.1 and 1.21.4 same. The loaders patch `StructureTemplate` but not this part.
- Corrected 2026-12-16: the open point on world generation is settled. Placement during world generation writes through a `WorldGenRegion`, where `onRemove` and `onPlace` do not run (PF-130).
- Asked by: batch-001 B13; Cited by: none yet

### PF-34 How do commands and structures treat the old contents, in 1.21.8 and later?
- Fact: None of them uses `Clearable` any more (`tryClear` is gone; only the interface remains). Most of their edits carry flag 256, which skips `preRemoveSideEffects`, so the contents do not drop there, whether or not the block entity is `Clearable`.
  - `/setblock` and `/fill`: flags 2 + 256, or 2 + 816 in `strict` mode. If the block changes, the old block entity and its contents are discarded. If it is the same block, the block entity stays with its contents, and any NBT given is loaded into it. Unless `strict`, the old state's `affectNeighborsAfterRemoval` is called afterwards if the block changed, when the block entity is gone. `destroy` mode still destroys with drops.
  - `/clone`: barriers are set with flags 2 + 816 at targets and, in `move` mode, at sources. The old block entities are discarded.
  - Structures: where the template's block has NBT, a barrier with flag 820 (4 + 816). Where it has none, the state is set with the caller's flags only (2 for structure blocks and `/place template`, plus 816 if `strict`), so without `strict` `preRemoveSideEffects` does run.
  - `/setblock` with NBT on an unchanged state now succeeds if the NBT changed the saved data, and then calls `setChanged()` and sends the block.
- Checked: 1.21.8 vanilla `MC/server/commands/SetBlockCommand.java:99-130`, `MC/server/commands/FillCommand.java:168-226`, `MC/server/commands/CloneCommands.java:240-343`, `MC/commands/arguments/blocks/BlockInput.java:67-102`, `MC/server/level/ServerLevel.java:791-803`, `MC/world/level/levelgen/structure/templatesystem/StructureTemplate.java:246-398`
- Versions: same in 1.21.11 to 26.3 (line numbers move). NeoForge 26.1.2 and later also adjust a template block entity's data for rotation (PF-267).
- Corrected 2026-12-16: the open point on world generation is settled. `preRemoveSideEffects` and `affectNeighborsAfterRemoval` do not run there (PF-130).
- Asked by: batch-001 B13; Cited by: none yet

### PF-128 In vanilla, which of `setLevel`, `clearRemoved` and `setRemoved` run on each route into and out of a level, and in what order?
- Fact: The signatures are the same in all ten versions and all loaders: `public void setLevel(Level)`, `public void clearRemoved()`, `public void setRemoved()`, `public boolean isRemoved()`. In vanilla each only sets or reads a field. `LevelChunk.setBlockEntity` is the one place that puts a block entity into a full chunk: it calls `setLevel`, then `clearRemoved`, then adds it to the chunk's map. If a different block entity was there, that one then gets `setRemoved`.
  - `setBlock` creating one, 1.20.1 to 1.21.4: old state's `onRemove` (by default this removes the old block entity, so `setRemoved`), new state's `onPlace`, then the new block entity is built and given `setLevel` and `clearRemoved`. From 1.21.8: old block entity's `preRemoveSideEffects`, its `setRemoved`, old state's `affectNeighborsAfterRemoval`, new state's `onPlace`, then the new block entity as before. If `onPlace` asks the level for the block entity, it is created there, inside `onPlace`. On Forge and NeoForge, while an item's placement is being captured, `onPlace` is put off until after all this (PF-25, PF-40).
  - `setBlock` keeping the block: the block entity gets `setBlockState` only. From 1.21.11 the same holds where the new state's `shouldChangedStateKeepBlockEntity` says to keep it.
  - First access (`getBlockEntity` finds none but the state needs one): the new one gets `setLevel`, then `clearRemoved`. If saved data is waiting for that position, it is loaded first, while `level` is null, and `setLevel` is then called twice.
  - Chunk load from disk: data loaded (`level` null), then `setLevel`, then `clearRemoved`. Only afterwards is the chunk marked loaded and its tickers registered. `onPlace` is not called.
  - Chunk fresh from world generation: the full chunk is built from the generated one, and each block entity gets `setLevel` and `clearRemoved` then. One recorded as data is created on first access or in `postProcessGeneration`.
  - Chunk unload: chunk marked not loaded, chunk saved, then `setRemoved` on every block entity, then the map is emptied. The save is before `setRemoved`. Neither `onRemove` nor `preRemoveSideEffects` runs. At server stop chunks go the same way (PF-137).
  - Commands, `/clone`, structures and item placement use `setBlock` as above, and load the given data into the block entity afterwards, when its level is already set.
  - Client: on a chunk packet, every old block entity in that chunk gets `setRemoved`, the sections are read, then each block entity is created by first access (`setLevel`, `clearRemoved`) and its data loaded after that. When the server drops a chunk: `setRemoved` on each.
- Checked: 1.20.1 vanilla `MC/world/level/block/entity/BlockEntity.java:48-50, 167-183`, `MC/world/level/chunk/LevelChunk.java:114-147, 236-301, 321-357, 374-384, 406-419, 455-476, 496-550, 580-595`, `MC/world/level/chunk/storage/ChunkSerializer.java:384-408`, `MC/server/level/ChunkMap.java:543-571, 741-771`, `MC/server/level/ServerLevel.java:911-914`, `MC/client/multiplayer/ClientLevel.java:305-309`; 1.21.8 vanilla `MC/world/level/chunk/LevelChunk.java:263-346`
- Versions: the routes are the same in all versions except where said. From 1.21.1 `setBlockEntity` refuses a block entity whose type does not fit the state, and gives an accepted one the current state. From 1.21.1 chunk load is in `MC/world/level/chunk/status/ChunkStatusTasks.java` (1.21.1 171-196, 26.3 173-201). Unload in `ChunkMap`: 1.21.1 526-553, 1.21.4 544-573, 26.3 507-535.
- Asked by: batch-004 G1; Cited by: none yet

### PF-129 When do the loaders' block-entity load and unload callbacks run?
- Fact: Forge and NeoForge have `void onLoad()` and `void onChunkUnloaded()` on every block entity, with the same signatures in all their versions. Fabric has neither; it has events.
  - Forge, block entity created by `setBlock` or first access in a loaded chunk: `onLoad` runs at once, right after `setLevel`, `clearRemoved` and the ticker. Data that a command, structure or item loads afterwards is not there yet.
  - Forge, chunk load: `onLoad` is put off to the start of the level's next block-entity tick. The data is loaded by then.
  - NeoForge: `onLoad` is always put off to the start of the next block-entity tick, after `setBlock` too.
  - A server level that has had no players and no forced chunks for 300 ticks does not tick block entities, so a put-off `onLoad` waits there.
  - If the block entity is removed before its put-off `onLoad`: Forge (all versions) and NeoForge 1.21.4 still call `onLoad`, after `setRemoved`. NeoForge 1.21.1 and 1.21.8 to 26.3 skip it.
  - Chunk unload, both loaders: `onChunkUnloaded` on every block entity of the chunk, then `setRemoved` on every one. Removing the block calls only `setRemoved`.
  - Forge `setRemoved` and `onChunkUnloaded` also invalidate the block entity's capabilities; Forge `clearRemoved` does not bring them back (PF-140). NeoForge `setRemoved` and `clearRemoved` both invalidate cached lookups at the position (PF-141). An override that does not call super loses this.
  - Fabric `ServerBlockEntityEvents.BLOCK_ENTITY_LOAD` fires inside `LevelChunk.setBlockEntity`, after `setLevel` and `clearRemoved`. `BLOCK_ENTITY_UNLOAD` fires just before `setRemoved` when the block is removed, just after it when another block entity takes the place, and, on chunk unload, before the chunk is saved.
- Checked: 1.20.1 Forge `FP/world/level/chunk/LevelChunk.java:369-379, 611-628`, `FP/world/level/Level.java:494-534`, `FP/world/level/block/entity/BlockEntity.java:187-203`, `F/common/extensions/IForgeBlockEntity.java:81-91`; 1.21.1 NeoForge `NP/world/level/chunk/LevelChunk.java:367-377, 629-646`, `NP/world/level/Level.java:511-548`, `NP/world/level/block/entity/BlockEntity.java:245-257`, `N/common/extensions/IBlockEntityExtension.java:61-70`; 1.21.4 NeoForge `NP/world/level/Level.java:512-545`; 1.20.1 Fabric `fabric-api/fabric-lifecycle-events-v1/net/fabricmc/fabric/mixin/event/lifecycle/server/WorldChunkMixin.java:62-99`, `fabric-api/fabric-lifecycle-events-v1/net/fabricmc/fabric/impl/event/lifecycle/LifecycleEventsImpl.java:37-43`, `fabric-api/fabric-lifecycle-events-v1/net/fabricmc/fabric/mixin/event/lifecycle/ThreadedAnvilChunkStorageMixin.java:44-51`
- Versions: compared in all later versions of each loader; the only change of order is the removed-block-entity check given above. Fabric's chunk mixin is `LevelChunkMixin` from 1.21.11 (26.3 50-90).
- Asked by: batch-004 G1; Cited by: none yet

### PF-130 By which routes does a block entity enter or leave a level without the usual calls, or out of order?
- Fact:
  - Entering a server level: no route was found without `setLevel` and `clearRemoved`.
  - World generation: `WorldGenRegion.setBlock` writes to a `ProtoChunk`. That runs no `onRemove`, `onPlace`, `preRemoveSideEffects` or `affectNeighborsAfterRemoval`, and adds or drops block entities with none of the three calls. They are not in a server level yet; they enter it when the full chunk is built (PF-128). A finished chunk seen by the region ignores the write.
  - Leaving a server level: no route was found without `setRemoved`, in running or at a stop that completes. While a chunk is not marked loaded, `removeBlockEntity` does nothing.
  - Coming back after `setRemoved`: changing a command block's mode replaces the block and then puts the old block entity back with `LevelChunk.setBlockEntity`. The old one gets `setRemoved`, then `setLevel` and `clearRemoved`; the new one gets `setRemoved`. On Forge and NeoForge this route calls no `onLoad` for the old one.
  - 1.20.1 to 1.21.4: a block that overrides `onRemove` without calling super keeps its old block entity in the map (PF-23). From 1.21.1 a block entity whose type does not fit the new state is then replaced.
  - `setRemoved` can run twice on one block entity: `PistonMovingBlockEntity` calls it again after it has been removed.
  - Client: when the view distance shrinks, chunks now out of range are dropped with no `setRemoved`.
- Checked: 1.20.1 vanilla `MC/server/level/WorldGenRegion.java:283-319`, `MC/world/level/chunk/ProtoChunk.java:110-169, 276-279`, `MC/world/level/chunk/ImposterProtoChunk.java:79-88, 194-195`, `MC/server/network/ServerGamePacketListenerImpl.java:545-566`, `MC/world/level/chunk/LevelChunk.java:359-361, 406-419`, `MC/client/multiplayer/ClientChunkCache.java:142-162`; 26.3 vanilla `MC/server/level/WorldGenRegion.java:322-361`
- Versions: `LevelChunk` and `ClientChunkCache` compared in all versions; the world-generation classes read in 1.20.1 and 26.3 only. Command-block route: 1.21.8 lines 612-614, 26.3 lines 642-644.
- Asked by: batch-004 G1; Cited by: none yet

### PF-131 What does `Level.blockEntityChanged(BlockPos)` do, and what can it reach?
- Fact: It is `public void blockEntityChanged(BlockPos)` in every version and loader. If the chunk at the position is loaded, it marks that chunk as needing saving. Otherwise it does nothing. It calls no block, block entity, neighbour or comparator, and posts no event; no loader patch or Fabric API mixin on it was found. From 1.21.4, the first time a chunk becomes unsaved, its listener (`ChunkMap`) puts the chunk on the list for early saving (PF-136). `BlockEntity.setChanged()` is this call followed by the comparator update (PF-20). Its only other vanilla caller is `BeaconMenu`.
- Checked: 1.20.1 vanilla `MC/world/level/Level.java:726-730`; 1.21.4 vanilla `MC/world/level/Level.java:787-791`, `MC/world/level/chunk/LevelChunk.java:167-173`, `MC/server/level/ChunkMap.java:217`
- Versions: 1.21.1 (824-828) as 1.20.1; 1.21.8 to 26.3 as 1.21.4 (26.3 871-875). Forge and NeoForge bodies same as vanilla.
- Asked by: batch-004 G4; Cited by: none yet

### PF-132 What do `Containers.dropItemStack`, `dropContents` and adding an `ItemEntity` depend on?
- Fact:
  - Neither `Containers` method checks the block-drops game rule, nor the loaders' `restoringBlockSnapshots` or `captureBlockSnapshots`. `addFreshEntity` does not check them either. `Block.popResource` and the block experience drop do (PF-55). So items dropped through `Containers` while a cancelled placement is being undone do spawn.
  - `dropItemStack` takes the items out of the stack it is given, in random pieces of 10 to 30, until that stack is empty. `dropContents` passes it whatever the container's `getItem` returns, so a container that returns its own stacks ends up with empty ones, with no `setChanged`.
  - Neither method checks for the client side.
  - On the server `addFreshEntity` returns false if the entity is marked removed or its id is already present. On Forge and NeoForge it first posts `EntityJoinLevelEvent`; if a mod cancels it, the entity is not added and `addFreshEntity` returns false. `dropItemStack` ignores the return value, so those items are lost.
  - Spawning items inside the removal callbacks is normal vanilla practice. 1.20.1 to 1.21.4: chests, barrels, hoppers, furnaces and others do it in `onRemove`. From 1.21.8: the default `BlockEntity.preRemoveSideEffects` drops the contents of any block entity that is a `Container`, and campfires, lecterns and jukeboxes have their own overrides.
- Checked: 1.20.1 vanilla `MC/world/Containers.java:12-46`, `MC/world/level/block/ChestBlock.java:231-242`, `MC/world/level/block/Block.java:355-361`; 1.20.1 Forge `FP/server/level/ServerLevel.java:911-921`, `FP/world/level/entity/PersistentEntitySectionManager.java:73-110`, `FP/world/level/block/Block.java:375-390`; 1.21.1 NeoForge `NP/world/level/entity/PersistentEntitySectionManager.java:73-110`; 1.21.8 vanilla `MC/world/level/block/entity/BlockEntity.java:248-252`
- Versions: both `Containers` methods same in all versions. 1.21.1 and 1.21.4 have a shared helper for `onRemove`, `dropContentsOnDestroy` (49-56), gone in 1.21.8. 1.21.11 Forge and 26.3 NeoForge post the join event in the same place; the versions between were only searched for the snapshot flags.
- Asked by: batch-004 G6; Cited by: none yet

### PF-143 What happens if a block entity looks up another position in its own chunk from `setLevel` or `clearRemoved` while the chunk is loading?
- Fact: `Level.getBlockEntity` and `getBlockState` both ask `ServerChunkCache.getChunk` for the full chunk. If its future is not finished, that call runs other chunk tasks on the server thread until it is. During a chunk load the two methods run inside the task that finishes that future.
  - Vanilla, Fabric and Forge, every version: the lookup waits for the task it was called from, so it never returns. A dedicated server's watchdog stops the server after `max-tick-time` (60 seconds by default); single-player hangs.
  - Forge has a field, `currentlyLoading`, meant to prevent this, but only `getChunkNow` reads it, and it is set only after the block entities have had `setLevel` and `clearRemoved`. So it does not help here.
  - NeoForge, every version, chunk read from disk: no wait. `currentlyLoading` is set before these methods run and `getChunk` reads it, so the lookup uses the chunk being loaded. `getBlockState` gives the right state. `getBlockEntity` gives a block entity already read. For one not yet read it creates an empty one, which gets `setLevel` and `clearRemoved`, then `setRemoved` when the saved one takes its place. A block entity enters the chunk's map only after its own `clearRemoved`, so two block entities that each look up the other there create new ones for each other without end (stack overflow).
  - NeoForge, chunk fresh from world generation: the methods run in the `LevelChunk` constructor, before `currentlyLoading` is set, so the lookup never returns, as in vanilla.
- Checked: 1.20.1 vanilla `MC/server/level/ChunkMap.java:741-771`, `MC/server/level/ServerChunkCache.java:129-170, 225-256`, `MC/world/level/Level.java:353-360, 564-572`, `MC/world/level/chunk/LevelChunk.java:114-149, 321-384`, `MC/world/level/chunk/storage/ChunkSerializer.java:384-412`, `MC/util/thread/BlockableEventLoop.java:125-137`, `MC/server/dedicated/DedicatedServerProperties.java:78`; 1.20.1 Forge `FP/server/level/ChunkMap.java:734-768`, `forge/patches/net/minecraft/server/level/ServerChunkCache.java.patch:3-11`; 1.21.1 vanilla `MC/world/level/chunk/status/ChunkStatusTasks.java:171-196`, `MC/server/level/GenerationChunkHolder.java:42-78`; 1.21.1 NeoForge `NP/world/level/chunk/status/ChunkStatusTasks.java:173-213`, `NP/server/level/ServerChunkCache.java:137-171`
- Versions: compared in all versions and loaders; same except for names and the place of the code. Last versions: 26.3 vanilla `ChunkStatusTasks` 173-201, `ServerChunkCache` 143-172, 227-251; 1.21.11 Forge `ChunkStatusTasks` 184-218; 26.3 NeoForge `ChunkStatusTasks` 173-214, `ServerChunkCache` 163-164. 26.1.1 and 26.1.2 vanilla files are identical to 26.1.
- Unsettled: read, not run. A test that makes the lookup in `setLevel` and reloads the chunk would confirm the hang on each loader.
- Asked by: batch-005 H1; Cited by: none yet

### PF-144 What happens if a block entity looks up another position in its own chunk from `setRemoved` while the chunk is unloading?
- Fact: The chunk is loaded again. By then it has been saved and taken off the lists of current and waiting-to-unload chunks. `getChunk` adds a ticket, makes a new chunk holder, and holds the server thread until the chunk has been read again. The lookup answers from that new `LevelChunk`: a new block entity built from the saved data, not the old neighbour.
  - The new chunk's block entities get `setLevel` and `clearRemoved` during this wait, so PF-143 applies to them.
  - The ticket lasts one tick. The new chunk then unloads, its block entities get `setRemoved`, and the same lookup loads it once more. As read, the chunk is never left unloaded, and at server stop the loop that waits until no chunks remain does not end.
  - The same holds for another chunk that is not loaded: the lookup loads it and waits.
  - Forge's and NeoForge's `onChunkUnloaded` runs at the same place, so a lookup from it does the same.
  - `setRemoved` from removing a block is different: the chunk is loaded and the lookup answers normally.
- Checked: 1.20.1 vanilla `MC/server/level/ChunkMap.java:409-441, 500-571`, `MC/server/level/ServerChunkCache.java:129-170, 225-256, 299-308`, `MC/server/level/ServerLevel.java:911-914`, `MC/world/level/chunk/LevelChunk.java:580-585`, `MC/server/level/TicketType.java:20`, `MC/server/MinecraftServer.java:588-597`
- Versions: compared in all versions; same. Unload code: 1.21.1 `ChunkMap` 486-553, 1.21.4 503-573, 1.21.8 498-568, 1.21.11 496-565, 26.1 and 26.2 467-536, 26.3 466-535. NeoForge's `currentlyLoading` is not set during an unload, so it changes nothing here.
- Unsettled: read, not run. The repeated reload and the stop that does not end would show in a test that makes the lookup in `setRemoved`.
- Asked by: batch-005 H1; Cited by: none yet

### PF-145 Which lookups on the server thread never load a chunk or wait for one?
- Fact: `level.getChunkSource().getChunkNow(int chunkX, int chunkZ)` returns the full `LevelChunk` if it is ready, otherwise null. It adds no ticket and does not wait. From a thread other than the server's it returns null. On the chunk it returns, `LevelChunk.getBlockState(BlockPos)` and `LevelChunk.getBlockEntity(BlockPos)` touch no other chunk. That `getBlockEntity` does not create a missing block entity, but if saved data is waiting for the position it builds one from it (`setLevel`, `clearRemoved`).
  - `Level.isLoaded(BlockPos)`, `hasChunkAt(BlockPos)` and `hasChunk(int, int)` do not load or wait either, but they test only whether the chunk's ticket level is high enough for a full chunk, not whether the chunk is ready. After true, `getBlockEntity` can still wait. `isLoaded` is false outside the build height; `hasChunkAt` ignores height and is marked deprecated.
  - `getChunk(x, z, ChunkStatus.FULL, false)` is not such a lookup: it adds no ticket, but it waits for a chunk that is on its way.

  | Moment | `getChunkNow` | `isLoaded`, `hasChunkAt` |
  | --- | --- | --- |
  | In `setLevel` or `clearRemoved`, chunk read from disk: vanilla, Fabric, Forge | null | true |
  | The same, NeoForge | the chunk being loaded; its block entities not yet read are absent | true |
  | The same, chunk fresh from world generation, every loader | null | true |
  | In `setRemoved`, chunk unloading, every loader | null | false |
  | Ticket level lowered, unload not yet done | null | false |

  - The signatures are the same in every version and loader: `ChunkSource getChunkSource()` on `Level`, `LevelChunk getChunkNow(int, int)` on `ChunkSource`, `boolean isLoaded(BlockPos)` on `Level`, `boolean hasChunkAt(BlockPos)` on `LevelReader`, `BlockEntity getBlockEntity(BlockPos)` on `LevelChunk`.
- Checked: 1.20.1 vanilla `MC/server/level/ServerChunkCache.java:172-207, 254-263, 299-308`, `MC/server/level/ChunkHolder.java:93-100`, `MC/world/level/chunk/ChunkSource.java:11-40`, `MC/world/level/Level.java:587-591`, `MC/world/level/LevelAccessor.java:80-85`, `MC/world/level/LevelReader.java:180-188`, `MC/world/level/chunk/LevelChunk.java:316-346`; 1.20.1 Forge `forge/patches/net/minecraft/server/level/ServerChunkCache.java.patch:3-11`; 1.21.1 NeoForge `NP/server/level/ServerChunkCache.java:175-208, 259-263`
- Versions: compared in all versions; same behaviour. `getChunkNow`: 1.21.1 168-197, 1.21.4 183-212, 1.21.8 189-218, 1.21.11 and 26.1 178-207, 26.2 178-206, 26.3 175-203. From 1.21.11 `isLoaded` is also false outside the horizontal world limits.
- Asked by: batch-005 H2; Cited by: none yet

### PF-146 What is the client equivalent, and what does it return while a chunk arrives or is dropped?
- Fact: The same call, `level.getChunkSource().getChunkNow(x, z)`, returns the client's chunk or null. No client lookup loads or waits. `Level.getBlockState` and `getBlockEntity` on an absent chunk answer from an empty chunk: void air and null.
  - `isLoaded` is correct on the client. `hasChunkAt` and `hasChunk` always return true there.
  - Chunk arriving for the first time: it is stored only after its block entities have been created and loaded, so in `setLevel` and `clearRemoved` `getChunkNow` gives null and `isLoaded` is false.
  - Chunk sent again while the client still has it: the same `LevelChunk` is emptied and refilled, so `getChunkNow` gives it throughout. In `setLevel` a block entity not yet refilled is absent; `Level.getBlockEntity` creates it, with the same endless creation as in PF-143 if two look up each other. In `setRemoved`, a lookup of one that is already removed takes it out of the map while the map is being gone through. Vanilla and Fabric then answer null; on Forge and NeoForge `Level.getBlockEntity` at once creates a new one in its place. In 1.20.1 that map is a Java `HashMap`, which throws `ConcurrentModificationException` for this; from 1.21.1 it is a fastutil map.
  - Chunk dropped: it is taken out of storage first, then its block entities get `setRemoved`, so `getChunkNow` gives null.
- Checked: 1.20.1 vanilla `MC/client/multiplayer/ClientChunkCache.java:62-131` and its `Storage.replace` methods, `MC/client/multiplayer/ClientLevel.java:305-309, 321-323`, `MC/world/level/chunk/ChunkSource.java:11-31`, `MC/world/level/chunk/ChunkAccess.java:83`, `MC/world/level/chunk/LevelChunk.java:321-346, 455-476, 580-585`
- Versions: compared in all versions; same. From 1.21.4 the drop is in `Storage.drop`. 26.3: `ClientChunkCache` 59-78, 99-119, `ClientLevel` 498-516. Forge and NeoForge add only their chunk load and unload events here (patch read in 1.20.1 Forge and 26.3 NeoForge).
- Unsettled: the map behaviour is library behaviour, not in these sources; not run.
- Asked by: batch-005 H2; Cited by: none yet

### PF-147 A server `setBlock` with flags 2 + 16, placing a block with a block entity over air: which calls can reach other code before it returns?
- Fact: No neighbour is told: no `neighborChanged`, comparator update, `updateShape` or neighbour event, and no place event. No drops and no game event. In order, the calls that can leave the platform's own code are:
  1. The chunk is loaded if it is not (`getChunkAt`), with everything a chunk load calls.
  2. The new state's light values. If they differ from air's, the light values and cached shapes of the states directly above and below are read too, and further down the column until light is blocked. The light engine does its own work later (PF-109).
  3. The placed block's own `onPlace`, unless flag 512 is set (1.21.8 and later).
  4. The placed block's own `newBlockEntity`. On Forge the `BlockEntity` constructor posts `AttachCapabilitiesEvent`: other mods' code, before the block entity has a level.
  5. The block entity's own `setLevel` and `clearRemoved`. On NeoForge `clearRemoved` calls the capability invalidation listeners for the position: other mods' code, before the block entity is in the chunk's map (PF-141).
  6. Fabric: `ServerBlockEntityEvents.BLOCK_ENTITY_LOAD`: other mods' code. The block entity is in the map and has its level; its contents are still what the constructor made.
  7. The placed block's own `getListener` and `getTicker`. On Forge the block entity's own `onLoad` (on NeoForge at the next tick, PF-129).
  8. Flag 2, if the chunk is at least block-ticking: the block is queued for the broadcast, then the new state's `getCollisionShape` is read. If it is not empty, each mob whose current path passes near gets `recomputePath()`. If that mob last did so more than 20 ticks ago, it finds a new path at once, which asks other blocks their pathfinding questions (PF-71) and runs the mob's own navigation code, possibly another mod's.
  9. Point-of-interest registration, only if the new state is registered as one.
  10. Forge and NeoForge: the placed block's own `onBlockStateChange`.
  - Flag 512 removes step 3 only. Flag 256 changes nothing here, since air has no block entity to remove. Before 1.21.8 neither has any effect. Without flag 2, step 8 does not happen and clients are not told.
  - On Forge and NeoForge, while snapshots are being captured, steps 3 and 8 to 10 are put off (PF-25).
- Checked: 1.20.1 vanilla `MC/world/level/Level.java:214-260`, `MC/world/level/chunk/LevelChunk.java:236-301, 348-384`, `MC/server/level/ServerLevel.java:984-1013, 1300-1314`, `MC/world/level/lighting/LightEngine.java:43-72`, `MC/world/level/lighting/ChunkSkyLightSources.java:77-140`, `MC/world/entity/ai/navigation/PathNavigation.java:91-102, 450-460`; 26.3 vanilla `MC/world/level/Level.java:218-264`, `MC/world/level/chunk/LevelChunk.java:267-350`; 1.20.1 Forge `FP/world/level/Level.java:231-300`, `FP/world/level/chunk/LevelChunk.java:257-322, 369-406`, `FP/world/level/block/entity/BlockEntity.java:30-36`, `F/common/capabilities/CapabilityProvider.java:49-74`; 1.21.1 NeoForge `NP/world/level/Level.java:234-303`, `NP/world/level/chunk/LevelChunk.java:250-320, 367-422`, `NP/world/level/block/entity/BlockEntity.java:245-257`, `N/capabilities/CapabilityListenerHolder.java:57-83`; 1.20.1 Fabric `fabric-api/fabric-lifecycle-events-v1/net/fabricmc/fabric/mixin/event/lifecycle/server/WorldChunkMixin.java:62-71`
- Versions: compared in all versions and loaders; same list. Fabric API mixins on `Level`, `ServerLevel`, `LevelChunk`, `LevelChunkSection` and `BlockEntity` were listed in every version, and the load event is the only one found that calls other mods here. From 1.21.4 light values belong to the state alone (on NeoForge emission can still depend on position).
- Asked by: batch-005 H3; Cited by: none yet

### PF-148 Which public calls do afterwards what flag 1 and the absence of flag 16 would have done?
- Fact: `setBlock` itself makes these calls, in this order. All are public, with the same name and parameter types in every version and loader:
  1. Neighbour updates (flag 1): `level.updateNeighborsAt(BlockPos, Block)`. `setBlock` passes the old block, here air.
  2. Comparator update (flag 1, if `state.hasAnalogOutputSignal()`): `level.updateNeighbourForOutputSignal(BlockPos, Block)`, with the new block. Whom it reaches: PF-21.
  3. Shape updates (no flag 16): `state.updateNeighbourShapes(LevelAccessor, BlockPos, int flags)`, then `state.updateIndirectNeighbourShapes(LevelAccessor, BlockPos, int flags)`. `setBlock` passes its flags without 1 and 32, so 2 for a plain placement. It first calls the second method on the old state, which does nothing for air. Each also has a form with a fourth `int`, the recursion limit; the three-argument form uses 512.
  - From 1.21.8 flag 1 also calls the old state's `affectNeighborsAfterRemoval`, which does nothing for air.
  - Calling `setBlock` again with the same state does none of this: it returns false at once.
  - These calls update the neighbours, not the placed block's own shape. `setBlock` does not do that either.
  - Forge and NeoForge post `NeighborNotifyEvent` in call 1. Cancelling it stops the updates on Forge 1.21.1 and later; it has no effect on Forge 1.20.1 or on NeoForge. Forge 1.21.4 and later post it twice.
  - Calls 1 and 3 run before they return, unless the level is already inside a neighbour or shape update. Then they are put in that update's queue and run after the call returns. So do the single comparator updates of call 2; the `onNeighborChange` calls of call 2 on Forge and NeoForge are always direct.
  - Calls 1 and 3 load a neighbour's chunk if it is not loaded, as `setBlock` would. Call 2 skips it.
- Checked: 1.20.1 vanilla `MC/world/level/Level.java:214-260, 327-329, 878-894`, `MC/server/level/ServerLevel.java:1016-1018, 1448-1452`, `MC/world/level/block/state/BlockBehaviour.java:126, 746-765`, `MC/world/level/redstone/CollectingNeighborUpdater.java:28-150`, `MC/world/level/redstone/NeighborUpdater.java`; 1.20.1 Forge `FP/server/level/ServerLevel.java:1058-1061`; 1.21.11 Forge `FP/server/level/ServerLevel.java:1205-1216`; 1.21.1 NeoForge `NP/server/level/ServerLevel.java:1105-1108`
- Versions: compared in all versions. Up to 1.21.4 `setBlock` reaches call 1 through `blockUpdated(BlockPos, Block)`, which is gone from 1.21.8. From 1.21.4 there is also an `updateNeighborsAt` with an `Orientation`. The two-argument form is declared on `Level` up to 1.21.4 and on `LevelAccessor` from 1.21.8; a call on a `Level` is written the same. From 1.21.11 the `int` flags carry an annotation, which does not change the signature. 26.3 `Level` 218-264, 1010-1026, `BlockBehaviour` 730-748.
- Asked by: batch-005 H3; Cited by: none yet

### PF-266 Which game event does vanilla send when stored contents change with no state change, and which goes with removing a block?
- Fact:
  - Contents changed, state unchanged: `GameEvent.BLOCK_CHANGE`. The decorated pot sends `level.gameEvent(player, GameEvent.BLOCK_CHANGE, pos)` after inserting an item and calling `setChanged()`. The chiseled bookshelf sends `BLOCK_CHANGE` too, but each change there also changes the state (slot properties).
  - Removing: `Level.removeBlock` sends no game event; it only calls `setBlock` with the fluid's block and flags 3 (plus 64 if moved). `Level.destroyBlock` sends `GameEvent.BLOCK_DESTROY` with the breaking entity and the old state as context, and `Block.playerWillDestroy` sends `BLOCK_DESTROY` for a player's break.
  - Types: 1.20.1 `GameEvent` constants are `GameEvent`; from 1.21.1 they are `Holder.Reference<GameEvent>`. The call forms `gameEvent(Entity, event, BlockPos)` and `gameEvent(event, BlockPos, GameEvent.Context)` on `LevelAccessor` exist in all versions.
- Checked: 1.20.1 vanilla `MC/world/level/gameevent/GameEvent.java:24, 33`, `MC/world/level/Level.java:266-290`, `MC/world/level/block/Block.java:463-469`, `MC/world/level/block/ChiseledBookShelfBlock.java:135-148`, `MC/world/level/LevelAccessor.java:118-128`; 1.21.1 vanilla `MC/world/level/block/DecoratedPotBlock.java:115-122`, `GameEvent.java:28, 37`, `LevelAccessor.java:121-135`; 26.3 vanilla `DecoratedPotBlock.java:128, 143`, `Level.java:270-291`, `Block.java:515-521`
- Versions: compared by search in 1.21.1 and 26.3; the decorated pot has no inserting in 1.20.1.
- Asked by: batch-019 L5; Cited by: none yet

### PF-267 What does a structure placed with a `Mirror` do to `facing` and to block-entity data, and what does NeoForge 26.1.2 add?
- Fact:
  - Each block's state goes through `state.mirror(settings.getMirror()).rotate(settings.getRotation())`. For a `HorizontalDirectionalBlock`, `mirror` is `state.rotate(mirror.getRotation(facing))`: `LEFT_RIGHT` turns a north or south `facing` around (180 degrees), `FRONT_BACK` turns an east or west one around, and the other facings stay. The default `Block.mirror` returns the state unchanged; a block with its own facing property mirrors only if it overrides `mirror`.
  - The block entity's saved data is loaded unchanged (`blockEntity.load` in 1.20.1, `loadWithComponents` later); vanilla neither mirrors nor rotates it. Only the `LootTableSeed` is added for randomizable containers.
  - NeoForge 26.1.2 and later: after loading, `CommonHooks.applyStructureRotation(blockEntity, nbt, settings)` calls the new `IBlockEntityExtension.applyStructureRotation(Mirror mirror, Rotation rotation)` (default does nothing). The rotation passed is the placement rotation combined with a rotation stored under `neoforge:structure_rotation` in the template's data by `captureStructureRotation` (used by jigsaw pieces). Its comment says it may run on a world-generation worker thread with no level set, and may change only the block entity's own fields.
- Checked: 1.20.1 vanilla `MC/world/level/levelgen/structure/templatesystem/StructureTemplate.java:230-252`, `MC/world/level/block/HorizontalDirectionalBlock.java:21-23`, `MC/world/level/block/Mirror.java:44-58`, `MC/world/level/block/state/BlockBehaviour.java:252-254`; 26.1.2 NeoForge `NP/world/level/levelgen/structure/templatesystem/StructureTemplate.java:202-312`, `N/common/CommonHooks.java:1823-1850`, `N/common/extensions/IBlockEntityExtension.java:122-130`
- Versions: vanilla line 230 to 1.21.1, 276 in 1.21.11, 275 in 26.3; Forge and NeoForge before 26.1.2 add no such call. 26.2 and 26.3 NeoForge as 26.1.2.
- Asked by: batch-019 L9; Cited by: PF-34

### PF-277 Are `Block.rotate(BlockState, Rotation)` and `Block.mirror(BlockState, Mirror)` the same overrides in every version?
- Fact: The parameters and return type are the same in every version: `BlockState rotate(BlockState state, Rotation rotation)` and `BlockState mirror(BlockState state, Mirror mirror)`. The access is not: `public` in 1.20.1, `protected` from 1.21.1. An override must be at least as visible, so a `public` override compiles in every version; a `protected` one does not compile on 1.20.1. The defaults return the state unchanged. The state methods `BlockState.rotate(Rotation)` and `mirror(Mirror)` are public in every version. Forge and NeoForge add a level-aware `rotate(BlockState, LevelAccessor, BlockPos, Rotation)` whose default calls `state.rotate(direction)`; no caller of it was found in the loader or patched sources.
- Checked: 1.20.1 vanilla `BB:243-254, 614-623`; 1.21.1 vanilla `BB:270-279, 618-627`; 26.3 vanilla `BB:250-256, 595-601`; 1.21.1 NeoForge `N/common/extensions/IBlockExtension.java:478-480`; 1.20.1 Forge `F/common/extensions/IForgeBlock.java:442`
- Versions: compared in every version; `final` parameters from 26.1 do not change the signature.
- Asked by: batch-020 Q-6; Cited by: none yet

### PF-282 Which vanilla containers drop their contents when `setBlock` puts another block in their place?
- Fact:
  - 1.20.1 to 1.21.4 (in the old block's `onRemove`, which runs on every server `setBlock` that changes the block, whatever the flags, PF-23): chest and trapped chest, barrel, hopper, dispenser and dropper, every furnace, brewing stand, campfire; from 1.21.1 also crafter and decorated pot. Chiseled bookshelf drops its books, lectern its book, jukebox its record. Shulker boxes do not drop (their `onRemove` only updates comparators; the contents leave only in the dropped item when broken).
  - 1.21.8 and later (in `BlockEntity.preRemoveSideEffects`, skipped with flag 256 or when the new state keeps the block entity, PF-24): the default drops the contents of every block entity that is a `Container`, so all of the above, plus any later container (such as the shelf). Furnace and campfire add their own steps (experience, items). Lectern and jukebox override it to drop their book or record. `ShulkerBoxBlockEntity` overrides it with an empty method, so shulker boxes still do not drop.
- Checked: 1.20.1 vanilla `MC/world/level/block/ChestBlock.java:232-242`, `ShulkerBoxBlock.java:183-192`, `LecternBlock.java:199-211`, `JukeboxBlock.java:55-63`, `ChiseledBookShelfBlock.java:165-177`, and every `onRemove` override (search); 1.21.1 and 1.21.4 the same search; 1.21.8 vanilla `MC/world/level/block/entity/BlockEntity.java:248-252`, `ShulkerBoxBlockEntity.java:161-162`, `AbstractFurnaceBlockEntity.java:394-397`, `LecternBlockEntity.java:235-238`, `JukeboxBlockEntity.java:145-147`, and every `preRemoveSideEffects` override (search); 1.21.11 and 26.3 the same search
- Versions: as above; the list of overrides is the same in 1.21.8, 1.21.11 and 26.3 (`BlockEntity.java` 246, 235).
- Asked by: batch-021 question 5; Cited by: none yet

### PF-283 What does `Level.getBlockState` do on the server thread for a chunk that is not loaded or not generated?
- Fact: Outside the build height (from 1.21.11 also outside the horizontal world limits) it returns `VOID_AIR` without touching chunks. Otherwise it calls `getChunk(chunkX, chunkZ)`, that is `getChunk(x, z, FULL, true)`. On the server thread `ServerChunkCache.getChunk` adds a `TicketType.UNKNOWN` ticket (it lasts one tick), and the server thread waits (`managedBlock`, running other queued main-thread tasks meanwhile) until the chunk is loaded from disk or, if it was never generated, generated up to full status. It then returns the real block state. If the chunk still cannot be had, it throws `IllegalStateException("Chunk not there when requested")`. The chunk unloads again once the ticket expires and no other ticket holds it. From another thread the same call is sent to the server thread and that thread waits for it. PF-145 lists the lookups that do not load.
- Checked: 1.20.1 vanilla `MC/world/level/Level.java:193-202, 353-360`, `MC/server/level/ServerChunkCache.java:172-207, 230-245`, `MC/server/level/TicketType.java:20`; 26.3 vanilla `Level.java:177-179, 203-205, 355-362`, `ServerChunkCache.java:143-172, 228-245`, `TicketType.java:25`
- Versions: same in all versions.
- Asked by: batch-021 question 6; Cited by: none yet
