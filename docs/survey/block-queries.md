# What vanilla asks a block

Format and rules: `INDEX.md`. Paths are under `platform-<version>/`, shortened: `MC/` = `minecraft/net/minecraft/`; `F/` = `forge/net/minecraftforge/`; `FP/` = `forge/minecraft-patched/net/minecraft/`; `N/` = `neoforge/net/neoforged/neoforge/`; `NP/` = `neoforge/minecraft-patched/net/minecraft/`; `BB` = `MC/world/level/block/state/BlockBehaviour.java`. "All versions" means every release version in `sources.md`, at the loader builds there; lower declared minimum builds are not checked.

### PF-62 Which answers are fixed per block state, and so cannot depend on block-entity contents?
- Fact:
  - Set when the state is constructed, from the block's properties: light emission, `useShapeForLightOcclusion`, air, `ignitedByLava`, push reaction, map colour, destroy speed, correct-tool requirement, `canOcclude`, `replaceable`.
  - Set in `initCache`: fluid state, random ticking, and `isSolid` (PF-64).
  - Cached in `initCache` unless the block has `dynamicShape`. The block is asked with an empty level and position zero, so a shape method that looks for its block entity finds none:
    - all versions: the collision shape without context, `isCollisionShapeFullBlock`, `hasLargeCollisionShape`, `isFaceSturdy` for each face and support type;
    - 1.20.1 and 1.21.1 only: occlusion face shapes, `isSolidRender`, `propagatesSkylightDown`, light block.
  - 1.21.4 and later: the occlusion shape and its faces, `isSolidRender`, `propagatesSkylightDown` and light block are fixed for every state, with or without `dynamicShape`. Their methods on the block no longer receive a level or position.
- Checked: 1.20.1 vanilla `BB:485-558, 932-968`; 1.21.4 vanilla `BB:556-580, 994-1016`
- Versions: 1.21.1 as 1.20.1. 1.21.8 to 26.3 as 1.21.4; light block is named `getLightDampening` from 26.1. Same on the loaders, except light emission (PF-67), explosion resistance (PF-57) and the push reaction, for which Forge and NeoForge first ask the block (`getPistonPushReaction(state)`, no level).
- Asked by: batch-001 B22; Cited by: principles AR-3

### PF-63 Which block methods receive the level and position on every call?
- Fact:
  - Never cached: `getShape`, `getCollisionShape` with a `CollisionContext`, `getVisualShape`, `getInteractionShape`, `getBlockSupportShape` when called directly, `getShadeBrightness`, `getSignal`, `getDirectSignal`, `getAnalogOutputSignal`, `getDestroyProgress`, `canSurvive`, `updateShape`, and the predicates `isRedstoneConductor`, `isSuffocating`, `isViewBlocking` and `isValidSpawn`.
  - The predicates' defaults read cached values (PF-68, PF-73, PF-76), so by default they do not vary by position either, unless `dynamicShape` is set.
  - Cached unless `dynamicShape`: the methods listed in PF-62. `getCollisionShape(level, pos)` without a context is one of them.
  - No level or position: `isSignalSource`, `hasAnalogOutputSignal`, `getFluidState`, `useShapeForLightOcclusion`, `skipRendering`; from 1.21.1 `isPathfindable`; from 1.21.4 the occlusion and light methods.
- Checked: 1.20.1 vanilla `BB:95-456` (defaults), `BB:560-903`
- Versions: compared in all versions. 1.21.11 and later pass `getAnalogOutputSignal` a direction too. 26.3 passes `isViewBlocking` a bounding box.
- Asked by: batch-001 B22; Cited by: none yet

### PF-64 What does the `dynamicShape` property change?
- Fact:
  - The state has no shape cache, so collision shape, full-block and sturdy-face queries ask the block each time with the real level and position.
  - `isSolid` becomes false, unless the block sets `forceSolidOn`. `isSolid` is otherwise true when the cached collision shape is not empty and its bounds average at least 0.729 on a side or are at least 1 high. `blocksMotion` is `isSolid`, except for cobweb and bamboo saplings.
  - `hasLargeCollisionShape` becomes true (PF-65).
  - Flowing fluids stop caching their wall test for it (PF-69).
  - It does not bring back the level and position for occlusion and light from 1.21.4 on.
  - Vanilla consequences of `isSolid` being false: banners, standing and wall signs, cakes and hanging entities cannot be supported by it; a bucket may replace it (PF-70); up to 26.2, flowing fluids may destroy it (PF-69) and it does not suffocate by default (PF-68).
- Checked: 1.20.1 vanilla `BB:509-558, 582-584`; every use of `hasDynamicShape`, `isSolid` and `blocksMotion` in 1.20.1 and 26.3
- Versions: the calculation is the same in all versions. 26.3 has no `blocksMotion`; block tags take its place (`blocks_motion` and tags built from it), so there `dynamicShape` no longer matters to those callers but tag membership does.
- Asked by: batch-001 B22; Cited by: none yet

