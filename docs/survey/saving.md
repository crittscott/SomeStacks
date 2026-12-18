# Saving: item data, data fixer, level storage, load and save errors

Format and rules: `INDEX.md`. Path abbreviations: `storage.md`. Everything here was read from source; nothing was run. DFU = Mojang's DataFixerUpper library. Data versions: 1.20.1 3465, 1.21.1 3955, 1.21.4 4189, 1.21.8 4440, 1.21.11 4671, 26.1 4786, 26.1.1 4788, 26.1.2 4790, 26.2 4903, 26.3 5023.

### PF-213 Which call saves and reads one `ItemStack`, and what happens to bad data?
- Fact, calls:
  - 1.20.1: `stack.save(CompoundTag)`, `ItemStack.of(CompoundTag)`; keys `id`, `Count` (a byte), `tag`.
  - 1.21.1, 1.21.4: `save(HolderLookup.Provider)` (throws for an empty stack), `saveOptional`, `ItemStack.parse(provider, tag)` (an `Optional`), `parseOptional(provider, CompoundTag)`; keys `id`, `count`, `components`.
  - 1.21.8 and later: these methods are gone. `ItemStack.CODEC` or `OPTIONAL_CODEC` with `ValueOutput.store(key, codec, value)` and `ValueInput.read(key, codec)`, or `CODEC.parse(registries.createSerializationContext(NbtOps.INSTANCE), tag)`. Same keys.
- Fact, unknown item id: 1.20.1 gives an empty stack with no log; saving that stack writes `minecraft:air`. 1.21.1 and later: an error without a partial result, so empty, and logged.
- Fact, unknown or unreadable component: the codec returns an error whose partial result is the item with its readable components. `parse` and `ValueInput.read` both return that partial result and log or report the error, so the item arrives without the component. Only `DataResult.isError()` on a direct `CODEC.parse` shows the difference to the caller. 1.20.1 keeps unknown keys inside `tag` unchanged.
- Fact, count on reading:
  - 1.20.1: `Count` is read as a byte. 0 or negative is an empty stack, 128 and more wraps around, and up to 127 is kept even above the item's maximum.
  - 1.21.1 to 26.1.2: a count that is missing, 0, negative or above 99 becomes 1, as a success, with no log.
  - 26.2, 26.3: a missing count is 1. One outside 1 to 99 is an error with a partial result of count 1, so `read` gives 1 and reports it.
  - 1.21.1 and later: a count above the item's maximum but not above 99 is kept. Only `STRICT_CODEC` or `validateStrict` refuses it.
- Fact, `Count` without `count` (1.20.1 form), 1.21.1 and later: the codec ignores the unknown keys `Count` and `tag`. Without the data fixer the result is one item with no data, and no error. With it: PF-215.
- Fact, count above 99 on writing: 1.21.1 and 1.21.4 `save` throws. 1.21.8 and later `ValueOutput.store` reports the error and writes the partial result if there is one.
- Checked: 1.20.1 vanilla `MC/world/item/ItemStack.java:83-91, 149-180, 281-293`; 1.21.1 vanilla same file `:98-124, 284-290, 390-408`; 1.21.4 `:108-131, 296-302, 426-443`; 26.2 `:111-128`; `MC/core/component/DataComponentPatch.java`, `MC/world/level/storage/TagValueInput.java`, `TagValueOutput.java` (1.21.8, 26.3); DFU 8.0.16 and 10.0.21 `MapCodec.orElse`, `DispatchedMapCodec`, `OptionalFieldCodec`
- Versions: from 26.1 the item part also fails with "does not have components yet" before the components are bound.
- Asked by: batch-013 J1 and ADR-6 question 29; Cited by: none yet

### PF-214 Can unreadable raw data be kept exactly and written back?
- Fact: Yes, as a `CompoundTag`. Up to 1.21.4 the load method receives the tag itself; take a copy and put it back. From 1.21.8 `input.read(key, CompoundTag.CODEC)` and `output.store(key, CompoundTag.CODEC, tag)`, for a list `input.listOrEmpty(key, CompoundTag.CODEC)`. The codec passes the tag through as a copy, unchanged.
- Fact: an element that is not a compound makes this codec fail.
- Checked: 1.21.1 vanilla `MC/nbt/CompoundTag.java:23-32`; 1.21.8, 26.3 `:28-37`; 1.21.8 `MC/world/level/storage/TagValueInput.java`
- Versions: the codec is the same in 1.21.1, 1.21.8 and 26.3; not compared in the others.
- Asked by: batch-013 J1; Cited by: none yet

