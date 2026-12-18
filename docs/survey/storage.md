# Storage: transactions, item handlers, and who calls them

Format and rules: `INDEX.md`. Paths are under `platform-<version>/`, shortened: `MC/` = `minecraft/net/minecraft/`; `FT/` = `fabric-api/fabric-transfer-api-v1/net/fabricmc/fabric/`; `F/` = `forge/net/minecraftforge/`; `FP/` = `forge/minecraft-patched/net/minecraft/`; `N/` = `neoforge/net/neoforged/neoforge/`; `NP/` = `neoforge/minecraft-patched/net/minecraft/`. "All versions" means every release version that loader has in `sources.md`, at the loader build there; lower declared minimum builds are not checked.

### PF-1 Fabric: what does a transaction promise on commit and on abort?
- Fact: The transaction itself restores nothing. It only tells each registered participant how it closed; undoing a change is the participant's work, normally through `SnapshotParticipant` (PF-4). `close()` without `commit()` aborts. Committing a nested transaction only hands its changes to the parent, which can still abort; only the outermost commit is final. If a callback throws during a commit, the commit stands and `commit()` throws afterwards.
- Checked: 1.20.1 Fabric `FT/api/transfer/v1/transaction/Transaction.java` (whole file)
- Checked: 1.20.1 Fabric `FT/impl/transfer/transaction/TransactionManagerImpl.java:125-194`
- Versions: code the same in all versions.
- Asked by: batch-001 B1; Cited by: none yet

### PF-2 Fabric: when do the close and outer-close callbacks run, and in what order?
- Fact: On every close (commit or abort), that transaction's close callbacks run, last registered first, each given the result. If it is the outermost transaction, the outer-close callbacks then run, last registered first, given the outermost result. Only after both does the thread stop having a transaction.
  - The outer-close list belongs to the thread, not to one transaction: a callback registered inside a nested transaction that later aborts still runs, with the outermost result.
  - An outer-close callback may be registered from a close callback. One registered while the outer-close callbacks are already running is accepted, never called, and then cleared.
  - An `Exception` from a callback does not stop the others; the first is rethrown wrapped in a `RuntimeException` at the end. An `Error` is not caught, and leaves the manager's state not reset.
- Checked: 1.20.1 Fabric `FT/impl/transfer/transaction/TransactionManagerImpl.java:125-177, 219-237`
- Versions: code the same in all versions.
- Asked by: batch-001 B1; Cited by: none yet

### PF-3 Fabric: what may and may not happen while a transaction is open or closing?
- Fact:
  - Open: `openOuter()` throws `IllegalStateException`. `openNested()` works on the current transaction only.
  - Closing (during close and outer-close callbacks): `openOuter()`, `openNested()` and `getCurrentUnsafe()` all throw. `Transaction.isOpen()` still returns true.
  - A transaction is bound to its thread; use from another thread throws.
  - World edits: no code forbids them at any point. The `Transaction` javadoc says outside effects such as `markDirty()` and neighbour updates should wait until the outermost transaction closes, and names the outer-close callback as the place. The code adds a limit the javadoc does not: anything reached from that callback that calls `openOuter()` throws, because the transaction still counts as open.
- Checked: 1.20.1 Fabric `FT/impl/transfer/transaction/TransactionManagerImpl.java:34-80, 119-123, 165-171`
- Checked: 1.20.1 Fabric `FT/api/transfer/v1/transaction/Transaction.java:61-65, 95-97`
- Versions: code the same in all versions.
- Asked by: batch-001 B1; Cited by: principles AR-3

### PF-4 Fabric: what does `SnapshotParticipant` do, and when is `onFinalCommit` called?
- Fact: `updateSnapshots(tx)` stores at most one snapshot per nesting depth and registers a close callback. On abort it calls `readSnapshot`. On a nested commit the snapshot moves to the parent if the parent has none; otherwise it is released. On the outermost commit it registers itself as an outer-close callback, from which `onFinalCommit()` is called once. `onFinalCommit()` is not called after an outermost abort. It runs inside the outer-close callback, so PF-3's limits apply to it. `createSnapshot()` must not return null.
- Checked: 1.20.1 Fabric `FT/api/transfer/v1/transaction/base/SnapshotParticipant.java:94-140`
- Versions: same in all versions.
- Asked by: batch-001 B1; Cited by: none yet