### PF-65 Collision: what does entity movement ask?
- Fact:
  - `state.getCollisionShape(level, pos, context)`, uncached, with the moving entity's context. By default it is `getShape` without context, or empty for `noCollission` blocks.
  - A block is also checked when the entity only touches its neighbour's space, but only if `hasLargeCollisionShape` is true. A shape that reaches outside its block space and is cached as not large is missed there.
- Checked: 1.20.1 vanilla `MC/world/level/BlockCollisions.java:71-102`, `BB:343-345, 582-584`
- Versions: same in all versions; from 1.21.4 the call goes through `CollisionContext.getCollisionShape`, which makes the same call.
- Asked by: batch-001 B22; Cited by: none yet

### PF-66 Outline and ray tests: what do they ask?
- Fact:
  - The block a player points at (`Entity.pick`, and items that aim) uses `getShape(level, pos, context)`. `getInteractionShape` then only changes the reported face.
  - Line of sight between entities, and how much an explosion sees of an entity, use `getCollisionShape` with context. The third-person camera uses `getVisualShape`, by default the collision shape.
  - None of these is cached.
- Checked: 1.20.1 vanilla `MC/world/level/ClipContext.java:39-50`, `MC/world/level/BlockGetter.java:95-105`, `MC/world/entity/Entity.java:1593-1598`, `MC/world/entity/LivingEntity.java:2868`, `MC/world/level/Explosion.java:113-145`, `MC/client/Camera.java:89`
- Versions: `ClipContext`, `clipWithInteractionOverride` and `Entity.pick` same in all versions. Line of sight, explosion sight and camera use the same `ClipContext` kinds in all versions (checked by search).
- Asked by: batch-001 B22; Cited by: none yet

### PF-67 Occlusion and light: what do they ask, and when?
- Fact:
  - Light passing: the state's light block value, 0 to 15. The default is 15 for a solid render, else 0 if `propagatesSkylightDown`, else 1. If `canOcclude` and `useShapeForLightOcclusion` are both true, the face occlusion shapes are compared too; otherwise they are ignored.
  - The default occlusion shape is `getShape`. `isSolidRender` needs `canOcclude` and a full-block occlusion shape.
  - Face culling between blocks uses the face occlusion shapes, and caches the result per pair of states (1.20.1, 1.21.1) or shapes (later).
  - Light given off: vanilla and Fabric read the state's fixed emission. Forge and NeoForge read `getLightEmission(state, level, pos)`, which may look at the level; the default is the state's value. NeoForge also has `hasDynamicLightEmission`, which its chunk scan for light sources uses.
  - Light is rechecked by `setBlock` only when the state changes and the two states differ in light block or emission, or either has `useShapeForLightOcclusion`. A change in a block entity alone starts no recheck.
- Checked: 1.20.1 vanilla `MC/world/level/lighting/LightEngine.java:43-93`, `MC/world/level/lighting/BlockLightEngine.java:107-110`, `MC/world/level/lighting/ChunkSkyLightSources.java:132-140`, `MC/world/level/chunk/LevelChunk.java:262-269`, `MC/world/level/block/Block.java:212-242`, `BB:288-309`; `BlockLightEngine` and `LightEngine` patches in every loader version; 1.21.1 NeoForge `N/common/extensions/IBlockExtension.java:124-157`, `NP/world/level/chunk/ChunkAccess.java:325`
- Versions: 1.21.4 and later use only per-state values for passing and culling (PF-62). On Forge 1.21.4 to 1.21.11 the recheck test compares the fixed emissions, not the level-aware ones.
- Corrected 2026-12-15: the threading question is answered. On a server the light engine calls `getLightEmission` on a background worker; see PF-109.
- Asked by: batch-001 B22; Cited by: principles AR-3

### PF-68 Suffocation: what does vanilla ask?
- Fact:
  - An entity suffocates if, at its eyes, `state.isSuffocating(level, pos)` is true and the collision shape without context (cached) meets its eye box.
  - The default `isSuffocating` is `blocksMotion` and a full-block collision shape. A block can replace the predicate, which receives level and position. The default `isViewBlocking` is the same test.
- Checked: 1.20.1 vanilla `MC/world/entity/Entity.java:1939-1957`, `BB:803-809, 1023-1030`
- Versions: same up to 26.2. In 26.3 `blocksMotion` becomes block tag `causes_suffocation`.
- Asked by: batch-001 B22; Cited by: none yet