### PF-215 How is Minecraft's data fixer run on one saved item, and what does it convert?
- Fact, call, every version: `DataFixers.getDataFixer().update(References.ITEM_STACK, new Dynamic<>(NbtOps.INSTANCE, tag), oldVersion, currentVersion).getValue()`. `server.getFixerUpper()` is the same fixer. `DataFixTypes` has no entry for items. Current version: `SharedConstants.getCurrentVersion().getDataVersion().getVersion()` to 1.21.4, `.dataVersion().version()` from 1.21.8.
- Fact, thread and cost: no thread rule was found; vanilla calls the fixer on background threads for chunks and on the server thread for saved data. The conversion for a type and pair of versions is built on first use and then kept. The cost was not measured.
- Fact, errors: logged; the result is the partial conversion, or else the input.
- Fact, items inside items: converted recursively at the places vanilla knows. 1.20.1 form: `tag.BlockEntityTag` of vanilla block entities, `tag.Items`, `tag.ChargedProjectiles`, `tag.EntityTag`. Later form: components `container`, `bundle_contents`, `charged_projectiles`, `block_entity_data` and a few more. Items under a mod's own key are not converted.
- Fact, modded ids: a modded item is converted like any other. Block-entity data of a modded id stays as it was.
- Fact, 1.20.1 to 1.21.1 (`ItemStackComponentizationFix`, schema 3818.5): `Count` becomes `count`, vanilla keys of `tag` become components, all other keys go to `minecraft:custom_data`. It applies to data labeled 3818 or lower. Not complete: a modded block item's `BlockEntityTag` without `id` becomes a `block_entity_data` without `id`, which the codec then refuses, so that component is lost on reading. A mod's own keys have to be read from `custom_data` by that mod.
- Fact, 1.20.1 form labeled 3819 or higher: not converted, then read as one item without data (PF-213).
- Fact, label equal to or higher than the current version: returned unchanged.
- Fact, data already in the new form but labeled old: the 3818.5 step skips it, because it has no numeric `Count`. Later steps still run on `components`. At least one does damage: `AttributeModifierIdFix` gives attribute modifiers without the old `uuid` and `name` the id `minecraft:unknown` and merges them.
- Checked: 1.21.1 vanilla `MC/util/datafix/DataFixers.java:1283-1284` (schema 3818.5), `MC/util/datafix/fixes/ItemStackComponentizationFix.java:85-220, 682-790`, `AttributeModifierIdFix.java`, `MC/util/datafix/schemas/V705.java`, `V1460.java`, `MC/util/datafix/DataFixTypes.java`; DFU 8.0.16, 10.0.21 `DataFixerUpper.update`
- Versions: the 3818.5 step is in every version from 1.21.1.
- Unsettled: the other component steps from 1.21.4 to 26.3 were not read one by one for data that is already current. Converting sample items in a test would settle that and the cost.
- Asked by: batch-013 J2 and ADR-6 question 29; Cited by: none yet

### PF-216 Does Minecraft's chunk upgrade change a mod's block-entity data, and when does a mod learn the old data version?
- Fact: No. The chunk schema tries each block entity against the ids it knows and keeps an unknown one whole. A mod's data, its nested items, any block state stored in it and any `DataVersion` key in it stay exactly as saved.
- Fact: the block states in the chunk's sections are converted for all blocks, modded ones too (PF-226).
- Fact: the upgrade runs in the background while the chunk is read. It then writes the current version into the chunk tag. No vanilla or loader call, and neither loader's `ChunkDataEvent.Load`, gives the version the chunk had. Only code injected at or before `upgradeChunkTag` sees it.
- Fact: once the chunk is saved again it carries the current version, whatever form the mod's data inside it has.
- Fact: an item in a player inventory, vanilla container or item entity goes through the item conversion of PF-215 instead.
- Checked: 1.20.1 vanilla `MC/world/level/chunk/storage/ChunkStorage.java:36-70`, `MC/server/level/ChunkMap.java:1001-1007`; 26.3 vanilla `MC/world/level/chunk/storage/SimpleRegionStorage.java`, `MC/server/level/ChunkMap.java:906-917`; `MC/util/datafix/schemas/V2842.java` (1.21.4, 1.21.8, 26.3); 1.20.1 Forge `FP/world/level/chunk/storage/ChunkSerializer.java:233, 258`
- Versions: `upgradeChunkTag` is in `SimpleRegionStorage` from 1.21.11.
- Unsettled: loading a 1.20.1 world with a mod's block in 1.21.1 would confirm it.
- Asked by: batch-013 J2 and ADR-6 question 30; Cited by: none yet

