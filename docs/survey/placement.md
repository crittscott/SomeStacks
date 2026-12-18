# Placement

Format and rules: `INDEX.md`. Paths are under `platform-<version>/`, shortened: `MC/` = `minecraft/net/minecraft/`; `F/` = `forge/net/minecraftforge/`; `FP/` = `forge/minecraft-patched/net/minecraft/`; `N/` = `neoforge/net/neoforged/neoforge/`; `NP/` = `neoforge/minecraft-patched/net/minecraft/`; `FA/` = `fabric-api/fabric-events-interaction-v0/net/fabricmc/fabric/`. "All versions" means every release version in `sources.md`, at the loader builds there; lower declared minimum builds are not checked.

### PF-35 Which checks and events run between a use-block packet and the item's placement code?
- Fact:
  - `handleUseItemOn`, in order: item enabled, reach, hit location inside the block, height limit, no pending teleport, `ServerLevel.mayInteract` (spawn protection and world border). Then `ServerPlayerGameMode.useItemOn`. Afterwards the server sends the clicked block and the block on its clicked face back to the player. It does not if the item is disabled, the block is out of reach or the hit location is invalid (PF-166).
  - `useItemOn`, in order: block enabled; a spectator only opens menus; the block's own use, skipped when the player sneaks with an item in either hand; then, if the block did not take the click and the item is not on cooldown, `ItemStack.useOn`. If that consumes the action, the `ITEM_USED_ON_BLOCK` trigger fires with a copy of the stack taken before use. In creative the count is put back.
  - `ItemStack.useOn`: a player without `mayBuild` (adventure) needs a can-place-on match for the clicked block, else the result is PASS. Then `Item.useOn`. Then the `ITEM_USED` statistic, if the result asks for it.
- Checked: 1.20.1 vanilla `MC/server/network/ServerGamePacketListenerImpl.java:1050-1092`, `MC/server/level/ServerPlayerGameMode.java:309-356`, `MC/world/item/ItemStack.java:241-258`
- Versions: 1.21.1 and later split block use into `useItemOn` then `useWithoutItem`, test reach with the player's interaction range, and add the triggers `ANY_BLOCK_USE` and `DEFAULT_BLOCK_USE`. 26.1 and later add a minimum-height check and a spawn-protection message. 26.3 changes hand swinging and applies an item's transformed result to the hand. Loader additions: PF-44.
- Corrected 2026-12-16: added when the two blocks are not sent back. `adr/ADR-3-review-round-2.md` names this entry.
- Asked by: batch-001 B5; Cited by: none yet

### PF-36 What does `BlockItem.place` do, in order?
- Fact:
  1. Block enabled; `context.canPlace()` (PF-37); `updatePlacementContext`.
  2. `getPlacementState`: `block.getStateForPlacement(context)` must not be null, then `state.canSurvive` and `level.isUnobstructed` must pass (PF-38).
  3. `placeBlock`: `level.setBlock(pos, state, 11)`. A false result fails the placement.
  4. The state is read back. If it is still the same block: state changes from the item's data (a second `setBlock`, flag 2, only if something changes), block-entity data from the item, `block.setPlacedBy`, and the `PLACED_BLOCK` trigger (only for a `ServerPlayer`).
  5. Place sound through `level.playSound(player, ...)`, which on the server leaves the player out. Volume is (v + 1) / 2, pitch is p * 0.8.
  6. Game event `BLOCK_PLACE`.
  7. The stack shrinks by one, unless the player is in creative.
  - A null player is allowed at every step. A failed check returns FAIL before anything has changed. The statistic and the `ITEM_USED_ON_BLOCK` trigger come later, from the callers (PF-35).
- Checked: 1.20.1 vanilla `MC/world/item/BlockItem.java:55-161`
- Versions: same order in all versions and loaders. 1.21.1 and later also copy the item's components to the block entity in step 4. 1.21.4 and later return `SUCCESS` instead of a side-dependent result. Forge and NeoForge take the sound type from overloads that receive level, position and player. Forge and NeoForge delay some effects of step 3 when the item is used through `ItemStack.useOn` (PF-39).
- Asked by: batch-001 B5; Cited by: none yet