### PF-69 Can flowing water or lava replace a non-full block?
- Fact:
  - Up to 26.2: a `LiquidBlockContainer` (every waterloggable block) is asked `canPlaceLiquid`. Any other block can be flowed into only if `blocksMotion` is false and it is not a door, sign, ladder, sugar cane, bubble column, portal or structure void. So a block that counts as solid is safe whether or not it is a full block, and one that does not count as solid is destroyed (PF-59). `dynamicShape` without `forceSolidOn` makes it not solid (PF-64).
  - 26.3: a `LiquidBlockContainer` as before; any other block only if it is in block tag `washed_away_by_fluids`. A mod block not in the tag is safe.
  - The collision shapes of the two blocks must also leave a gap between them (`getCollisionShape(level, pos)`). The result is cached per pair of states and direction, unless either block has `dynamicShape`.
  - A waterloggable block accepts only water, so flowing lava neither enters nor destroys it.
  - Lava also lights fires: in air next to a state that is `ignitedByLava`, whatever the shape. It does not remove that block itself.
- Checked: 1.20.1 vanilla `MC/world/level/material/FlowingFluid.java:191-222, 385-415`, `MC/world/level/material/LavaFluid.java:73-124`, `MC/world/level/block/SimpleWaterloggedBlock.java:18-20`; 26.3 vanilla `FlowingFluid.java:406-417`, `MC/data/tags/VanillaBlockTagsProvider.java:1499`
- Versions: rule same 1.20.1 to 26.2. From 1.21.4 the gap test first tests for full and empty shapes. The loaders do not change the rule. For fires, NeoForge (1.21.1 and 26.3 read) asks `ignitedByLava(state, level, pos, face)`; Forge 1.20.1 needs `ignitedByLava` and also `isFlammable(state, level, pos, face)`.
- Asked by: batch-001 B22; Cited by: none yet

### PF-70 Waterlogging and buckets: what do they ask and do?
- Fact:
  - Placing water in a `SimpleWaterloggedBlock` sets `WATERLOGGED` with `setBlock` flags 3 and schedules a fluid tick. Taking it out sets it false, then destroys the block with drops if it can no longer survive. The block stays the same block, so its block entity stays.
  - The water seen by fluids, light and pathfinding is the state's fluid state, fixed per state.
  - Emptying a bucket into a position works if it is air, if `canBeReplaced(fluid)` is true, or if a `LiquidBlockContainer` accepts the fluid. With `canBeReplaced` true (by default also any state that is not `isSolid`), the block is destroyed with drops and the fluid placed, unless it is a container being given water.
  - So a lava bucket or dispenser aimed at the position of a non-solid waterloggable block destroys it. A solid one refuses.
- Checked: 1.20.1 vanilla `MC/world/level/block/SimpleWaterloggedBlock.java:18-48`, `MC/world/item/BucketItem.java:79, 103-147`, `MC/core/dispenser/DispenseItemBehavior.java:373`
- Versions: same in all versions, except that from 1.21.11 a sneaking player's bucket goes to the neighbouring position when it can. 1.21.1 and later pass a nullable player to these methods (a living entity from 1.21.8).
- Unsettled: the owner observes on Forge 1.20.1 that a dispenser with lava ejects the bucket at a Singles or Bar stack; the sources do not explain it (PF-284).
- Asked by: batch-001 B22; Cited by: none yet

### PF-71 Pathfinding: what does it ask?
- Fact:
  - After tests for particular blocks and tags (trapdoors, fences, walls, doors, rails, leaves, harmful blocks), `state.isPathfindable`. False means blocked. The default for land and air is "collision shape is not a full block"; for water, that the fluid is water.
  - 1.20.1 passes the level and position. 1.21.1 and later do not, and the default asks with an empty level, so it cannot depend on the block entity even with `dynamicShape`.
  - Standing height is the top of the collision shape without context of the block below, at the real level and position (cached unless `dynamicShape`).
  - Forge and NeoForge first ask `getBlockPathType(state, level, pos, mob)`; a non-null answer decides. The mob passed here is null.
- Checked: 1.20.1 vanilla `MC/world/level/pathfinder/WalkNodeEvaluator.java:214-222, 521-588`, `BB:130-141`; 1.21.1 vanilla `MC/world/level/pathfinder/WalkNodeEvaluator.java:479-546`, `BB:148-159`; the `WalkNodeEvaluator` patch in every loader version
- Versions: 1.21.4 to 26.3 as 1.21.1, with renamed path types in 26.1 and a tag for dripstone-like blocks in 26.2. Level-aware hooks per loader, Fabric included: PF-271.
- Asked by: batch-001 B22; Cited by: none yet

### PF-72 Support: what do blocks placed on or against another block ask of it?
- Fact:
  - Most ask `isFaceSturdy(level, pos, face, type)`, cached unless `dynamicShape`. It tests the face of `getBlockSupportShape`, by default the collision shape without context. `FULL` needs the whole face, `CENTER` the middle 2 by 2 pixels, `RIGID` the outer ring 2 pixels wide.
    - `FULL`: wall torches, ladders, levers and buttons, doors, redstone wire, fence, wall and pane connections, fire.
    - `CENTER`: `canSupportCenter`, and ceiling hanging signs. `RIGID`: `canSupportRigidBlock`.
  - Snow layers and leaves' drips test `getCollisionShape(level, pos)` for a full top face.
  - Banners, signs, cakes, paintings and item frames ask `isSolid` (PF-64).
  - A supported block is asked again only when a neighbour update or shape update reaches it. A change in the supporting block's entity alone sends none.