### PF-5 Fabric: how do `StorageUtil.move` and the simulate helpers call a storage?
- Fact: `simulateInsert` and `simulateExtract` make the real `insert` or `extract` call inside a nested transaction and abort it; a storage has no separate simulate path. `move` opens a transaction (nested if given one, otherwise outer). For each resource it simulates the extraction, then in a nested transaction really inserts that amount into the target and really extracts the amount accepted. It commits that step only if the amount extracted equals the amount accepted.
- Checked: 1.20.1 Fabric `FT/api/transfer/v1/storage/StorageUtil.java:84-151`
- Versions: same code in all versions (`move` is at 79-124 in 1.21.1 to 1.21.11, 81-126 in 26.x).
- Asked by: batch-001 B1; Cited by: none yet

### PF-6 NeoForge: which versions have `ResourceHandler` and transactions?
- Fact: They first appear in 1.21.11, not 26.x. From there the block item capability is `Capabilities.Item.BLOCK`, typed `ResourceHandler<ItemResource>`. In 1.21.1 to 1.21.8 it is `Capabilities.ItemHandler.BLOCK`, typed `IItemHandler`, and there is no transaction package. `IItemHandler` still exists in 1.21.11 to 26.2, deprecated for removal, with an adapter `IItemHandler.of(ResourceHandler)`. It is gone in 26.3.
- Checked: 1.21.11 NeoForge `N/capabilities/Capabilities.java:38`, `N/items/IItemHandler.java`; 1.21.8 NeoForge `N/capabilities/Capabilities.java:37`
- Versions: presence checked in 1.21.1 to 26.3.
- Asked by: batch-001 B2, B3; Cited by: none yet

### PF-7 NeoForge: what does a transaction promise, and when does `onRootCommit` run?
- Fact: `close()` without `commit()` aborts. A nested commit passes changes to the parent. The only way to take part is a `SnapshotJournal`; there is no public close callback.
  - On close, journals are told in the order they joined: abort reverts to the snapshot; a nested commit passes the snapshot up; a root commit queues the journal.
  - The thread then stops having a transaction, and only after that is each queued journal's `onRootCommit(originalState)` called, first queued first. It is not called after a root abort.
  - A journal already waiting in the queue is not queued again. It is recognised by its saved original state, so a journal whose snapshot is null is not recognised and can be queued twice.
  - An `Exception` does not stop the others; the first is rethrown wrapped at the end. An `Error` from `onRootCommit` is not caught and leaves the queue marked as being processed, so later root commits on that thread would not process it.
- Checked: 1.21.11 NeoForge `N/transfer/transaction/Transaction.java:146-159, 205-242`, `TransactionManager.java:108-136`, `SnapshotJournal.java:70-172`
- Versions: `Transaction` and `TransactionManager` the same in 26.1 to 26.3. `SnapshotJournal` differs in 26.1.2 and 26.3 (but not 26.2): it adds `isInTransaction()` and checks that the transaction is open before taking the snapshot; the callback behaviour is the same.
- Asked by: batch-001 B2; Cited by: principles AR-3

### PF-8 NeoForge: what may and may not happen while a transaction is open or closing?
- Fact:
  - Open: `openRoot()` throws `IllegalStateException`. `open(parent)` requires the parent to be the current, open transaction.
  - Closing (journals being reverted or passed up): opening any transaction throws.
  - During `onRootCommit`: no transaction is open, so new root transactions are allowed. Journals they commit go to the back of the same queue and are processed before the first root close returns. The lifecycle reads `ROOT_CLOSING`. This differs from Fabric (PF-3).
  - World edits: no code forbids them at any point. The `SnapshotJournal` javadoc names `onRootCommit` as the place for `setChanged()` and neighbour updates, and warns that by then the journal's object may have been removed from the level.
- Checked: 1.21.11 NeoForge `N/transfer/transaction/TransactionManager.java:36-56, 102-136`, `Transaction.java:73-135, 205-242`, `SnapshotJournal.java:70-99`
- Versions: same in 26.1 to 26.3.
- Asked by: batch-001 B2; Cited by: principles AR-3