### PF-37 How does a placement choose its position, and when does it replace the clicked block?
- Fact:
  - `BlockPlaceContext` asks the clicked state `canBeReplaced(context)`. If true, the position is the clicked one. If not, it is the neighbour on the clicked face, and `canPlace` asks the state there the same question.
  - The default `canBeReplaced(state, context)` needs the block property `replaceable`, and a held item that is empty or is not that block's own item.
  - The context can be made without a player (level, nullable player, hand, stack, hit result). It always needs an `ItemStack`, which may be empty.
  - `canBeReplaced(state, Fluid)` is a separate method: `replaceable`, or the state is not `isSolid` (PF-64). Buckets use it (PF-70).
- Checked: 1.20.1 vanilla `MC/world/item/context/BlockPlaceContext.java:17-57`, `MC/world/level/block/state/BlockBehaviour.java:257-264`
- Versions: same in all versions. The methods on `BlockBehaviour` are protected from 1.21.1.
- Asked by: batch-001 B5; Cited by: none yet

### PF-38 What do the survival and obstruction checks see before placement?
- Fact:
  - Both run before `setBlock`. A shape or survival method that looks at the level therefore sees the old block and the old block entity at the position.
  - `isUnobstructed` takes `state.getCollisionShape(level, pos, context)`. An empty shape always passes. Otherwise any entity that is not removed, has `blocksBuilding` set and intersects the shape blocks the placement, the placing player included.
- Checked: 1.20.1 vanilla `MC/world/item/BlockItem.java:148-153`, `MC/world/level/CollisionGetter.java:29-32`, `MC/world/level/EntityGetter.java:42-57`
- Versions: same in all versions. From 1.21.8 the context is `CollisionContext.placementContext(player)`, which accepts null; before that it is `CollisionContext.of(player)`, or `empty()` without a player.
- Asked by: batch-001 B5; Cited by: none yet

### PF-39 Forge and NeoForge: when does the place event fire relative to `setBlock`?
- Fact:
  - After the whole of `Item.useOn`. On the server `ItemStack.useOn` calls `onPlaceItemIntoWorld`, which turns snapshot capture on, runs `item.useOn`, turns it off, and then posts the event.
  - So the tentative `setBlock`, the old state's removal callbacks, creation of the block entity, `setPlacedBy`, the `PLACED_BLOCK` trigger, the sound, the game event and the stack shrink have all happened before listeners run. `onPlace` and the client, neighbour and shape steps have not (PF-25).
  - If the action was consumed: one snapshot posts `EntityPlaceEvent`, more than one posts `EntityMultiPlaceEvent`, none posts nothing. Two `setBlock` calls at one position make two snapshots, so a multi event.
  - The stack shows its content from before placement while listeners run.
  - Bucket items are never captured, so they post no place event.
- Checked: 1.20.1 Forge `F/common/ForgeHooks.java:568-656`; 1.21.1 Forge `F/common/ForgeHooks.java:450-514`; 1.21.1 NeoForge `N/common/CommonHooks.java:594-671`
- Versions: same order in all later Forge and NeoForge versions. From 1.21.8 Forge posts on the event class's own bus.
- Unsettled: whether `ItemStack.useOn` with a null player works on Forge 1.21.1 to 1.21.11. Once the action is consumed the code calls `player.getItemInHand` without a null check (`F/common/ForgeHooks.java:471` in 1.21.1), which reads as a `NullPointerException`; not run. Forge 1.20.1 and NeoForge work on the stack itself and have no such call.
- Asked by: batch-001 B6; Cited by: principles AR-6