- Checked: 1.20.1 vanilla `MC/world/level/block/SupportType.java:11-38`, `MC/world/level/block/Block.java:247-264`, `BB:293-295, 893-899`, `MC/world/level/block/FaceAttachedHorizontalDirectionalBlock.java:27-30`; callers of `isFaceSturdy`, `isFaceFull` and `isSolid` by search
- Versions: `SupportType`, `isFaceSturdy` and the `Block` helpers same in all versions. The list of callers is 1.20.1's; the `isSolid` callers were listed again in 26.3 and these remain.
- Asked by: batch-001 B22; Cited by: none yet

### PF-73 Redstone and comparators: what do they ask?
- Fact:
  - Power from a block: `getSignal(level, pos, direction)`, uncached. If the block is a conductor, the direct signals into it count too.
  - Conductor: `isRedstoneConductor(level, pos)`, by default a full-block collision shape. Forge and NeoForge ask `shouldCheckWeakPower(state, level, pos, side)` in this place, which by default is the same.
  - Comparator: `hasAnalogOutputSignal()` on the state, with no level or position, then `getAnalogOutputSignal(level, pos)`, which can read the block entity. If the block in front has no analogue output and is a conductor, the block behind it is asked.
  - When a comparator is told to look again: PF-21.
- Checked: 1.20.1 vanilla `MC/world/level/SignalGetter.java:27-56, 91-108`, `MC/world/level/block/ComparatorBlock.java:74-95`, `BB:637-655, 1022`; the `SignalGetter` patches in 1.20.1 and 1.21.11 Forge, 1.21.1, 1.21.11 and 26.3 NeoForge; 1.20.1 Forge `F/common/extensions/IForgeBlock.java:473-476`
- Versions: same in all versions. 1.21.11 and later also pass the comparator's side to `getAnalogOutputSignal`.
- Asked by: batch-001 B22; Cited by: none yet

### PF-74 Pistons: what do they ask?
- Fact: `getDestroySpeed`, `getPistonPushReaction` and `hasBlockEntity`, all fixed per state; none can depend on block-entity contents. The shape is not asked. Forge and NeoForge also let the block answer the push reaction and stickiness by state. Effects: PF-58.
- Checked: 1.20.1 vanilla `MC/world/level/block/piston/PistonBaseBlock.java:241-280`, `BB:657-671`; the `BlockBehaviour` patches in 1.20.1 and 1.21.11 Forge, 1.21.1, 1.21.11 and 26.3 NeoForge
- Versions: same in all versions, apart from the 26.3 names in PF-58.
- Asked by: batch-001 B22; Cited by: none yet

### PF-75 Explosions: what do they ask?
- Fact:
  - Damage to blocks: `Block.getExplosionResistance()`, fixed per block in vanilla and Fabric. Forge and NeoForge ask `getExplosionResistance(state, level, pos, explosion)`, so there it can depend on the block entity. The shape does not matter.
  - Damage to entities behind the block: rays against the collision shape (PF-66).
  - Effects on the block: PF-57.
- Checked: 1.20.1 vanilla `MC/world/level/ExplosionDamageCalculator.java:9-11`, `MC/world/level/Explosion.java:113-197`; the `ExplosionDamageCalculator` patch in every loader version
- Versions: same in all versions.
- Asked by: batch-001 B22; Cited by: none yet

### PF-76 Height maps and mob spawning: what do they ask?
- Fact:
  - The motion-blocking height maps (used for rain and snow, among others) ask `blocksMotion` or a non-empty fluid state, once, when the state is set.
  - Spawning on a block: `isValidSpawn(level, pos, type)`, by default a sturdy top face and light emission below 14. Spawning inside a block: not a full-block collision shape, not a signal source, no fluid.
- Checked: 1.20.1 vanilla `MC/world/level/levelgen/Heightmap.java:142-146`, `MC/world/level/chunk/LevelChunk.java:253-256`, `MC/world/level/NaturalSpawner.java:302-312, 332`, `BB:1018-1021`
- Versions: same up to 26.2. 26.3 height maps use tags `blocks_motion_in_heightmap` and `blocks_motion_in_heightmap_no_leaves` in place of `blocksMotion`. On Forge and NeoForge the spawn default reads the level-aware light emission.
- Asked by: batch-001 B22; Cited by: none yet