### PF-9 NeoForge: what is the `ResourceHandler` insert and extract contract?
- Fact: Slots are numbered. `insert` and `extract` take a non-empty resource, a non-negative amount and a transaction, and return the amount moved, from 0 to the amount asked. There is no simulate flag; a caller simulates by not committing. `isValid` and the capacity are hints only: the javadoc says trying the insertion is the only way to know. `insert` without a slot number tries the slots in order by default. `ItemUtil.insertItemReturnRemaining(..., simulate, tx)` does the real insertion in its own transaction and commits unless simulating.
- Checked: 1.21.11 NeoForge `N/transfer/ResourceHandler.java` (whole file), `N/transfer/item/ItemUtil.java:44-91`
- Versions: same in 26.1 to 26.3.
- Asked by: batch-001 B2; Cited by: none yet

### PF-10 Forge and NeoForge: what does `IItemHandler`'s simulate flag promise?
- Fact: `insertItem(slot, stack, simulate)` returns the part not accepted and must not modify the stack passed in; `extractItem(slot, amount, simulate)` returns the part taken. With `simulate` true the action is only simulated. The javadoc does not state that a simulated result must equal the next real one. Callers nonetheless rely on that (PF-11, PF-12).
- Checked: 1.20.1 Forge `F/items/IItemHandler.java:47-107`; 1.21.1 NeoForge `N/items/IItemHandler.java`
- Versions: Forge the same in 1.21.1 to 1.21.11. NeoForge the same in 1.21.4 and 1.21.8; deprecated in 1.21.11 to 26.2; gone in 26.3.
- Asked by: batch-001 B3; Cited by: none yet

### PF-11 Does hopper and dropper insertion trust the simulation and discard the real result (Forge all versions, NeoForge 1.21.1)?
- Fact: Yes, when the target slot looks empty. Per slot, `insertStack` simulates; only if the simulated remainder is empty does it go on:
  - `getStackInSlot` is empty: it calls the real `insertItem`, ignores the return value, and treats the whole stack as inserted. Anything the real call refused is destroyed.
  - The slot holds a stack that can merge: it calls the real `insertItem` and uses the real remainder.
  - The slot holds anything else: it inserts nothing, whatever the simulation said.

  A hopper or dropper offers one item at a time, so one item is at stake per call. The hopper skips a handler whose slots all report a full stack (`getStackInSlot` and `getSlotLimit`).
- Checked: 1.20.1 Forge `F/items/VanillaInventoryCodeHooks.java:74-218`
- Versions: Forge 1.21.1 and 1.21.8 same; 1.21.4 and 1.21.11 are rearranged with the same behaviour (1.21.11 `insertStack` 129-159). NeoForge 1.21.1 same (`N/items/VanillaInventoryCodeHooks.java:152-187`). NeoForge 1.21.4 and later: PF-13.
- Asked by: batch-001 B3; Cited by: principles AR-2

### PF-12 What does hopper extraction do with the simulated and real results (Forge all versions, NeoForge 1.21.1 to 1.21.8)?
- Fact: For each handler slot it simulates extracting 1. If that gives an item and a hopper slot can take it, it makes the real extraction.
  - Hopper slot empty: it stores the real result (which may be empty) and reports success.
  - Hopper slot holds a matching stack: it adds 1 to that stack whatever the real call returned. If the real extraction gives nothing, an item is created.
- Checked: 1.20.1 Forge `F/items/VanillaInventoryCodeHooks.java:35-69`
- Versions: same behaviour in Forge 1.21.1 to 1.21.11 (1.21.11: 37-63) and NeoForge 1.21.1 (40-68), 1.21.4 and 1.21.8 (29-50). NeoForge 1.21.11 and later: PF-13.
- Asked by: batch-001 B3; Cited by: principles AR-2

### PF-13 How does NeoForge's hopper code treat a handler from 1.21.4 on?
- Fact:
  - 1.21.4 and 1.21.8, insertion: no simulation. It calls `ItemHandlerHelper.insertItem(handler, oneItem, false)` and trusts the real remainder. Extraction is still as in PF-12.
  - 1.21.11 to 26.3: insertion and extraction each run in one root transaction, committed only on success, and use the amounts the real calls return.
- Checked: 1.21.8 NeoForge `N/items/VanillaInventoryCodeHooks.java:29-77`; 1.21.11 NeoForge `N/transfer/item/VanillaInventoryCodeHooks.java:32-96`
- Versions: 1.21.4 same as 1.21.8. 26.1 to 26.3 same as 1.21.11 apart from how the random source is obtained.
- Asked by: batch-001 B3; Cited by: none yet

