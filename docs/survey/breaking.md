# Breaking

Format and rules: `INDEX.md`. Paths are under `platform-<version>/`, shortened: `MC/` = `minecraft/net/minecraft/`; `F/` = `forge/net/minecraftforge/`; `FP/` = `forge/minecraft-patched/net/minecraft/`; `N/` = `neoforge/net/neoforged/neoforge/`; `NP/` = `neoforge/minecraft-patched/net/minecraft/`. "All versions" means every release version in `sources.md`, at the loader builds there; lower declared minimum builds are not checked.

### PF-51 Vanilla and Fabric: what runs, in order, when a player breaks a block?
- Fact: `ServerPlayerGameMode.destroyBlock`:
  1. The held item may refuse; operator-only blocks and restricted game modes (adventure, spectator) refuse. The block entity is fetched here and kept for step 8.
  2. Fabric: `PlayerBlockBreakEvents.BEFORE`. A false result stops the break and fires `CANCELED`.
  3. `block.playerWillDestroy`: particles and sound (event 2001), piglin anger, game event `BLOCK_DESTROY`. The block and its block entity are still there.
  4. `level.removeBlock`: `setBlock` with flags 3 to the block's fluid, so a waterlogged block leaves water. The removal callbacks run here and the block entity goes (PF-23, PF-24).
  5. Only if the removal worked: Fabric's `PlayerBlockBreakEvents.AFTER`, then `block.destroy` (empty by default).
  6. Creative stops here: no drops, no tool damage, no `playerDestroy`.
  7. `hasCorrectToolForDrops`, then the tool's `mineBlock` (damage and item statistic).
  8. If removed and the tool is right: `block.playerDestroy` with the kept block entity. By default: `BLOCK_MINED` statistic, exhaustion, `dropResources` (PF-55).
- Checked: 1.20.1 vanilla `MC/server/level/ServerPlayerGameMode.java:228-264`, `MC/world/level/Level.java:266-269`, `MC/world/level/block/Block.java:286, 396-400, 463-470`; 1.20.1 Fabric `fabric-api/fabric-events-interaction-v0/net/fabricmc/fabric/mixin/event/interaction/ServerPlayerInteractionManagerMixin.java`
- Versions: same order in all versions. From 1.21.1 `playerWillDestroy` returns the state used in steps 5, 7 and 8. From 1.21.8 step 6 asks `player.preventsBlockDrops()`. In 26.3 `playerDestroy` takes the server types.
- Asked by: batch-001 B9; Cited by: none yet

### PF-52 What does a block receive when a player starts to break it?
- Fact:
  - `handleBlockBreakAction` checks reach, height and `mayInteract`.
  - Creative then breaks at once. On the server `BlockState.attack` is never called for a creative player.
  - Otherwise, after the restricted-mode check: `state.attack(level, pos, player)` (empty by default), then `state.getDestroyProgress`. At 1 or more the block breaks at once. On stop, the server accepts progress of 0.7 or more.
  - Fabric: `AttackBlockCallback` runs at the head of this method for the start action, creative included. Any result but PASS cancels and resends the block.
  - Forge and NeoForge: `LeftClickBlock` is posted first, for every action, creative included. Cancelling it stops the action. Denying its use-block setting only skips `attack`.
- Checked: 1.20.1 vanilla `MC/server/level/ServerPlayerGameMode.java:131-214`; 1.20.1 Forge `FP/server/level/ServerPlayerGameMode.java:133-175`
- Versions: same in all versions. 1.21.1 and later run enchantment on-hit effects before `attack`. 26.3 restructures the method and adds an action for a changed direction. The loaders post `LeftClickBlock` at the same place in all versions.
- Asked by: batch-001 B9; Cited by: none yet