### PF-217 How is a mod's data stored for a level or world (`SavedData`), per version?
- Fact, calls, all through `level.getDataStorage()`:
  - 1.20.1: `computeIfAbsent(Function<CompoundTag, T> load, Supplier<T> create, String name)`; the object implements `save(CompoundTag)`.
  - 1.21.1, 1.21.4: `computeIfAbsent(SavedData.Factory<T>, String name)`; the factory holds constructor, reader `(tag, provider)` and `DataFixTypes`; `save(CompoundTag, HolderLookup.Provider)`.
  - 1.21.8 and later: `computeIfAbsent(SavedDataType<T>)` with name, constructor, codec and `DataFixTypes`; no `save` method. In 1.21.8 constructor and codec may depend on a `SavedData.Context`; from 1.21.11 they cannot. From 26.1 the class is `SavedDataStorage` and the name is an `Identifier`.
- Fact, no data fixer: from 1.21.1 a null `DataFixTypes` is accepted on Forge, NeoForge and Fabric API, each by its own patch. In vanilla code it throws inside the read, which counts as a failed read (PF-219). 1.20.1 always uses `DataFixTypes.SAVED_DATA`.
- Fact, file: gzip NBT with `data` and `DataVersion`. To 1.21.11 `<dimension folder>/data/<name>.dat`; the overworld's folder is the world folder, then `DIM-1`, `DIM1`, `dimensions/<namespace>/<path>`. From 26.1 `<world>/dimensions/<namespace>/<path>/data/<namespace>/<path>.dat`, the overworld too.
- Fact, scope: one storage per dimension. For the whole world vanilla uses the overworld's storage to 1.21.11. From 26.1 there is also `MinecraftServer.getDataStorage()`, at `<world>/data/<namespace>/<path>.dat`.
- Fact, upgrade to 26.1: the file move handles only vanilla's named files. A mod's old `data/<name>.dat` stays at the old place, and the new storage does not look there.
- Checked: 1.20.1 vanilla `MC/world/level/storage/DimensionDataStorage.java`, `MC/world/level/dimension/DimensionType.java:123`; the storage class in 1.21.1, 1.21.4, 1.21.8, 1.21.11, 26.1, 26.3; 26.3 `MC/world/level/dimension/DimensionType.java:113`, `MC/server/MinecraftServer.java:333`, `MC/util/filefix/fixes/DimensionStorageFileFix.java`; Forge 1.21.4, 1.21.11 `forge/patches/net/minecraft/world/level/storage/DimensionDataStorage.java.patch`; Fabric `fabric-object-builder-api-v1` storage mixins
- Asked by: batch-013 J3; Cited by: none yet

### PF-218 When are `SavedData` files written, on which thread, in which order to the chunks, and how safely?
- Fact, when and order: in every full save of a level, if the object is marked dirty, and before that level's chunks. Players are saved before both; the 26.x server storage after all levels. Single chunks are also saved between full saves and at unload (PF-136), so after a crash a chunk can be newer than the file, or the file newer than a chunk.
- Fact, thread: 1.20.1 and 1.21.1 encode and write on the server thread; NeoForge 1.21.1 writes on an I/O thread. From 1.21.4 encoding is on the server thread and writing on an I/O thread; a flushing save and closing the level wait for it.
- Fact, safety: vanilla, Fabric and Forge write straight into the file, so an interrupted write leaves a damaged file. NeoForge writes a temporary file and then replaces the old one, in all its versions.
- Fact, errors: a failed write is logged, and the object is no longer marked dirty, so it is not tried again until it changes. From 1.21.8 an encoding error in the codec is thrown out of the save call.
- Checked: 1.20.1 vanilla `MC/world/level/storage/DimensionDataStorage.java`, `MC/world/level/saveddata/SavedData.java`, `MC/server/level/ServerLevel.java` (`save`); 1.21.4, 1.21.8, 1.21.11, 26.3 the storage class; NeoForge `NP/world/level/saveddata/SavedData.java` 1.21.1, `NP/world/level/storage/DimensionDataStorage.java` 1.21.4:191, 1.21.8:215, 1.21.11:219, `SavedDataStorage.java` 26.1:234, 26.2 and 26.3:228
- Asked by: batch-013 J3; Cited by: none yet