### PF-271 Pathfinding: which level-aware hooks are there per loader?
- Fact:
  - Vanilla: 1.20.1 `isPathfindable(BlockState, BlockGetter, BlockPos, PathComputationType)`; from 1.21.1 `isPathfindable(BlockState, PathComputationType)`, with no level or position (PF-71).
  - Forge 1.20.1 to 1.21.11 and NeoForge 1.21.1 to 26.3: `getBlockPathType(BlockState state, BlockGetter level, BlockPos pos, @Nullable Mob mob)` and `getAdjacentBlockPathType(BlockState, BlockGetter, BlockPos, @Nullable Mob, PathType originalType)` on the block (`IForgeBlock`, `IBlockExtension`). The `WalkNodeEvaluator` patch asks them before the vanilla tests, with mob null; a non-null answer decides. The path type is `BlockPathTypes` in 1.20.1 Forge, `PathType` later.
  - Fabric, all versions: `LandPathNodeTypesRegistry.registerDynamic(Block block, DynamicPathNodeTypeProvider provider)`, whose provider is `getPathNodeType(BlockState state, BlockGetter world, BlockPos pos, boolean neighbor)`. From 26.1 the names are `LandPathTypeRegistry.registerDynamic(Block, DynamicPathTypeProvider)` with `getPathType(BlockState, BlockGetter level, BlockPos, boolean neighbor)`. A mixin asks it before vanilla's own tests, for the block itself (`neighbor` false) and for neighbours (`neighbor` true); a non-null answer decides. There is also a static form, `register(Block, PathType, PathType ifNeighbor)`. The registry is per block, with no mob.
- Checked: 1.20.1 Forge `F/common/extensions/IForgeBlock.java:547-566`, `forge/patches/net/minecraft/world/level/pathfinder/WalkNodeEvaluator.java.patch`; 1.21.1 NeoForge `N/common/extensions/IBlockExtension.java:583-601`, `neoforge/patches/.../WalkNodeEvaluator.java.patch`; 26.3 NeoForge `IBlockExtension.java:536-554`; 1.20.1 Fabric API `fabric-api/fabric-content-registries-v0/net/fabricmc/fabric/api/registry/LandPathNodeTypesRegistry.java:57-205`, `.../mixin/content/registry/LandPathNodeMakerMixin.java:37-51`; 26.3 Fabric API `.../api/registry/LandPathTypeRegistry.java:59-174`, `.../mixin/content/registry/WalkNodeEvaluatorMixin.java:39-41`, `PathfindingContextMixin.java:45-47`
- Versions: Forge and NeoForge hooks in every loader version (search); Fabric registry in every version (search), renamed in 26.1.
- Asked by: batch-019 T6; Cited by: none yet

### PF-272 What is the signature of `canBeReplaced(BlockState, Fluid)`, and do the bucket and dispenser call it as PF-70 says?
- Fact:
  - 1.20.1: `public boolean canBeReplaced(BlockState state, Fluid fluid)` on `BlockBehaviour`. From 1.21.1: `protected boolean canBeReplaced(BlockState state, Fluid fluid)` (parameters `final` from 26.1, which does not change the signature). The default in every version is `state.canBeReplaced() || !state.isSolid()`. The state method `BlockState.canBeReplaced(Fluid)` is public in every version.
  - Yes in every version: `BucketItem.emptyContents` calls `blockState.canBeReplaced(this.content)`, and the bucket dispense behaviour calls `emptyContents` with no player and no hit result, so the dispenser goes through the same test.
  - Forge and NeoForge do not change the `canBeReplaced` call. They change which position a player's bucket targets: the clicked block itself when it is a `LiquidBlockContainer` whose `canPlaceLiquid` accepts the fluid (vanilla: only when the fluid is water), and on NeoForge a container is given any fluid it accepts, not only water. They also add a vaporizing check per fluid type.
- Checked: 1.20.1 vanilla `BB:257-262, 819-827`, `MC/world/item/BucketItem.java:103-125`, `MC/core/dispenser/DispenseItemBehavior.java:373`; 26.3 vanilla `BB:258-262, 829-837`, `MC/world/item/BucketItem.java:110-120`, `MC/core/dispenser/DispenseItemBehavior.java:146`; 1.20.1 Forge and 26.3 NeoForge `patches/net/minecraft/world/item/BucketItem.java.patch`
- Versions: compared in every version (`BucketItem` call at 109 to 116). PF-70 holds as written. Where refused fluid goes, and the other callers: PF-280.
- Asked by: batch-020 Q-1; Cited by: none yet