### PF-14 Do `ItemHandlerHelper.insertItem` and `insertItemStacked` discard the real result?
- Fact: No. Both pass the caller's `simulate` flag straight to the handler, make no simulation of their own, and carry each call's returned remainder to the next slot and to the caller. `insertItemStacked` offers a stackable stack first to slots holding a matching stack, then to empty ones, as reported by `getStackInSlot` at that moment. In a simulated run the slots do not change between calls, so for a handler whose slots share one limit the simulated total can exceed what a real run would take.
- Checked: 1.20.1 Forge `F/items/ItemHandlerHelper.java:22-37, 88-134`
- Versions: Forge 1.21.1 to 1.21.11 (21-33, 54-91): matching uses `canItemStacksStack` instead of `canItemStacksStackRelaxed`; otherwise the same. NeoForge 1.21.1 to 1.21.8 (19-31, 38-75) same behaviour. NeoForge 1.21.11 to 26.2: present, deprecated for removal. 26.3: gone.
- Asked by: batch-001 B3; Cited by: none yet

### PF-15 Which vanilla code moves items in and out of a block's storage, and on which thread?
- Fact: Vanilla itself knows only `Container`. All of these run on the server thread:
  - Hopper: from its block-entity tick (server side only), and also when an entity touches it (`HopperBlock.entityInside`). It pushes one item into the block it faces and pulls one from the block above.
  - Hopper minecart: from its entity tick. It pulls only, from the block above; it never pushes into a block.
  - Dropper: from a scheduled block tick, one item.
  - Crafter (from 1.21.1): from a scheduled block tick, the crafted stack.
  - Copper golem (from 1.21.11): from its AI, takes up to 16 items from one block and puts them in another. Sources are limited to copper chests, targets to chests and trapped chests.
  - Commands `/item` and `/loot` with a block target: need a `Container` block entity.

  A hopper finds its target as: the block if it is a `WorldlyContainerHolder`, else the block entity if it is a `Container`, else a container entity in that space.
- Checked: 1.20.1 vanilla `MC/world/level/block/entity/HopperBlockEntity.java:90-122, 327-360`, `MC/world/level/block/HopperBlock.java:108-110, 200-205`, `MC/world/entity/vehicle/MinecartHopper.java:87-107`, `MC/world/level/block/DropperBlock.java:36-63`, `MC/server/commands/ItemCommands.java:380`, `MC/server/commands/LootCommand.java:271`
- Checked: 1.21.1 vanilla `MC/world/level/block/CrafterBlock.java:87-89, 189-225`; 1.21.11 vanilla `MC/world/entity/ai/behavior/TransportItemsBetweenContainers.java:517-557, 625-631`, `MC/world/entity/animal/golem/CopperGolemAi.java:45-46`
- Versions: callers present and same in kind in later versions. From 1.21.1 a hopper under a full block no longer collects item entities, unless that block is in the `DOES_NOT_BLOCK_HOPPERS` tag. 1.21.11 moves the minecart class to `vehicle/minecart/`. The golem's block lists were read in 1.21.11 only.
- Asked by: batch-001 B4; Cited by: none yet

### PF-16 Fabric: which of those callers reach a `Storage`?
- Fact: Hopper push, hopper pull (so hopper minecarts too), dropper, and crafter (from 1.21.1). The copper golem and the commands do not.
  - A vanilla container, including a container entity, wins; only if there is none is `ItemStorage.SIDED` looked up. The side given is the target's side facing the mover (`facing.getOpposite()`); for a pull it is `DOWN`.
  - Hopper and dropper use `StorageUtil.move(..., 1, null)`. The crafter inserts its whole stack in an outer transaction, and what is left is dropped in the world. All open an outer transaction, so reaching them while a Fabric transaction is open or closing throws (PF-3).
  - A dropper facing a storage never ejects into the world, even if nothing was moved.
- Checked: 1.20.1 Fabric `FT/mixin/transfer/HopperBlockEntityMixin.java:45-100`, `DropperBlockMixin.java:39-76`; 1.21.1 Fabric `CrafterBlockMixin.java:45-75`
- Versions: same behaviour in all versions (26.x only renames `InventoryStorage` to `ContainerStorage`).
- Asked by: batch-001 B4; Cited by: none yet