### PF-40 Forge and NeoForge: what is replayed when the place event is allowed?
- Fact: The stack gets its new content. Then, for each snapshot in order, the state now in the world gets `onPlace(level, pos, oldState, false)`, and `level.markAndNotifyBlock` runs with the original flags: client update, neighbour updates, comparator update, shape updates, `onBlockStateChange`. The `ITEM_USED` statistic follows if there is a player. In vanilla `onPlace` runs inside `setBlock`, before `setPlacedBy`; here it runs after `setPlacedBy`, the sound and the trigger.
- Checked: 1.20.1 Forge `F/common/ForgeHooks.java:568-656`, `FP/world/level/Level.java:269-308`; 1.21.1 Forge `F/common/ForgeHooks.java:496-509`; 1.21.1 NeoForge `N/common/CommonHooks.java:650-665`
- Versions: same in all later Forge and NeoForge versions.
- Asked by: batch-001 B6; Cited by: none yet

### PF-41 Forge and NeoForge: what is undone when the place event is cancelled, and what is not?
- Fact:
  - Undone: each captured position gets its old state back, in reverse order, and its old block-entity data if it had any. The stack keeps its content from before placement. The result is FAIL, so there is no `ITEM_USED` statistic and no `ITEM_USED_ON_BLOCK` trigger.
  - Not undone: the `PLACED_BLOCK` trigger, the sound, the `BLOCK_PLACE` game event, entities spawned, and anything `setPlacedBy` or the old block's removal callbacks did away from the captured positions.
  - The restore is a real `setBlock` with capture off: the tentative block's removal callbacks run and the old block's `onPlace` runs. While it runs, `Block.popResource` and `popExperience` spawn nothing. Items spawned by other means are not held back.
  - Forge restores with flag 2: no ordinary neighbour updates, but clients and neighbour shapes are updated. NeoForge restores with the original flags plus 2, so for a `BlockItem` (11) it does notify neighbours.
  - If NeoForge's restoring `setBlock` returns false it stops there and does not restore the block-entity data.
- Checked: 1.20.1 Forge `F/common/ForgeHooks.java:568-656`, `F/common/util/BlockSnapshot.java:104-152`, `FP/world/level/block/Block.java:376, 387`; 1.21.1 NeoForge `N/common/CommonHooks.java:594-671`, `N/common/util/BlockSnapshot.java:154-205`, `NP/world/level/block/Block.java:361, 376`
- Versions: same in all later versions of each loader. NeoForge 1.21.11 and later also resend the player's inventory slot on cancel.
- Asked by: batch-001 B6; Cited by: principles AR-3

### PF-42 Forge and NeoForge: which placements post no place event, and can a mod post one itself?
- Fact:
  - A mod's own `setBlock` outside `ItemStack.useOn` posts nothing. Nor does a state change made in the block's own use method, such as adding to an existing block by clicking it; only `RightClickBlock` fires before that.
  - In vanilla code, dispensers (which call `BlockItem.place` directly), pistons, commands, hoppers and world generation post nothing. An enderman posts one before it sets its block. Forge also posts one per block for frost walker; NeoForge does not.
  - There is no separate event for replacing a block: it is the same event, with a non-air old state in the snapshot.
  - A mod can post the event with `ForgeEventFactory.onBlockPlace` or `EventHooks.onBlockPlace` (entity, snapshot, direction), and `onMultiBlockPlace` for several positions. They return true if cancelled. They only post: they neither place nor revert. The entity may be null. No item is passed or needed. `BlockSnapshot.create(dimension, level, pos)` is public and holds the state, the block-entity data and the flags.
- Checked: 1.20.1 Forge `F/event/ForgeEventFactory.java:157-170`, `FP/world/entity/monster/EnderMan.java:508`, `FP/world/item/enchantment/FrostWalkerEnchantment.java:56`; 1.21.1 NeoForge `N/event/EventHooks.java:187-198`; 1.20.1 vanilla `MC/core/dispenser/ShulkerBoxDispenseBehavior.java:18-34`
- Versions: the helpers exist in all later versions with the same meaning. Forge 1.21.1 and later post from `ReplaceDisk` in place of the frost walker class.
- Asked by: batch-001 B6; Cited by: principles AR-2