### PF-53 Forge: how does the player break order differ?
- Fact:
  - First `BlockEvent.BreakEvent`, already cancelled if the item or game mode refuses. Cancelled: the block and its block-entity packet are resent and nothing changes.
  - Then the operator-only check, `Item.onBlockStartBreak`, the restricted-mode check.
  - Creative: removal only.
  - Survival: `canHarvestBlock`, `mineBlock` (tool damage), removal, `playerDestroy`, then experience.
  - Removal is `state.onDestroyedByPlayer(level, pos, player, willHarvest, fluid)`. By default it calls `playerWillDestroy` and then `setBlock(fluid, 3)`. `block.destroy` follows if it returned true. So `playerWillDestroy` runs after the tool is damaged, and a block that overrides this method can keep itself in place.
- Checked: 1.20.1 Forge `FP/server/level/ServerPlayerGameMode.java:242-297`, `F/common/ForgeHooks.java:514-566`, `F/common/extensions/IForgeBlock.java:192-196`
- Versions: same order in all Forge versions. From 1.21.8 the event refuses through a deny result, not cancellation, and creative is `preventsBlockDrops()`.
- Asked by: batch-001 B9; Cited by: none yet

### PF-54 NeoForge: how does the player break order differ?
- Fact:
  - First the break event, already cancelled if a vanilla check refuses. Cancelled: the block is resent.
  - Then `playerWillDestroy`. Creative: removal only.
  - Survival: `canHarvestBlock`, `mineBlock`, removal, `playerDestroy`.
  - Removal is `state.onDestroyedByPlayer(...)`, by default `level.removeBlock(pos, false)`; `block.destroy` follows if it returned true. Unlike Forge's, it does not call `playerWillDestroy`.
- Checked: 1.21.1 NeoForge `NP/server/level/ServerPlayerGameMode.java:255-302`, `N/common/CommonHooks.java:565-592`, `N/common/extensions/IBlockExtension.java:240-248`
- Versions: same order in all NeoForge versions. `onDestroyedByPlayer` takes the tool stack too from 1.21.11. The event is `BlockEvent.BreakEvent` up to 26.1.1 and `BreakBlockEvent` from 26.1.2.
- Asked by: batch-001 B9; Cited by: none yet

### PF-55 What does `Block.dropResources` do, and what can stop the drops?
- Fact:
  - On the server it rolls the loot table through `state.getDrops` with the state, position, tool, entity and the block entity it was given, pops each stack with `popResource`, then calls `state.spawnAfterBreak`. It removes nothing.
  - The loot table can read the block entity only if the caller passes one. The vanilla routes in PF-51, PF-56, PF-58 and PF-59 do.
  - `popResource` spawns nothing if the block-drops game rule is off or, on Forge and NeoForge, while snapshots are being restored (PF-41).
  - NeoForge collects the item entities and posts `BlockDropsEvent` before adding them. Cancelling it drops nothing and skips `spawnAfterBreak`.
- Checked: 1.20.1 vanilla `MC/world/level/block/Block.java:308-361`; 1.21.1 NeoForge `NP/world/level/block/Block.java:307-332`, `N/common/CommonHooks.java:538-551`
- Versions: vanilla same in all versions. All NeoForge versions collect the drops and call the event hook in the same way.
- Asked by: batch-001 B9; Cited by: none yet

### PF-56 What does `Level.destroyBlock` do, and which vanilla code uses it?
- Fact:
  - Order: particles and sound (event 2001); if asked, `dropResources` with the block entity, while the block is still in place; `setBlock` to the block's fluid, flags 3; game event `BLOCK_DESTROY`. It calls none of `playerWillDestroy`, `destroy`, `playerDestroy` or a break event.
  - Used with drops by: `/setblock ... destroy` and `/fill ... destroy`; a block whose `updateShape` returns air because it lost its support (flag 32 turns those drops off); a bucket emptied into a block it destroys (PF-70); the wither; the ravager (leaves only); silverfish (infested blocks only).
  - `/setblock ... destroy` then places the new state. Other modes: PF-32, PF-34.