### PF-17 Forge: which of those callers reach an `IItemHandler`, and in what order?
- Fact: The block's handler comes from its block entity's `ITEM_HANDLER` capability; a block without a block entity is never asked.
  - Hopper push: handler first. If there is no handler, or the handler took nothing, vanilla's `Container` path then runs as well.
  - Hopper and hopper-minecart pull: handler first. If a handler exists its answer is final: no `Container` path, and no picking up of item entities above. The side is `DOWN`.
  - Dropper: handler first; vanilla runs only if there is no handler.
  - Crafter: container first, then handler (real insertion, remainder dropped), but only in 1.21.4 and 1.21.11. In 1.21.1 and 1.21.8 the crafter is not patched and sees only `Container`.
- Checked: 1.20.1 Forge `FP/world/level/block/entity/HopperBlockEntity.java:138-141, 192-196`, `FP/world/level/block/DropperBlock.java:45`, `F/items/VanillaInventoryCodeHooks.java:74-138, 233-252`; 1.21.11 Forge `FP/world/level/block/CrafterBlock.java:186-233`
- Versions: same in 1.21.1 to 1.21.11 except the crafter, as stated.
- Asked by: batch-001 B4; Cited by: none yet

### PF-18 NeoForge: which of those callers reach the item capability, and in what order?
- Fact: Hopper, hopper minecart (pull), dropper and crafter, in every version. The lookup is by position, so a block without a block entity can answer. The copper golem is not patched.
  - 1.21.1: capability first (block, then entity), then vanilla's `Container`. For a hopper push, `Container` is tried also when the handler took nothing.
  - 1.21.4 to 26.3: the block's `Container` first, then the block capability, then entities. Exactly one is used. A block entity that is a `Container` is therefore never asked through its capability by these callers.
- Checked: 1.21.1 NeoForge `NP/world/level/block/entity/HopperBlockEntity.java:140-172, 221-232`, `N/items/VanillaInventoryCodeHooks.java:40-243`; 1.21.11 NeoForge `NP/world/level/block/entity/HopperBlockEntity.java:179-213, 262-293, 454-468`; 1.21.4 NeoForge `NP/world/level/block/DropperBlock.java:49-85`, `NP/world/level/block/CrafterBlock.java:187-229`
- Versions: 1.21.4, 1.21.8 and 26.1 to 26.3 have the 1.21.11 order.
- Asked by: batch-001 B4; Cited by: none yet

### PF-19 On which thread, and how, do other mods' pipes call a block's storage?
- Fact: The loader's public way in is its lookup (Fabric `ItemStorage.SIDED`, Forge and NeoForge capabilities), with the contracts in PF-3, PF-8, PF-9 and PF-10. Those contracts bind a transaction to one thread, but do not say which thread. `IItemHandler` says nothing about threads.
- Checked: the sources of PF-3, PF-8, PF-9 and PF-10
- Versions: as in those entries.
- Unsettled: what any particular pipe mod does (thread, whether it simulates first, whether it uses the real result). Reading that mod's source, or logging thread and flag in the storage's insert and extract in game, would settle it.
- Asked by: batch-001 B4; Cited by: none yet