### PF-43 Forge and NeoForge: what do a place event's `getPlacedBlock` and `getPlacedAgainst` report?
- Fact:
  - `getPlacedBlock` and `getState` are fixed when the event is made. If the entity is a `Player`, they are the state in the world at that moment. If it is null or any other entity, they are the snapshot's old state, not the new one.
  - So an event posted before the world changes reports the old block as the placed one, whoever the entity is. An event with no player reports the old block even when posted after the change.
  - `getPlacedAgainst` is the state next to the position, on the side opposite to the direction given.
- Checked: 1.20.1 Forge `F/event/level/BlockEvent.java:127-155`; 1.21.8 Forge same file, from 136; 1.21.11 Forge same file, from 140; 1.21.1 NeoForge `N/event/level/BlockEvent.java:98-109`; 26.3 NeoForge same file `:58-69`
- Versions: same in all Forge and NeoForge versions.
- Asked by: batch-001 B6, B8; Cited by: principles AR-2

### PF-44 Forge and NeoForge: which events can refuse a click on a block, and in what order?
- Fact:
  - `PlayerInteractEvent.RightClickBlock` comes first, before any block or item use. Cancelling it returns the event's own result and nothing else runs. Its use-block and use-item settings can refuse or force block use and item use separately.
  - Then `Item.onItemUseFirst`, then the block's use, then `ItemStack.useOn`, which leads to the place events (PF-39).
  - NeoForge also posts `UseItemOnBlockEvent` in three phases: before `onItemUseFirst`, in the block's `useItemOn`, and at the start of `ItemStack.useOn`. Cancelling returns the event's result for that phase.
  - `RightClickBlock` carries the clicked position and hit result, not a placement position or placed state, and needs a player.
- Checked: 1.20.1 Forge `FP/server/level/ServerPlayerGameMode.java:347-412`; 1.21.1 NeoForge `NP/server/level/ServerPlayerGameMode.java:345-418`, `NP/world/item/ItemStack.java:365-377`, `NP/world/level/block/state/BlockBehaviour.java:829`
- Versions: `RightClickBlock` and its order same in later versions of each loader. The three `UseItemOnBlockEvent` calls exist in every NeoForge version.
- Asked by: batch-001 B8; Cited by: none yet

### PF-45 Fabric: which Fabric API events can refuse placement or block use?
- Fact:
  - Fabric API has no block-place event in any version.
  - `UseBlockCallback` runs at the start of `ServerPlayerGameMode.useItemOn`, before the spectator check. The first listener to return anything but PASS decides, and later ones are not called. FAIL refuses the block's use and the placement together. It receives the player, level, hand and hit result: the clicked position, not the placement position. It needs a `Player` object.
  - 1.21.11 and later add `BlockEvents.USE_ITEM_ON`, `BlockEvents.USE_WITHOUT_ITEM` and `ItemEvents.USE_ON`, which can replace the result of those single steps.
  - Any mod can call `UseBlockCallback.EVENT.invoker().interact(...)`.
  - A mod's own `setBlock` passes through none of these.
- Checked: 1.20.1 Fabric `FA/mixin/event/interaction/ServerPlayerInteractionManagerMixin.java` (`interactBlock`); the event list of the module in every version
- Versions: same behaviour in all versions. The mixin is named `ServerPlayerGameModeMixin` from 1.21.11.
- Asked by: batch-001 B7; Cited by: none yet

### PF-46 What does Common Protection API offer?
- Fact:
  - Static queries on `CommonProtection`: `canPlaceBlock`, `canBreakBlock`, `canInteractBlock`, `canExplodeBlock` and others, each taking level, position, a profile and a nullable `Player`; also `isProtected` and `isAreaProtected`. They change nothing and fire no event.
  - Every registered provider is asked; the first refusal decides. With no provider the answer is yes.
  - `CommonProtection.UNKNOWN` is a profile for an unknown actor. The query therefore works without a player.
  - A provider that does not override `canPlaceBlock` falls back to `canBreakBlock`, and that to "not protected".
  - It only knows about claim mods that register a provider. Neither FTB Chunks nor Open Parties and Claims does. PF-155 lists the mods that do.