### PF-273 26.3: which block tags replace `blocksMotion`, and does a mod's tag file add its block?
- Fact:
  - 26.3 has no `blocksMotion()`. Its callers in 26.2 now read tags:
    - suffocation: the default `isSuffocating` is `state.is(#causes_suffocation) && state.isCollisionShapeFullBlock(level, pos)`; the default `isViewBlocking` (now with an extra `AABB` argument) is the same test;
    - height maps: `MOTION_BLOCKING` reads `#blocks_motion_in_heightmap` or a non-empty fluid; `MOTION_BLOCKING_NO_LEAVES` reads `#blocks_motion_in_heightmap_no_leaves` or a non-empty fluid; the material predicate reads `#blocks_motion_in_heightmap`;
    - fluid flow into a block: `#blocks_fluid_flow`; washed away by fluid: `#washed_away_by_fluids`;
    - lava fire spread: `#blocks_lava_fire_spread`; ice melting from below: `#ice_melts_when_destroyed_above`; dolphin jump: `#blocks_dolphin_jump`;
    - random teleport landing (enderman, chorus fruit) and `/spreadplayers`: `#entities_can_teleport_to`.
  - In vanilla's tag data, `#blocks_motion` = `#blocks_motion_no_leaves` + `#leaves`. These include `#blocks_motion`: `causes_suffocation`, `blocks_motion_in_heightmap`, `blocks_lava_fire_spread`, `blocks_fluid_flow` (plus all signs), `entities_can_teleport_to`, `blocks_dolphin_jump`, `ice_melts_when_destroyed_above`. `blocks_motion_in_heightmap_no_leaves` includes `#blocks_motion_no_leaves`. `#blocks_motion_no_leaves` is an explicit list of blocks and tags, not computed from shapes, so a block in no listed tag is in none of these.
  - Yes. Tag files from every data pack, mod resources included, are merged unless one sets `"replace": true`. A mod file `data/minecraft/tags/block/blocks_motion.json` naming its block adds it to `#blocks_motion` and so to every tag above that includes `#blocks_motion`; a file for a single tag adds it to that one only. Neither NeoForge nor Fabric API 26.3 adds anything to these tags.
- Checked: 26.3 vanilla `MC/tags/BlockTags.java:280-292`, `BB:1022-1026`, `MC/world/level/levelgen/Heightmap.java:29, 150-155`, `MC/data/tags/VanillaBlockTagsProvider.java:1203-1215, 1490-1498`, `MC/tags/TagLoader.java:52-61`, `MC/world/level/material/FlowingFluid.java:66, 408`, `MC/world/level/material/LavaFluid.java:98`, `MC/world/level/block/IceBlock.java:46`, `MC/world/entity/LivingEntity.java:3658`, `MC/world/entity/monster/EnderMan.java:287`, `MC/server/commands/SpreadPlayersCommand.java:360`, `MC/world/entity/ai/goal/DolphinJumpGoal.java:46`; 26.2 vanilla every `blocksMotion()` caller (search)
- Versions: 26.3 only. 26.2 and earlier read `blocksMotion()` (PF-64, PF-68, PF-69, PF-76).
- Asked by: batch-020 Q-3; Cited by: none yet

### PF-274 What are the default sound type, `propagatesSkylightDown` and `getShadeBrightness` of a block, with `dynamicShape`?
- Fact:
  - Sound type: `BlockBehaviour.Properties` starts with `SoundType.STONE` in every version.
  - `propagatesSkylightDown` default: the state's shape is not a full block and the fluid state is empty.
    - 1.20.1 and 1.21.1: the block method takes level and position. The state method returns the cached value when there is a cache, which a `dynamicShape` block does not have; it then asks the block at the real level and position each time.
    - 1.21.4 and later: the block method takes only the state and uses `getShape` with an empty level at position zero. The state stores the answer once in `initCache` for every state, `dynamicShape` or not.
  - `getShadeBrightness` default, every version: `0.2` if `isCollisionShapeFullBlock(level, pos)`, else `1.0`. It is not cached itself. `isCollisionShapeFullBlock` uses the cache, and without one (`dynamicShape`) the block's collision shape at the real level and position.
- Checked: 1.20.1 vanilla `BB:323-325, 348-350, 564-566, 633-635, 901-903, 935, 993`, `MC/world/level/block/Block.java:273-275`; 1.21.1 vanilla `BB:337-339, 436-438, 568-570, 1014`; 1.21.4 vanilla `BB:343-345, 441-443, 556-580, 964-966, 1043`; 26.3 vanilla `BB:309-310, 395-396, 528, 897-899, 994`
- Versions: 1.21.8 to 26.2 as 1.21.4 (compared).
- Asked by: batch-020 Q-4; Cited by: none yet

### PF-278 Pathfinding: what do slabs and stairs answer, and where is a node accepted next to a block with a tall collision shape?
- Fact:
  - For `LAND`, `SlabBlock` (every slab type, double included) and `StairBlock` answer `isPathfindable` false, and so do chests, beds, fences, campfires, anvils, cauldrons and the other blocks that override it with a plain `false`. A false answer makes the position's path type `BLOCKED`. Snow layers answer true below 5 layers.
  - A mob's feet node at a position is typed from that position's block and the one below. If the block at the position answers `OPEN`, which includes every block whose `isPathfindable(LAND)` is true and that no earlier test catches, and the block below is not open (for example `BLOCKED`), the node is `WALKABLE`.
  - The node's floor height comes from `getFloorLevel(pos)`: the top of the collision shape of the block below, `pos.below()`. The collision shape of the block at the position itself is not read. A node is refused only if this floor is higher than the previous node's floor by more than `max(1.125, mob.maxUpStep())`.
  - Only nodes reached from `FENCE`, `DOOR_WOOD_CLOSED` or `DOOR_IRON_CLOSED` get a check of the mob's box against collisions (`canReachWithoutCollision`). So yes: a position whose block answers `isPathfindable` true but whose collision shape rises above the step height is accepted as a walkable node at the floor of the block below. The mob then meets the collision shape when it moves.
  - A blocked position (`BLOCKED`, a slab) is passed over by trying the position above (`tryJumpOn`); that node's floor is the top of the slab's collision shape.