### PF-138 May a caller modify the stack from `IItemHandler.getStackInSlot`, and does any loader code do so?
- Fact:
  - The javadoc forbids it: the returned stack "MUST NOT be modified", the method is not for changing contents, and an implementation able to detect a change should throw.
  - Forge, all versions: `RecipeWrapper.removeItem` does modify it, by calling `split` on it. This reaches only a handler that some code has put in a `RecipeWrapper`.
  - `SlotItemHandler.getItem` (both loaders) hands the returned stack to the vanilla menu code. `AbstractContainerMenu.moveItemStackTo` changes the count of the stack it gets from a slot and then calls the slot's `setChanged`. So a menu built on `SlotItemHandler` changes the returned stack directly.
  - Forge only, `SlotItemHandler.getMaxStackSize(stack)`: on an `IItemHandlerModifiable` it sets the slot to empty, simulates an insert, and sets the original stack object back.
  - The other loader callers only read it or pass it on: `ItemHandlerHelper`, the hopper and dropper hooks, the comparator helper, the game-test helper, the wrapper handlers. (`PlayerMainInvWrapper` sets the pick-up animation time on stacks in the player's own inventory.)
  - NeoForge's `RecipeWrapper` has no `removeItem`, and its `SlotItemHandler` has no set-and-restore.
- Checked: 1.20.1 Forge `F/items/IItemHandler.java:25-45`, `F/items/wrapper/RecipeWrapper.java:40-48`, `F/items/SlotItemHandler.java:36-97`, `F/items/ItemHandlerHelper.java:88-135, 192-217`, `F/items/VanillaInventoryCodeHooks.java:31-232`; 1.21.1 NeoForge `N/items/IItemHandler.java:21-40`, `N/items/SlotItemHandler.java:32-72`, `N/items/wrapper/RecipeWrapper.java:30-33`; 1.20.1 vanilla `MC/world/inventory/AbstractContainerMenu.java:625-690`
- Versions: Forge same in all versions. NeoForge javadoc text same to 26.2; the interface is deprecated for removal from 1.21.11 and absent in 26.3.
- Unsettled: what other mods do with the returned stack.
- Asked by: batch-004 G5; Cited by: none yet

### PF-139 What do Fabric's `StorageView.getResource` and NeoForge's `ResourceHandler.getResource` return, and can a caller change the contents through it?
- Fact:
  - Both return only what the item is. The amount is a separate call that returns a number, so no caller can change an amount through them.
  - Fabric `ItemVariant`: documented as immutable and without a count. `toStack` builds a new stack each time. From 1.21.1 it holds a `DataComponentPatch`. In 1.20.1 it holds NBT: the constructor copies the tag it is given, but `getNbt()` returns the variant's own tag, not a copy. Changing that tag would change the variant object wherever it is held. `copyNbt()` is documented for callers that need to change the tag.
  - NeoForge `ItemResource` (from 1.21.11): documented as immutable. It wraps a private stack of one. `toStack` returns a copy; `with` and `without` return new resources. `test(Predicate<ItemStack>)` passes the private stack itself to the predicate, so a predicate that changed it would change the resource object.
- Checked: 1.20.1 Fabric `FT/api/transfer/v1/storage/StorageView.java:40-56`, `FT/api/transfer/v1/storage/TransferVariant.java:82-99`, `FT/api/transfer/v1/item/ItemVariant.java:30-100`, `FT/impl/transfer/item/ItemVariantImpl.java:47-70`; 1.21.1 Fabric `FT/impl/transfer/item/ItemVariantImpl.java:49-72`; 1.21.11 NeoForge `N/transfer/ResourceHandler.java:42-66`, `N/transfer/item/ItemResource.java:126-262`
- Versions: Fabric `StorageView` same in all versions; `ItemVariant` is the same from 1.21.1 to 1.21.11, and in 26.3 `getComponents` is `getComponentsPatch` and `toStack` still builds a new stack. NeoForge `ItemResource` to 26.3 differs in how it is created and encoded.
- Asked by: batch-004 G5; Cited by: none yet

### PF-140 Forge: when does a cached `LazyOptional` storage stop being used?
- Fact:
  - When the provider calls `invalidate()` on it. From then on `isPresent` is false, the getters give nothing or the caller's fallback, and the listeners have been told, once.
  - Forge calls `invalidateCaps()` on the block entity from `setRemoved` and from `onChunkUnloaded`. The default `invalidateCaps()` invalidates the capabilities that mods attached to it, and makes the base `getCapability` return empty. It does not know a `LazyOptional` the block entity keeps in a field of its own. The patched vanilla containers invalidate theirs in an `invalidateCaps` override; without that, cached copies stay valid.
  - `clearRemoved` does not undo this. `reviveCaps()` exists, but Forge never calls it for block entities.
  - The handler object itself is not wrapped. A caller that has taken it out of the `LazyOptional` can still hold it and call it after removal or unload.
  - A `LazyOptional` made from another with `lazyMap` is not invalidated with it. If it was already resolved it keeps returning its object; if not, resolving it throws.
- Checked: 1.20.1 Forge `F/common/util/LazyOptional.java:92-114, 159-162, 269-304`, `F/common/capabilities/CapabilityProvider.java:160-184`, `FP/world/level/block/entity/BlockEntity.java:187-203`, `FP/world/level/block/entity/BaseContainerBlockEntity.java:100-115`
- Versions: same in all Forge versions (1.21.11 `BlockEntity` 239-255).
- Asked by: batch-004 G7; Cited by: none yet

### PF-141 NeoForge: when does a `BlockCapabilityCache` stop using a storage?
- Fact:
  - When `level.invalidateCapabilities` is called for its position or its chunk. The cache then drops the object at once, tells its listener, and asks the level again at the next `getCapability()`. If the position is not loaded at that time, `getCapability()` gives null.
  - NeoForge calls it from `BlockEntity.setRemoved`, from `BlockEntity.clearRemoved`, and for the whole chunk on `ChunkEvent.Load` and `ChunkEvent.Unload`. The call from `clearRemoved` comes before the new block entity is in the chunk's map; the cache's javadoc forbids querying from the listener.
  - Otherwise only patched cauldrons and composters call it. If a block entity would now give a different storage object, the mod must call `invalidateCapabilities` itself; until then the cache keeps the old one.
  - The storage is not wrapped. A caller that keeps the object itself, instead of asking the cache each time, can go on calling it after removal or unload.
- Checked: 1.21.1 NeoForge `N/capabilities/BlockCapabilityCache.java:15-154`, `N/capabilities/CapabilityListenerHolder.java:40-83`, `N/capabilities/CapabilityHooks.java:160-170`, `NP/world/level/block/entity/BlockEntity.java:245-257`, `N/common/extensions/IBlockEntityExtension.java:108-123`, `NP/server/level/ServerLevel.java:1750-1766`
- Versions: same in all NeoForge versions. The unload event is before the chunk's save in 1.21.1 and after it from 1.21.4 (PF-137).
- Asked by: batch-004 G7; Cited by: none yet

### PF-142 Fabric: when does a `BlockApiCache` stop using a storage?
- Fact:
  - The cache keeps the block entity and the provider, not the storage. Every `find` call asks the provider again, so it returns whatever the block entity gives at that moment.
  - The kept block entity is dropped on `BLOCK_ENTITY_LOAD` and `BLOCK_ENTITY_UNLOAD` at its position (PF-129): on creation, removal, replacement and chunk unload. The next `find` looks it up again. The provider is also looked up again whenever the block state differs.
  - On chunk unload this happens before the chunk's save and before `setRemoved`.
  - `find` does not check that the chunk is loaded. With no block entity kept, it asks the level for it.
  - The returned `Storage` is not wrapped. A caller that keeps it can go on calling it after removal or unload.
- Checked: 1.20.1 Fabric `fabric-api/fabric-api-lookup-api-v1/net/fabricmc/fabric/impl/lookup/block/BlockApiCacheImpl.java:30-138`, `fabric-api/fabric-api-lookup-api-v1/net/fabricmc/fabric/mixin/lookup/ServerWorldMixin.java:32-82`
- Versions: same in all versions (names change from 26.1).
- Asked by: batch-004 G7; Cited by: none yet

### PF-268 NeoForge 1.21.11 to 26.3: can code ask whether a transaction is open or closing on the current thread?
- Fact: Yes. `Transaction.getLifecycle()` (static) returns a `Transaction.Lifecycle` for the current thread: `NONE` (no transaction), `OPEN`, `CLOSING` (a transaction is calling its close callbacks), or `ROOT_CLOSING` (outer close callbacks running after the outermost transaction closed). `Transaction.getCurrentOpenedTransaction()` returns the innermost open transaction or null, and throws while one is closing. The transaction stack is per thread (`ThreadLocal`). This matches Fabric's `Transaction.getLifecycle()`; NeoForge has no `isOpen()` method.
- Checked: 1.21.11 NeoForge `N/transfer/transaction/Transaction.java:100-135, 247-263`, `N/transfer/transaction/TransactionManager.java:20-32`
- Versions: same in 26.1 and 26.3 (same lines).
- Asked by: batch-019 L6; Cited by: none yet

### PF-269 How does each loader register a block entity's item storage?
- Fact:
  - Forge 1.20.1 to 1.21.11: no registration call. The block entity overrides `public <T> LazyOptional<T> getCapability(Capability<T> cap, @Nullable Direction side)` and answers for `ForgeCapabilities.ITEM_HANDLER` (`Capability<IItemHandler>`), invalidating its `LazyOptional` when removed (`invalidateCaps`, which `BlockEntity.setRemoved` calls). `AttachCapabilitiesEvent<BlockEntity>` is the way to add one to a block entity of another mod.
  - NeoForge 1.21.1 to 26.3: in `RegisterCapabilitiesEvent` (mod bus), `event.registerBlockEntity(BlockCapability<T, C> capability, BlockEntityType<BE> type, ICapabilityProvider<? super BE, C, T> provider)`, where the provider is `T getCapability(BE object, C context)` and `C` is `@Nullable Direction`. The capability is `Capabilities.ItemHandler.BLOCK` (`IItemHandler`) to 1.21.8, and `Capabilities.Item.BLOCK` (`ResourceHandler<ItemResource>`) from 1.21.11.
  - Fabric, all versions: `ItemStorage.SIDED.registerForBlockEntity(BiFunction<? super T, @Nullable Direction, @Nullable Storage<ItemVariant>> provider, BlockEntityType<T> type)`, or `registerForBlockEntities(BlockEntityApiProvider, BlockEntityType<?>...)`. `SIDED` is a `BlockApiLookup<Storage<ItemVariant>, @Nullable Direction>`.
- Checked: 1.20.1 Forge `F/common/capabilities/ForgeCapabilities.java:23`, `F/common/capabilities/CapabilityProvider.java:180`; 1.21.1 NeoForge `N/capabilities/RegisterCapabilitiesEvent.java:59-62`, `N/capabilities/Capabilities.java:36-37`; 1.21.11 NeoForge `Capabilities.java:37-38`; 26.3 NeoForge `RegisterCapabilitiesEvent.java:59`, `N/capabilities/ICapabilityProvider.java:24`; 1.20.1 and 26.3 Fabric API `fabric-api/fabric-transfer-api-v1/.../ItemStorage.java:81` (26.3 :85), `fabric-api/fabric-api-lookup-api-v1/.../BlockApiLookup.java:218-219` (26.3 :220-221, 295)
- Versions: Forge 1.21.1 to 1.21.11 the same (`ForgeCapabilities.java:22-23`). NeoForge `registerBlockEntity` at line 58 in 1.21.4, 59 elsewhere.
- Asked by: batch-019 L7; Cited by: none yet

### PF-275 Forge: is `AttachCapabilitiesEvent` posted for a mod's own block entities on both sides, and does `setRemoved` invalidate what it attached?
- Fact:
  - Posted: yes, for every block entity, on both sides. The patched `BlockEntity` constructor calls `gatherCapabilities()`, which posts the event when the object is built, whatever the side or the level. 1.20.1 to 1.21.4: `AttachCapabilitiesEvent<BlockEntity>` on `MinecraftForge.EVENT_BUS`. 1.21.8 and 1.21.11: `AttachCapabilitiesEvent.BlockEntities` on its own `BUS`, fired only if that bus has listeners (in 1.21.11 the event class is no longer generic).
  - Invalidated: `setRemoved` (and `onChunkUnloaded`) call `invalidateCaps()`. That sets a flag so that the base `getCapability` returns empty, and runs the `Runnable`s registered with `event.addListener(...)` when the providers were attached. It does not itself invalidate a provider's `LazyOptional`; the listener must do that (for example `event.addListener(optional::invalidate)`). A block entity that overrides `getCapability` and answers before calling `super` is not stopped by the flag.
  - `clearRemoved` does not call `reviveCaps`, so after `setRemoved` then `clearRemoved` the base `getCapability` stays empty.
- Checked: 1.20.1 Forge `FP/world/level/block/entity/BlockEntity.java:20-36, 187-203`, `F/common/capabilities/CapabilityProvider.java:43-90, 160-184`, `F/event/ForgeEventFactory.java:608-624`, `F/event/AttachCapabilitiesEvent.java:74`, `F/common/capabilities/CapabilityDispatcher.java`; 1.21.11 Forge `F/common/capabilities/CapabilityProvider.java:62-80, 126-175, 225-230`, `F/common/capabilities/CapabilityDispatcher.java:113-115`, `F/event/AttachCapabilitiesEvent.java:60, 149`, `FP/world/level/block/entity/BlockEntity.java:42-57, 238-247`
- Versions: 1.21.1 and 1.21.4 as 1.20.1; 1.21.8 as 1.21.11 except that `BlockEntities` there extends `AttachCapabilitiesEvent<BlockEntity>`.
- Asked by: batch-020 Q-2; Cited by: none yet

### PF-288 NeoForge 26.1.1, 26.1.2 and 26.2: is `Transaction.getLifecycle()` the same?
- Fact: Yes. `transfer/transaction/Transaction.java` and `TransactionManager.java` are byte-for-byte the same files in 1.21.11, 26.1, 26.1.1, 26.1.2, 26.2 and 26.3, so PF-268 holds for every NeoForge version from 1.21.11.
- Checked: checksums of `N/transfer/transaction/Transaction.java` and `N/transfer/transaction/TransactionManager.java` in those six versions; `getLifecycle` at line 102, `Lifecycle` at 247 in each
- Versions: as above.
- Asked by: batch-023 question 4; Cited by: none yet