- Checked: 1.20.1 Fabric `integrations/common-protection-api/eu/pb4/common/protection/api/CommonProtection.java`, `ProtectionProvider.java`, `impl/ProtectionImpl.java`
- Versions: 1.21.1 to 1.21.11 the same. 26.1 and later (API 2.0.0) take a `NameAndId` in place of a `GameProfile`; same logic. Only Fabric builds are present.
- Corrected 2026-12-16: which mods register a provider, formerly open, is settled (PF-155). No document cites this entry.
- Asked by: batch-001 B7, B8; Cited by: none yet

### PF-47 Fabric: how does FTB Chunks refuse placement, block use and breaking?
- Fact:
  - Breaking: `PlayerBlockBreakEvents.BEFORE`, and an Architectury mixin in `ServerPlayerGameMode.destroyBlock`.
  - Placement: a mixin in `BlockItem.place`, before anything changes. A direct `setBlock` is not seen.
  - Use: `UseBlockCallback`.
  - By mixin it also stops endermen taking or leaving blocks where the claim disallows mob griefing.
  - No player means allowed. What each tests is in PF-150.
- Checked: 1.20.1 and 1.21.1 Fabric `integrations/ftb-chunks-fabric/`, class `FTBChunksFabric` and its enderman mixins; the sources in PF-150
- Versions: Fabric builds exist for 1.20.1, 1.21.1, 1.21.11 and 26.1.x (PF-149); compared in PF-150.
- Corrected 2026-12-16: placement and use, formerly open, are settled from the full source. No document cites this entry.
- Asked by: batch-001 B7; Cited by: none yet

### PF-48 Fabric: how does Open Parties and Claims refuse placement, block use and breaking?
- Fact:
  - It registers `UseBlockCallback`, `AttackBlockCallback`, `PlayerBlockBreakEvents.BEFORE`, `UseItemCallback` and the entity callbacks, in a phase ordered before the default one.
  - For a click it checks the claim of the clicked block and, with an item in hand, also the claim of the block on the clicked face if that is in another chunk.
  - It has no placement hook on Fabric. Its place handler exists in common code, but nothing on Fabric calls it. A mod's direct `setBlock` is not seen.
  - Mixins also cover `Level.destroyBlock` (refuses only when an entity is given), piston moves, fluid flow, explosions and endermen.
  - It has a public query: `IChunkProtectionAPI.onEntityPlaceBlock(@Nullable Entity, ServerLevel, BlockPos)`, where true means refuse. With a null entity a protected claim normally refuses; it allows if claims are off, the chunk is not protected, or the option allows everyone.
- Checked: 1.20.1 Fabric, under `integrations/open-parties-and-claims-fabric/xaero/pac/common/`: `event/CommonEventsFabric.java`, `event/CommonEvents.java:489-507`, `server/claims/protection/ChunkProtection.java:389-398, 502-505, 547-586, 761-873, 1378-1418`, `server/claims/protection/api/IChunkProtectionAPI.java:106`, `server/core/ServerCore.java:569-571`
- Versions: the Fabric event registration is the same in all eight GitHub branches from 1.20 to 26.3, read 2026-12-16 (PF-151). The mixins in the fourth point were not compared. From 0.30.0 the place query can also be allowed by the item-use permission (PF-153).
- Corrected 2026-12-16: later versions compared. No document cites this entry.
- Asked by: batch-001 B7; Cited by: none yet