### PF-219 What happens if a `SavedData` file cannot be read?
- Fact: the error is logged ("Error loading saved data: ..."). `get` returns null, `computeIfAbsent` returns a new, empty object. No copy of the old file is made.
  - 1.20.1, 1.21.1: the new object is not dirty. The old file stays until the mod marks the object dirty, and is overwritten at the next save after that.
  - 1.21.4 and later: the new object is marked dirty at once, so the next save overwrites the old file.
- Fact, codec errors, 1.21.8 and later: if the codec gives a partial result, that is used and the error is logged; otherwise as above.
- Checked: 1.20.1, 1.21.1, 1.21.4, 1.21.8, 26.3 vanilla, the storage class (`get`, `computeIfAbsent`, `set`, `readSavedData`)
- Asked by: batch-013 J3; Cited by: none yet

### PF-220 What becomes of the data if a block entity's load throws, or its type is unknown?
- Fact: `BlockEntity.loadStatic` logs it and returns null, in all versions. The chunk loads without that block entity; the block stays. The raw data is not kept in memory. The next access creates an empty block entity, and the next save of the chunk writes that, or nothing. Until then the data is still in the file on disk.
- Fact: from 1.21.8 an unreadable value inside the data does not throw. `ValueInput` reports it, the log shows a warning after the load, and the block entity stays with whatever its load method made of it.
- Fact: this covers chunk loading. `/data`, `/setblock`, `/clone` and structure placement call the load method on a block entity already in the level.
- Checked: 1.20.1 vanilla `MC/world/level/block/entity/BlockEntity.java:108-135`, `MC/world/level/chunk/storage/ChunkSerializer.java:384-408`; 1.21.8, 26.3 the same method
- Asked by: batch-013 J4; Cited by: none yet

### PF-221 What happens to the chunk if a block entity throws while it is saved?
- Fact, vanilla and Fabric, all versions: the exception ends the save of the whole chunk. It is caught in `ChunkMap.save` and logged ("Failed to save chunk"); from 1.21.1 a report file is written as well. The chunk was already marked as saved, so it is not tried again until something changes it. The file keeps the chunk's last good version, so every change in that chunk since then is lost if the chunk unloads first.
- Fact, Forge and NeoForge, all versions: `LevelChunk.getBlockEntityNbtForSaving` catches an `Exception` and logs "A BlockEntity type ... has thrown an exception trying to write state. It will not persist". The chunk is saved without that block entity, so its old data on disk is overwritten.
- Fact: from 1.21.8 an encoding error inside `ValueOutput.store` does not throw. It is reported, and that value is left out or written in part.
- Checked: 1.20.1 vanilla `MC/server/level/ChunkMap.java:740-766`; 1.21.1, 1.21.8, 26.3 the same method, `MC/server/MinecraftServer.java` (`reportChunkSaveFailure`, 2033, 2077, 2161); Forge `FP/world/level/chunk/LevelChunk.java` 1.20.1:407-425, 1.21.1:428, 1.21.11:470; NeoForge `NP/world/level/chunk/LevelChunk.java` 1.21.1:430, 1.21.8:469, 26.3:468-480
- Asked by: batch-013 J4 and ADR-6 question 31; Cited by: none yet

### PF-222 When does a block entity first know its server level, and may it use the level's storage then?
- Fact: in `setLevel` (PF-128). Whether the data is already there depends on the route:
  - Chunk read from disk: data first, with `level` null, then `setLevel`.
  - World generation, with or without a structure: the block entity has no server level until the chunk becomes a full chunk; structure data is loaded before that. Then `setLevel`, with the data present.
  - `/setblock`, `/fill`, `/clone`, a structure placed in a full chunk, or an item with block data: `setLevel` first, with empty contents; the data is loaded afterwards.
  - No later call tells the block entity that this data was loaded, other than the load method itself. `level` is then set, unlike in a chunk load.