- Checked: 1.20.1 vanilla `MC/world/level/Level.java:272-294`, `MC/server/commands/SetBlockCommand.java:83-106`, `MC/server/commands/FillCommand.java:197-200`, `MC/world/level/block/Block.java:165-179`, `MC/world/item/BucketItem.java:136-138`, `MC/world/entity/monster/Ravager.java:150-156`, `MC/world/entity/monster/Silverfish.java:227-233`
- Versions: `destroyBlock`, `updateOrDestroy` and `/setblock`'s destroy step same in all versions; `/fill`'s seen in 1.20.1, 1.21.8 and 26.3. The wither, ravager and silverfish calls are the same in all versions.
- Asked by: batch-001 B9; Cited by: none yet

### PF-57 What does an explosion do to a block?
- Fact:
  - Which blocks: rays lose strength by the larger of the block's and its fluid's explosion resistance.
  - For each non-air block reached: if `dropFromExplosion` (default true), `spawnAfterBreak` and `getDrops` with the block entity, the drops being set aside; `setBlock(air, 3)`, where the removal callbacks run; `block.wasExploded`. Drops are spawned after every block is done.
  - The block becomes air, not its fluid, so a waterlogged block's water goes too.
  - No player or break callback runs, and `dropResources` is not used.
  - Forge and NeoForge: resistance, drop permission and removal are the block methods `getExplosionResistance`, `canDropFromExplosion` and `onBlockExploded`, each with the level and position. By default `onBlockExploded` does the `setBlock` and `wasExploded`. Both loaders post a start event, which can stop the explosion, and a detonate event.
- Checked: 1.20.1 vanilla `MC/world/level/Explosion.java:150-197, 274-309`, `MC/world/level/ExplosionDamageCalculator.java:9-11`, `MC/world/level/block/Block.java:478`; 1.21.1 vanilla `MC/world/level/block/state/BlockBehaviour.java:187-209`; 1.20.1 Forge `F/common/extensions/IForgeBlock.java:285, 702-720`, `FP/world/level/Explosion.java:210`, `FP/world/level/Level.java:622`; 1.21.1 NeoForge `N/common/extensions/IBlockExtension.java:335, 726-742`; the `ExplosionDamageCalculator` patch in every loader version
- Versions: 1.21.1 and later do the per-block work in `state.onExplosionHit`, which does nothing for explosions that only trigger blocks (wind charges). 1.21.4 and later use `ServerExplosion`; same effect.
- Unsettled: what listeners may change through the detonate event; its class was not read.
- Asked by: batch-001 B9, B22; Cited by: none yet

### PF-58 What does a piston do to a block it meets?
- Fact:
  - It cannot move a block with destroy speed -1, push reaction `BLOCK`, or any block entity with the normal reaction. Such a block stops the piston.
  - A block with push reaction `DESTROY`, with or without a block entity, is destroyed when pushed into. A sticky piston does not pull it.
  - Destroying: `dropResources` with the block entity and no tool or player, then `setBlock(air, 18)` (clients told, no neighbour or shape updates), then game event `BLOCK_DESTROY`. After all moves, the old state's indirect shape updates and the neighbour updates run.
  - Moving, which needs a block without a block entity: the new position gets a moving-piston block with flags 68, and each vacated position gets air with flags 82.
  - NeoForge: the removal of a destroyed block is `state.onDestroyedByPushReaction(level, pos, direction, fluid)`, which by default does the same. Forge and NeoForge post a pre-move event that can stop the piston.
- Checked: 1.20.1 vanilla `MC/world/level/block/piston/PistonBaseBlock.java:164-236, 241-378`, `MC/world/level/block/piston/PistonStructureResolver.java:43-168`; 1.21.1 NeoForge `NP/world/level/block/piston/PistonBaseBlock.java:191-203, 302-396`, `N/common/extensions/IBlockExtension.java:265-268`; 1.20.1 Forge `FP/world/level/block/piston/PistonBaseBlock.java:180, 192`
- Versions: 1.21.8 and later add flag 256 to the moving flags and call `affectNeighborsAfterRemoval` for destroyed blocks after the moves. In 26.3 the reactions are `IMMOVEABLE`, `POPPED`, `PUSH` and `PUSH_PULL` (were `BLOCK`, `DESTROY`, `PUSH_ONLY`, `NORMAL`) and the fixed list of unpushable blocks is gone.
- Asked by: batch-001 B9, B22; Cited by: none yet