### PF-49 Forge and NeoForge: which events do claim mods use, and in what order do listeners run?
- Fact, the events: FTB Chunks and Open Parties and Claims both use `RightClickBlock`, `LeftClickBlock`, the break event and the place events. FTB Chunks listens at priority HIGH (HIGHEST in 26.1.x), Open Parties and Claims at HIGHEST (PF-150, PF-151).
- Fact, no player: for a placement with no player the loaders offer the place event with a null or non-player entity (PF-42, PF-43), or a fake player where one exists (PF-50). Neither loader has a separate protection query. Both claim mods allow a single place event with a null or non-player entity.
- Fact, the order:
  - Listeners run from HIGHEST to LOWEST priority, and in order of registration within one priority.
  - Once a listener cancels, later listeners are skipped. On Forge 1.20.1 to 1.21.4 and on NeoForge, a listener registered to receive cancelled events still runs. On Forge 1.21.8 and 1.21.11, only monitoring listeners still run; they are told the outcome and cannot cancel.
- Checked: 1.20.1 `forge-eventbus/` `ListenerList.java` (`buildCache`), `ASMEventHandler.java:45`, `EventBus.java:177`; 1.21.1 `neoforge-bus/` `EventBus.java:136-177`; 1.21.11 `forge-eventbus/net/minecraftforge/eventbus/internal/InvokerFactory.java:70-123, 297-325`; claim mods as in PF-150 and PF-151
- Versions: the event bus sources read are Forge 6.0.5 and 7.0.6 and NeoForge 8.0.5. Which bus version each loader build uses was not checked, and the other cached bus versions were not compared.
- Corrected 2026-12-16: the claim mods' events and the listener order, formerly open, are settled. No document cites this entry.
- Asked by: batch-001 B7, B8; Cited by: none yet

### PF-50 Which loaders provide a fake player?
- Fact:
  - Forge 1.20.1: `FakePlayer` and `FakePlayerFactory`. Forge 1.21.1 to 1.21.11: neither class exists.
  - NeoForge: both classes.
  - Fabric API: `FakePlayer`. `get(level)` uses a fixed default profile named "[Minecraft]"; another profile can be given. Its `awardStat` does nothing. The javadoc suggests the owner's UUID when there is one.
  - All extend `ServerPlayer`, so they pass the `Player` test in PF-43 and the `ServerPlayer` test in PF-36.
- Checked: 1.20.1 Forge `F/common/util/FakePlayer.java:80`; 1.21.1 NeoForge `N/common/util/FakePlayer.java:97`; 1.20.1 Fabric `FA/api/entity/FakePlayer.java:62`
- Versions: which classes exist was checked in all versions; the bodies were read only where cited.
- Corrected 2026-12-16: how a claim mod treats a fake player, formerly open, is settled by reading: FTB Chunks in PF-150 and PF-154, Open Parties and Claims in PF-151 and PF-154. Not run in a game. No document cites this entry.
- Asked by: batch-001 B6, B7, B8; Cited by: none yet

### PF-270 Which call awards the `ITEM_USED` statistic for a placed item?
- Fact: `player.awardStat(Stats.ITEM_USED.get(item))`, where `Stats.ITEM_USED` is a `StatType<Item>` and `Player.awardStat(Stat<?>)` adds one. Vanilla makes this call in `ItemStack.useOn` after `item.useOn(context)` (which is where `BlockItem` places), when the player is not null and the result says so: `shouldAwardStats()` in 1.20.1, `indicateItemUse()` in 1.21.1, `result instanceof InteractionResult.Success s && s.wasItemInteraction()` from 1.21.4. On the server, Forge and NeoForge route `useOn` through `onPlaceItemIntoWorld`, which makes the same call.
- Checked: 1.20.1 vanilla `MC/world/item/ItemStack.java:240-257`, `MC/stats/Stats.java:13`, `MC/world/entity/player/Player.java:1431-1438`; 26.3 vanilla `ItemStack.java:358-370`, `Player.java:1350`; 1.21.1 NeoForge `N/common/CommonHooks.java:594-665`
- Versions: compared in 1.21.1 (`ItemStack.java:365-366`), 1.21.4 (`:377-378`), 1.21.11 (`:381-382`); Forge 1.20.1 to 1.21.11 and NeoForge 1.21.1 to 26.3 patch `useOn` the same way.
- Asked by: batch-019 L8; Cited by: none yet