- Fact: `ServerLevel.getDataStorage()` needs no chunk and waits for none. The first request for a name reads its file on the calling thread. `setLevel` for a full chunk is on the server thread, and nothing found in the source forbids reading or changing `SavedData` there.
- Fact: a change made there is written by the next full save. The chunk itself is saved only if it is marked unsaved (PF-27).
- Checked: 1.20.1 vanilla `MC/server/level/WorldGenRegion.java:234`, `MC/server/level/ServerChunkCache.java:58-89, 519-520`; 26.3 `MC/server/level/ServerChunkCache.java:65-101, 565-566`; the rest from PF-32 to PF-34, PF-128, PF-129
- Asked by: batch-013 J5; Cited by: none yet

### PF-223 Which vanilla routes read a living block entity's saved data, and which write into one?
- Fact, read, the block stays: chunk save; structure block save; `/clone`; `/data get`, `execute if data`, `execute store`, NBT text components; `execute if blocks`; block predicates with NBT (commands, adventure mode, loot); `/setblock` and `/fill` with NBT on the same block; placing an item with block data; F3+I; pick block with Ctrl; `getUpdateTag`, as far as it calls the save method.
  - F3+I: an operator's client asks the server, others read the client's copy.
  - Pick block: the client's copy in 1.20.1 and 1.21.1, the server's block entity from 1.21.4.
  - So a save method runs many times without the block being saved or removed, and on the client too.
- Fact, write into a living one:
  - `/data merge`, `modify` and `remove`: yes, the load method is called on the same living object with the complete data: its full save including `id` and position, with the change merged in. Then `setChanged()` and a block update. If nothing changed, it is not called.
  - `/setblock` and `/fill` with NBT where the block stays the same (PF-32, PF-34).
  - Item with block data: after placement the item's data is merged over the new block entity's save and loaded if different. From 1.21.8 the type must match. Types that only operators may give data need an operator.
  - A falling block that lands with block-entity data; update packets on the client (PF-30).
- Fact: `/clone` and structure placement load into a newly made block entity, not the old one (PF-33).
- Checked: 1.20.1 vanilla `MC/server/commands/data/BlockDataAccessor.java`, `MC/server/commands/CloneCommands.java:257`, `MC/world/level/levelgen/structure/templatesystem/StructureTemplate.java:97-100, 246-252`, `MC/world/item/BlockItem.java`, `MC/client/KeyboardHandler.java:263`, `MC/client/Minecraft.java:2282`; 1.21.1 `MC/client/Minecraft.java:2352`; 1.21.8 `MC/server/network/ServerGamePacketListenerImpl.java:684-687`
- Versions: every call in 1.20.1 to 1.21.4 was listed by name search; the list for 1.21.8 to 26.3 was read in part.
- Asked by: batch-013 J6; Cited by: none yet

### PF-224 Where is `<world>/serverconfig`, and which event comes first once the world's folder is known?
- Fact, folder:
  - Forge 1.20.1 to 1.21.11: `<world>/serverconfig` holds the world's server configs.
  - NeoForge 1.21.1 to 26.2: server configs are in `<instance>/config`; a file in `<world>/serverconfig` overrides the one there.
  - NeoForge 26.3: the same, but the folder is `<world>/syncedconfig` and the config type is `SYNCED`. The text file NeoForge puts there still names `serverconfig` in its example.
  - Fabric and vanilla: no such folder.
- Fact, first event with a server object, whose `getWorldPath` gives the folder:
  - Forge, NeoForge: `ServerAboutToStartEvent`, on both kinds of server, just before the levels are loaded and after the server configs are loaded.
  - Fabric: `ServerLifecycleEvents.SERVER_STARTING`, before `initServer`, so before the levels too, and on a dedicated server before its port is opened.
- Fact, earlier, Forge and NeoForge: `ModMismatchEvent` (mod bus) gives the world's folder before the server exists, but is meaningful only for changed or missing mods (PF-228).
- Checked: Forge 1.20.1, 1.21.1 to 1.21.11 and NeoForge 1.21.1, 26.3 `server/ServerLifecycleHooks.java` (the folder name in all NeoForge versions); Forge 1.20.1, 1.21.11 and NeoForge 26.3 patches of `DedicatedServer` and `IntegratedServer`; Fabric 1.20.1, 1.21.11, 26.3 `fabric-lifecycle-events-v1` `MinecraftServerMixin`
- Asked by: batch-013 J7; Cited by: none yet