- Checked: 1.21.1 vanilla `MC/world/level/pathfinder/WalkNodeEvaluator.java:178-180, 200-260, 420-478`, `MC/world/level/block/SlabBlock.java`, `MC/world/level/block/StairBlock.java`; 1.20.1 vanilla `WalkNodeEvaluator.java:192-246, 314-327`, `SlabBlock.java:119-125`, `StairBlock.java:295-297`, `SnowLayerBlock.java:46-50`; 26.3 vanilla `WalkNodeEvaluator.java:186-266`, `SlabBlock.java:127-131`, `StairBlock.java:215-217`
- Versions: same logic in every version; the path type enum is `BlockPathTypes` in 1.20.1. See PF-71 and PF-271 for what the type test asks.
- Asked by: batch-021 question 1; Cited by: none yet

### PF-279 Pathfinding from 1.20.5: are path types kept between searches, and does `sendBlockUpdated` with the same state start a new path?
- Fact:
  - Yes. From 1.20.5 each `ServerLevel` holds a `PathTypeCache`: 4096 slots, each holding one position and the result of `WalkNodeEvaluator.getPathTypeFromState(level, pos)` for it. `PathfindingContext` reads through it when the mob is in a `ServerLevel`. It outlives searches. A slot is overwritten when another position with the same hash is computed, and emptied only by `invalidate(pos)`.
  - The only caller of `invalidate` is `ServerLevel.sendBlockUpdated`, for that one position, whatever the old and new states. Neighbouring positions are not invalidated. Nothing clears the cache on chunk unload.
  - The cached result includes the loader hooks that run inside `getPathTypeFromState`: Forge and NeoForge `getBlockPathType`, Fabric's `LandPathNodeTypesRegistry` provider for the block itself (PF-271). A level-aware answer that changes without `sendBlockUpdated` at that position stays cached.
  - The per-search maps in `WalkNodeEvaluator` (the mob-sized type per position, collision results) are cleared in `done()` after each search.
  - New path: `sendBlockUpdated` asks navigating mobs `shouldRecomputePath(pos)` and calls `recomputePath()` only if the old and new collision shapes differ. With the same old and new state the shapes are the same, so no mob looks for a new path; the cache slot is still emptied.
  - 1.20.1 has no level cache: path types are kept only during one search.
- Checked: 1.21.1 vanilla `MC/world/level/pathfinder/PathTypeCache.java`, `MC/world/level/pathfinder/PathfindingContext.java:17-31`, `MC/server/level/ServerLevel.java:1015-1045, 1618-1619`, `MC/world/level/pathfinder/WalkNodeEvaluator.java:34-50, 354-356`; 1.20.1 vanilla `MC/server/level/ServerLevel.java` `sendBlockUpdated`, `WalkNodeEvaluator.java:34-46`; 26.3 vanilla `ServerLevel.java:1136-1166, 1869-1870`, `PathfindingContext.java:12-19`; 1.21.1 Forge and NeoForge `ServerLevel.java` (cache kept)
- Versions: 1.21.1 to 26.3 the same.
- Asked by: batch-021 question 2; Cited by: none yet

### PF-280 Buckets and dispensers: where does refused fluid go, and what else calls `canBeReplaced(BlockState, Fluid)`?
- Fact:
  - Player: the bucket targets the position next to the clicked face, or the clicked block itself if that is a `LiquidBlockContainer` (vanilla: only for water; Forge and NeoForge: when `canPlaceLiquid` accepts the fluid). If that position is not air, not `canBeReplaced(fluid)`, and not a container that accepts the fluid, `emptyContents` tries again with the hit's neighbouring position, which is the same position, and fails. Nothing is placed anywhere else, the bucket keeps its fluid, and `use` returns `FAIL`.
  - Dispenser: it tries the position in front only. On failure the filled bucket goes to `DefaultDispenseItemBehavior`, which throws one bucket out of the dispenser as an item entity.
  - Other callers, by search: vanilla calls it only from `BucketItem.emptyContents`. NeoForge 26.1.2 and later `transfer/fluid/FluidUtil.tryPlaceFluid` (used by fluid-handling items) calls it and, when true, destroys the block with drops before placing. Forge 1.20.1 to 1.21.11 and NeoForge to 26.1.1 `FluidUtil.tryPlaceFluid` do not: they place into air, any block that is not `isSolid`, a block `canBeReplaced(BlockPlaceContext)`, or a container that accepts, and destroy a non-solid block with drops first. Fabric API does not call it.