### PF-59 What does flowing water or lava do to a block it flows into?
- Fact:
  - Whether it can flow in: PF-69.
  - A `LiquidBlockContainer` gets `placeLiquid` and is not destroyed.
  - Any other non-air block is replaced by `setBlock` to the fluid, flags 3. Before that, water calls `dropResources` with the block entity. Lava drops nothing and only makes its fizz effect.
  - No `destroyBlock`, player callback, break event or `BLOCK_DESTROY` game event runs. The loaders post no event for this.
- Checked: 1.20.1 vanilla `MC/world/level/material/FlowingFluid.java:238-248`, `MC/world/level/material/WaterFluid.java:78-81`, `MC/world/level/material/LavaFluid.java:133-135, 192-206`; the `FlowingFluid` patch in every loader version
- Versions: same in all versions and loaders.
- Asked by: batch-001 B9, B22; Cited by: none yet

### PF-60 What do mobs and fire do to a block they take or destroy?
- Fact:
  - Enderman taking: needs the mob-griefing rule, tag `enderman_holdable`, and a clear ray to the block's outline. It calls `removeBlock` and sends the `BLOCK_DESTROY` game event. There are no drops. It carries the block's default state, so the state's properties and the block entity's contents are lost.
  - Enderman leaving: needs an air position and, below it, a block whose collision shape is a full block. It calls `setBlock` with flags 3. No item code and no `setPlacedBy` run.
  - Wither: every non-air block near it that is not in tag `wither_immune`, by `destroyBlock` with drops.
  - Ender dragon: every block in its way that is not in `dragon_transparent` or `dragon_immune`, by `removeBlock`, without drops.
  - Zombies breaking doors, and mobs trampling or removing a target block such as turtle eggs, use `removeBlock`.
  - Fire that burns a block away uses `removeBlock` or `setBlock`, without drops.
- Checked: 1.20.1 vanilla `MC/world/entity/monster/EnderMan.java` (the two block goals), `MC/world/entity/boss/wither/WitherBoss.java:305-344`, `MC/world/entity/boss/enderdragon/EnderDragon.java:451-483`, `MC/world/entity/ai/goal/BreakDoorGoal.java:79`, `MC/world/entity/ai/goal/RemoveBlockGoal.java:107`, `MC/world/level/block/FireBlock.java:238-240`
- Versions: the removing and placing calls, and the enderman's placement tests, are the same in all versions; so is the whole of the dragon's method apart from how the game rule is read.
- Asked by: batch-001 B9; Cited by: none yet

### PF-61 Forge and NeoForge: what can refuse a mob's change to a block?
- Fact:
  - The mob-griefing rule is asked through `EntityMobGriefingEvent`, whose listeners can answer per entity.
  - The wither, the dragon and door-breaking zombies also ask `state.canEntityDestroy(level, pos, entity)` and post `LivingDestroyBlockEvent`, which can be cancelled. The default method refuses only blocks in the dragon's or wither's immune tags.
  - An enderman taking a block asks only the griefing event. One leaving a block also posts the place event (PF-42).
- Checked: 1.20.1 Forge `F/common/ForgeHooks.java:1119-1124`, `F/event/ForgeEventFactory.java:743-755`, `F/common/extensions/IForgeBlock.java:684-697`, `FP/world/entity/boss/wither/WitherBoss.java:332`, `FP/world/entity/boss/enderdragon/EnderDragon.java:490`, `FP/world/entity/monster/EnderMan.java:487, 508, 636`; 1.21.1 NeoForge `N/common/CommonHooks.java:1043-1047`, `N/common/extensions/IBlockExtension.java:712-721`
- Versions: NeoForge 26.3 read, the same. In the other versions of both loaders the same classes make the same calls (checked by search); `canEntityDestroy` is the same in all Forge versions.
- Asked by: batch-001 B9; Cited by: none yet