### PF-225 How can a mod stop the server from starting, with a message?
- Fact: by throwing from the event in PF-224. No other way was found: Forge's `ServerAboutToStartEvent` is not cancelable, although the code around it looks at the result; NeoForge ignores the result.
- Fact, event buses: both log a listener's exception and throw it again; Forge's newer bus (1.21.11) does not catch it at all while posting. Fabric calls listeners directly.
- Fact, dedicated server: `runServer` catches the exception, logs "Encountered an unexpected exception" with the message and stack trace, writes a crash report and stops. No level was loaded, so no chunk was changed.
- Fact, single-player: the same report goes to the client, which then crashes: the whole game closes with that crash report. There is no return to the title screen.
- Checked: 1.20.1, 1.21.1 vanilla `MC/server/MinecraftServer.java` (`runServer`), `MC/client/server/IntegratedServer.java:150, 168`, `MC/client/Minecraft.java` (`doWorldLoad`, `delayCrashRaw`); 26.3 `MC/client/server/IntegratedServer.java:223`, `MC/util/thread/BlockableEventLoop.java:187-198`; event bus 1.20.1 Forge `forge-eventbus/net/minecraftforge/eventbus/EventBus.java:325-338`, 1.21.1 Forge `:365-378`, 1.21.1 NeoForge `neoforge-bus/net/neoforged/bus/EventBus.java:328-339`, 1.21.11 Forge `forge-eventbus/net/minecraftforge/eventbus/internal/EventBusImpl.java`
- Unsettled: the event buses of the other versions were not read. Throwing once in a test run on each loader would settle it and show the message.
- Asked by: batch-013 J7; Cited by: none yet

### PF-226 What does Minecraft do with a saved block state that lacks a property or has an unknown one, and what is the facing property's saved name?
- Fact, chunks, all versions: a missing property gets the value of the block's default state. A value that is not allowed gets the default too. An unknown property is ignored. None of these is logged. The next save of the chunk writes the state as read.
- Fact, unknown block id: air, with "Recoverable errors when loading section" in the log. The next save of the chunk writes air.
- Fact, structures and other users of `NbtUtils.readBlockState`: the same, but a value that is not allowed is logged, and an unknown block is not.
- Fact, `HORIZONTAL_FACING` is saved as `facing` in every version, with the values `north`, `south`, `west`, `east`.
- Fact, form: `{Name, Properties}` to 26.2. In 26.3 it is `{id, properties}`, and a block in its default state is saved as its plain id. Such an entry is read as whatever the default state is at that time, so a later change of the block's default state also changes the saved blocks. The data fixer (data version 5006) renames the keys in chunks and structures, for modded blocks too. It does not reach a block state inside a mod's block-entity data (PF-216).
- Checked: 1.20.1 vanilla `MC/world/level/block/state/StateDefinition.java:40, 70-75`, `StateHolder.java:170-181`, `MC/nbt/NbtUtils.java:227-275`, `MC/world/level/chunk/PalettedContainer.java:58`, `MC/util/ExtraCodecs.java:227-246`, `MC/world/level/chunk/storage/ChunkSerializer.java:108, 252`, `MC/world/level/block/state/properties/BlockStateProperties.java:52`; 26.3 `MC/world/level/block/state/BlockState.java:11-16`, `StateHolder.java:148-163`, `MC/util/datafix/fixes/BlockStateFieldNamesFix.java`, `MC/util/datafix/DataFixers.java:1621-1622`
- Versions: compared in 1.20.1, 1.21.1, 1.21.4, 1.21.8, 1.21.11, 26.1, 26.2 and 26.3.
- Asked by: ADR-6 questions 27 and 28; Cited by: none yet

### PF-227 What happens when a world is opened in an older Minecraft?
- Fact, client: the world list shows the version in red. Opening asks for confirmation; in 1.20.1 as a warning, from 1.21.1 on the screen that offers a backup. The player can go on.
- Fact, dedicated server: no warning and no refusal was found for a newer world. Only a world of another "series" is refused, with a log line.
- Fact, data: the data fixer does nothing to newer data. Chunks are read as they are. The older game drops what it does not know, as in PF-213 and PF-226, and saves the rest under its own version.
- Checked: 1.20.1 vanilla `MC/world/level/storage/LevelSummary.java`, `DataVersion.java:29`, `MC/server/Main.java:128-138`, `MC/client/gui/screens/worldselection/WorldSelectionList.java:398-495`; 1.21.1, 1.21.8, 26.3 `LevelSummary.java`, `WorldOpenFlows.java` (1.21.1:284-320), `MC/server/Main.java`
- Unsettled: the loaders' patches were not read in full for a check of their own. Opening a 1.21.4 world in 1.21.1 on each loader would settle it.
- Asked by: batch-013 J8; Cited by: none yet