- Checked: 26.3 vanilla `MC/world/item/BucketItem.java` `use` and `emptyContents` (110-150), `MC/core/dispenser/DispenseItemBehavior.java:137-150`; 1.20.1 vanilla `BucketItem.java:103-125`; 1.21.1 NeoForge `N/fluids/FluidUtil.java:476-540`; 26.3 NeoForge `N/transfer/fluid/FluidUtil.java:337-370`; 26.3 NeoForge and 1.20.1 Forge `BucketItem.java.patch`; search in every version for calls of `canBeReplaced` with a fluid
- Versions: same in all versions (from 1.21.11 a sneaking player's bucket may target the neighbouring position first, PF-70). NeoForge `FluidUtil` call: `canBeReplaced(context)` to 26.1.1, `canBeReplaced(resource.getFluid())` from 26.1.2.
- Unsettled: see PF-284 for an observation on Forge 1.20.1 that differs from this reading.
- Asked by: batch-021 question 4; Cited by: PF-272

### PF-284 Forge 1.20.1: why would a dispenser with lava eject the bucket at a Singles or Bar stack instead of destroying it?
- Fact: The sources give no reason. Read step by step for today's 1.20.1 mod on Forge 47.4.10:
  - Dispenser: Forge's patch keeps the vanilla behaviour for `Items.LAVA_BUCKET` and `WATER_BUCKET`, only changing the call to Forge's `emptyContents(null, level, pos, null, stack)`. Forge registers its own `DispenseFluidContainer` for no vanilla bucket. On a false result the bucket is ejected; on true the dispenser keeps an empty bucket.
  - Forge `BucketItem.emptyContents`: `canBeReplaced(lava)` is the default `canBeReplaced() || !isSolid()`. The mod overrides neither `canBeReplaced` method, `canPlaceLiquid` nor `placeLiquid`. `isSolid()` returns `legacySolid`, computed in `initCache`: false when the block has `dynamicShape` (no cache) unless the properties set `forceSolidOn`. Both `BarStackBlock.properties()` and `SinglesStackBlock.properties()` add `dynamicShape()`, and the mod sets no `forceSolidOn`. So `canBeReplaced(lava)` is true.
  - Then: `SimpleWaterloggedBlock.canPlaceLiquid` accepts only water, so for lava the code calls `level.destroyBlock(pos, true)` and `setBlock(pos, lava, 11)`. Neither the Forge `Level.destroyBlock` nor `setBlock` refuses here (only outside the build height, in a debug world, or if the block at the position is no longer the new one after `onRemove`/`onPlace`). The mod's `onRemove` drops the contents, starts the collapse of the column above and spawns drops; it does not put a block back at the position. So the source says: the stack is destroyed, lava placed, and the dispenser keeps an empty bucket.
  - Water: the same method waterlogs through `placeLiquid` (the observed result).
- Checked: 1.20.1 Forge `forge/patches/net/minecraft/core/dispenser/DispenseItemBehavior.java.patch:352-355`, `FP/world/item/BucketItem.java` (Forge `emptyContents` with a container stack), `FP/world/level/block/state/BlockBehaviour.java:277-279, 530-558, 847-853, 1035-1036`, `FP/world/level/Level.java:232-258, 312-333`, `forge/net/minecraftforge/fluids/DispenseFluidContainer.java` (registered for no vanilla bucket: search); 1.20.1 vanilla `MC/core/dispenser/DispenseItemBehavior.java:365-381`; today's mod `1.20.1/common/src/main/java/com/github/crittscott/somestacks/block/StackBlock.java:95-125, 290-320`, `BarStackBlock.java:33-45, 80-118`, `SinglesStackBlock.java:33-45, 91`, and a search of the whole 1.20.1 checkout for `canBeReplaced`, `isSolid`, `forceSolid`, `canPlaceLiquid`, `LiquidBlockContainer`, dispenser and bucket code and mixin files (none that touch this)
- Versions: by the same reading the result is the same on NeoForge 1.21.1 to 26.3 and on Fabric in every version: a `dynamicShape` block is not `isSolid` in every version (PF-64), and the bucket and dispenser code is the same (PF-272, PF-280). PF-70 and PF-280 are not changed, since the sources support them.
- Unsettled: the owner observes the opposite on Forge 1.20.1 (the lava bucket is ejected and the stack stays); the owner tested the released mod on 2026-12-18 and confirmed that the dispenser throws the lava bucket out (a water bucket waterlogs the stack). Things outside these sources that could cause it: another mod in the instance that registers its own dispenser behaviour for lava buckets or changes `BucketItem`, `isSolid` or `canBeReplaced` (a mixin), or a Forge build other than 47.4.10. To settle it: repeat the test in a development run with only Some Stacks on Forge 47.4.10; if the stack is then destroyed, the cause is another mod; if the bucket is still ejected, set a breakpoint in `BucketItem.emptyContents` and read `flag`, `isSolid()` and the result of `setBlock`.
- Asked by: batch-022; Cited by: none yet