### PF-228 What happens when a world was saved with a mod, block or item that is now missing or has another version?
- Fact, Forge, all versions: `level.dat` holds the mod list and the registry ids.
  - Changed or missing mods: `ModMismatchEvent`, then a warning in the log. It stops nothing.
  - Missing ids: `MissingMappingsEvent`, where a mod can remap an old id to a new one. What is not handled is logged and removed, and the world loads. The log says a backup will be made, but `injectSnapshot`, which writes that line, makes none. The action `FAIL` is noted and then not used.
- Fact, NeoForge, all versions: only the mod list and `ModMismatchEvent`, with a warning in the log. No ids are saved and there is no missing-mappings event. `DeferredRegister.addAlias(old, new)` makes an old id read as the new one.
- Fact, Fabric: 1.20.1 saves the ids in `<world>/data/fabricRegistry.dat` and logs a warning for each missing one. No such file was found in 1.21.1 to 26.2. 26.3 saves the ids in `<world>/data/fabric/registry_entries.dat`; the client lists the missing ones on a backup screen that can be confirmed, and no check was found on the dedicated server. `addAlias(old, new)` exists on registries in all versions.
- Fact, the content itself, everywhere: a missing block becomes air, a missing item is an empty stack (PF-213), a missing block-entity type drops its data (PF-220). Once the chunk is saved, that is permanent.
- Checked: 1.20.1 Forge `F/common/ForgeHooks.java:1262-1400`, `F/registries/GameData.java:580-725`, `F/registries/ForgeRegistry.java:451, 954-1000`; 1.21.11 Forge `F/common/ForgeHooks.java:833-937`; 1.21.1 NeoForge `N/common/CommonHooks.java:1160-1250`, `N/registries/DeferredRegister.java:303`; Fabric `fabric-registry-sync-v0`: 1.20.1 `LevelStorageSessionMixin`, `SimpleRegistryMixin:268-438`, 26.3 `RegistryCustomContentState`, `WorldOpenFlowsMixin`
- Versions: Forge and NeoForge code found in each of their versions by name; read in the versions above. Fabric 1.21.1 to 26.2 searched by name only.
- Asked by: batch-013 J8; Cited by: none yet

### PF-229 When one item inside a container component cannot be encoded, does encoding the outer item keep the other items?
- Fact: No. An item that cannot be encoded (for example a count outside 1 to 99, or an id with no registry key) gives an error without a partial result. In a list (`container`, `bundle_contents`) or a record, an error without a partial result ends the partial result of the whole: every later step of DFU's list and record builders keeps the error and has nothing to add to. So `ItemStack.CODEC.encodeStart` on the outer item returns an error with no partial result. The other items in the container are not in it.
- Fact: an element error that does carry a partial result is kept, and the other elements with it.
- Fact, 1.21.1, 1.21.4: `ItemStack.save` calls `getOrThrow`, so it throws.
- Fact, 1.21.8 and later: `ValueOutput.store(key, codec, value)` reports the error and writes nothing under that key, because there is no partial result. `ValueOutput.list(key, codec).add(element)` encodes each element on its own: a failing element is reported and left out, and the others are written.
- Checked: 1.21.1 vanilla `MC/world/item/component/ItemContainerContents.java:20-22, 143-146`, `BundleContents.java:22`, `MC/util/ExtraCodecs.java:335-344`; 26.3 `ItemContainerContents.java:28-30, 211-214`, `BundleContents.java:32`; 1.21.8 `MC/world/level/storage/TagValueOutput.java:36-48, 220-235`; DFU 10.0.21 `ListBuilder.java:55-77`, `RecordBuilder.java:146-155`, `DataResult.java:348-362`, `Applicative.java:74-77`; DFU 8.0.16 `ListBuilder$Builder.add` and `DataResult$Error.ap` (class files)
- Versions: from 26.1 the container and bundle hold `ItemStackTemplate`, built the same way.
- Unsettled: read, not run. Encoding a shulker box whose contents hold one item of count 100 would confirm it.
- Asked by: batch-014 Q1; Cited by: none yet

### PF-230 NeoForge 26.3: is an existing `<world>/serverconfig` folder read or moved now that the folder is `syncedconfig`?
- Fact: nothing in NeoForge's own source for 26.3 reads, moves or names `<world>/serverconfig`, apart from the example in the text file it writes into `syncedconfig`. Configs are loaded by `ConfigTracker.loadConfigs(ModConfig.Type.SYNCED, <instance>/config, <world>/syncedconfig)`.
- Checked: 26.3 NeoForge `N/server/ServerLifecycleHooks.java:60-110`; search of `neoforge/` for `serverconfig`
- Unsettled: `ConfigTracker` is in FancyModLoader, whose source for 26.3 is not among the sources. Reading it, or starting a 26.3 world that has a `serverconfig` folder, would settle whether it is read or moved there.
- Corrected 2026-12-17: settled by PF-242; FancyModLoader 12.0.12 neither reads nor moves `<world>/serverconfig`.
- Asked by: batch-014 Q2; Cited by: none yet

### PF-231 Does any world upgrade or vanilla action delete or move unknown folders in the world folder?
- Fact, upgrade to 26.1: the file fixes move only named vanilla files and folders (`region`, `entities`, `poi`, vanilla `data` files) and delete only named vanilla files. The folders `DIM-1`, `DIM1`, `DIM-1/data` and `DIM1/data` are deleted only if empty. An unknown folder such as `<world>/somestacks/` stays where it is, and so does an unknown file under `data/` or `DIM-1/`.
- Fact, other versions and actions: "Optimize world" replaces only region files it rewrote. The world list's delete removes the whole world. Nothing else found deletes or moves files in the world folder.
- Checked: 26.1 vanilla `MC/util/filefix/fixes/DimensionStorageFileFix.java`, `RemoveObsoleteFilesFileFix.java`, `MC/util/filefix/operations/DeleteFileOrEmptyDirectory.java`; 26.3 `MC/util/filefix/FileFixUtil.java:32-46`, `FileFixerUpper.java:141-224`, `MC/util/worldupdate/RegionStorageUpgrader.java:262`; 1.21.11 `MC/util/worldupdate/WorldUpgrader.java:335-348`, `MC/world/level/storage/LevelStorageSource.java:297, 508-547`; search for file deletion in `world/level/storage`, `util/worldupdate`, `util/filefix` in 1.20.1, 1.21.11, 26.3
- Unsettled: the loaders' code was not searched for this.
- Asked by: batch-014 Q3; Cited by: none yet

### PF-232 Which hook fires after the levels are saved in a full save (autosave, `/save-all`)?
- Fact, Fabric 1.21.1 and later: `ServerLifecycleEvents.AFTER_SAVE (server, flush, force)`, at the end of `MinecraftServer.saveAllChunks`, so after every level and `level.dat`. `BEFORE_SAVE` fires at its start. Autosave, `/save-all` and server stop all go through it. Fabric 1.20.1 has neither event.
- Fact, Forge (all versions) and NeoForge (all versions): `LevelEvent.Save` at the end of each `ServerLevel.save`, after that level's `SavedData` and chunks, and only if the level is not set to skip saving. It fires once per level, before the next level and before `level.dat`. No event after all levels was found.
- Fact: "saved" means handed over. Without flush (autosave), chunk writes, and from 1.21.4 `SavedData` writes, are still running on I/O threads when these hooks fire (PF-218).
- Checked: Fabric `fabric-lifecycle-events-v1` `MinecraftServerMixin.java` 1.21.1:102-110, 26.3:114-122; 1.20.1 Fabric search; 1.21.1 vanilla `MC/server/MinecraftServer.java:534-570`; 26.3 `MC/server/level/ServerLevel.java:878-906`, `MC/server/MinecraftServer.java:973-1007`, `MC/server/commands/SaveAllCommand.java:26`; Forge `forge/patches/net/minecraft/server/level/ServerLevel.java.patch` 1.20.1:108, 1.21.11:94; NeoForge same patch 1.21.1:128, 26.3:142
- Asked by: batch-014; Cited by: none yet
