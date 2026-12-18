# Shared names across versions

Format and rules: `INDEX.md`. Path shorthand as in `block-entities.md`. "Scope list": the Minecraft classes and members used by the non-client code (everything outside `client/`) of the mod's `common/src/main/java` in 1.21.1 and 26.3. The full per-member table, with the declaration in each version, is `shared-names-table.csv`.

How it was made: a script on the Java compiler's own parser and type resolver read the mod's source against each version's `minecraft/` source, listed every class, member and override it resolved to, and looked each up, inherited members included, in all ten versions. As a second test the whole 1.21.1 source and the whole 26.3 source were type-checked against every other version, and every error was traced to a listed difference. Small hand-written stubs stood in for outside libraries (Brigadier, DataFixerUpper, Gson, Authlib and others), so changes in those libraries are not seen.

"Valid" below means the source compiles, not that behaviour is the same.

### PF-117 Which scope-list classes exist under the same full name in every version?
- Fact: 85 of the 108 classes the code names. The other 23:

| Class | Change |
| --- | --- |
| `resources.ResourceLocation` | renamed `resources.Identifier` in 1.21.11 |
| `commands.arguments.ResourceLocationArgument` | renamed `IdentifierArgument` in 1.21.11 |
| `advancements.CriteriaTriggers` | moved to `advancements.triggers` in 26.2 |
| `world.ItemInteractionResult` | exists only in 1.21.1 |
| `core.component.DataComponents`, `DataComponentType`, `DataComponentPatch` | not in 1.20.1 |
| `network.RegistryFriendlyByteBuf`, `network.codec.StreamCodec`, `ByteBufCodecs`, `network.protocol.common.custom.CustomPacketPayload` and its `Type` | not in 1.20.1 |
| `util.ProblemReporter` | not in 1.20.1; its `DISCARDING` from 1.21.8 |
| `world.level.ScheduledTickAccess` | from 1.21.4 |
| `world.level.storage.ValueInput`, `ValueOutput`, `TagValueInput`, `TagValueOutput` | from 1.21.8 |
| `server.permissions.PermissionCheck` | from 1.21.11 |
| `util.Prediction` | from 26.3 |

  - The 23 count an old and a new name separately (both `ResourceLocation` and `Identifier`, for example).
  - Used but not named in the code: `ItemUsedOnLocationTrigger` is in `advancements.critereon` up to 1.21.8, `advancements.criterion` from 1.21.11, `advancements.triggers` from 26.2.
  - Same name, different kind: `InteractionResult` is an enum up to 1.21.1 and a sealed interface from 1.21.4. `BlockStateProperties.HORIZONTAL_FACING` is a `DirectionProperty` up to 1.21.1 and an `EnumProperty<Direction>` later.
- Checked: by script, all versions; `MC/world/InteractionResult.java` in 1.21.4 by hand
- Versions: all compared
- Asked by: batch-002 C1; Cited by: none yet

### PF-118 How many scope-list members are valid in every version?
- Fact: 334 members (an overload counts separately; a member with several shapes counts once).

| Group | Calls and fields | Overrides | Together |
| --- | --- | --- | --- |
| (a) valid 1.20.1 to 26.3, same declaration | 233 | 5 | 237 |
| (a*) valid 1.20.1 to 26.3, declaration differs | 17 | 12 | 27 |
| (b) valid 1.21.1 to 26.3, not in 1.20.1 | 21 | 5 | 25 |
| (c) renamed or moved only | 18 | 0 | 18 |
| (d) changed shape or replaced | 23 | 8 | 27 |

  - A member both called and overridden is in both columns and once in "Together".
  - Five of (a) have `ResourceLocation`/`Identifier` in their declaration, so the call is the same but a variable holding the value is not: `Registry.containsKey`, `Registry.keySet`, `DefaultedRegistry.getKey`, `TagKey.create`, `TagKey.location`.
  - (a*), 15 that are not overrides: `CompoundTag.remove` (returns the removed tag from 1.21.11); `ServerLevel.mayInteract` and `Level.playSound` (player parameter became `Entity` in 1.21.8); `InteractionResult.CONSUME` and `PASS` (narrower type from 1.21.4); `ServerPlayer.level()` (returns `ServerLevel` from 1.21.8; only code that needs the narrower type fails before); `ItemStack.is(Item)`, `ItemStack.is(TagKey)`, `BlockState.is(Block)` (moved to `TypedInstance` in 26.1); `LevelAccessor.gameEvent` with `GameEvent.BLOCK_CHANGE`, `BLOCK_DESTROY`, `BLOCK_PLACE` (a `GameEvent` in 1.20.1, a `Holder` later); `BlockState.hasProperty`; `BlockStateProperties.HORIZONTAL_FACING`.
  - (b): the members of `DataComponents`, `DataComponentPatch`, `DataComponentHolder`, `StreamCodec`, `ByteBufCodecs` and `CustomPacketPayload`; `ItemStack.getComponentsPatch`, `remove(DataComponentType)`, `isSameItemSameComponents`; `Player.blockInteractionRange`, `hasInfiniteMaterials`; and five in PF-121 (`playerWillDestroy`, `isPathfindable`, `useWithoutItem`, `getUpdateTag`, `CustomPacketPayload.type`).
- Checked: by script, all versions; a sample of 11 (a) members by hand in 1.20.1, 1.21.8 and 26.3 (for example `MC/world/phys/shapes/Shapes.java`, `MC/world/Containers.java:30`, `MC/resources/RegistryOps.java:31` in 1.20.1)
- Versions: all compared
- Unsettled: whether a same-named member behaves the same. Only other entries answer that. A compile of shared source settles the rest.
- Asked by: batch-002 C2; Cited by: none yet

### PF-119 Which scope-list members were only renamed or moved?
- Fact: 18, all with the same parameters and meaning unless noted.

| Old | New | From |
| --- | --- | --- |
| `Registry.get(id)`, `DefaultedRegistry.get(id)` | `getValue(id)`; `get(id)` stays but returns `Optional<Holder.Reference<T>>` | 1.21.4 |
| `WorldVersion.getDataVersion()` | `dataVersion()` | 1.21.8 |
| `DataVersion.getVersion()` | `version()` | 1.21.8 |
| `IntTag.getAsInt()` | `intValue()` | 1.21.8 |
| `ServerPlayer.serverLevel()` | `level()`, which now returns `ServerLevel` | 1.21.8 |
| `ResourceLocation`: `compareTo`, `fromNamespaceAndPath`, `getNamespace`, `getPath`, `toString`, `tryParse` | the same on `Identifier` | 1.21.11 |
| `ResourceLocationArgument`: `id`, `getId` | the same on `IdentifierArgument` | 1.21.11 |
| `ResourceKey.location()` | `identifier()` | 1.21.11 |
| `ItemUsedOnLocationTrigger.trigger` | same; class moved (PF-117); last parameter widened to `ItemInstance` in 26.1 | 1.21.11, 26.2 |
| `CriteriaTriggers.PLACED_BLOCK` | same; class moved | 26.2 |
| `PushReaction.BLOCK` | `IMMOVEABLE` | 26.3 |

  - `fromNamespaceAndPath` is also absent in vanilla 1.20.1 (PF-123).
- Checked: 1.21.1 vanilla `MC/core/Registry.java:76-79`; 1.21.4 vanilla same file `:76-79, 94`; 1.21.8 vanilla `MC/WorldVersion.java:8`, `MC/world/level/storage/DataVersion.java:3`, `MC/nbt/IntTag.java:86`, `MC/server/level/ServerPlayer.java:1641`; 1.21.11 vanilla `MC/resources/ResourceKey.java:72`; 26.2 vanilla `MC/advancements/triggers/CriteriaTriggers.java:33`; 26.2 and 26.3 vanilla `MC/world/level/material/PushReaction.java`
- Versions: all compared
- Asked by: batch-002 C2; Cited by: none yet

### PF-120 Which scope-list calls and fields changed shape?
- Fact: 19 besides the overrides in PF-121 (four of those are also called, through `super`).

| Member | Change | From |
| --- | --- | --- |
| `ItemInteractionResult.CONSUME`, `SKIP_DEFAULT_BLOCK_INTERACTION` | class gone; `InteractionResult` is used instead | 1.21.4 |
| `CompoundTag.getBoolean`, `getCompound`, `getInt`, `getIntArray`, `getString`; `ListTag.getCompound(int)` | return `Optional`; `getIntOr`, `getCompoundOrEmpty` and the like added | 1.21.8 |
| `CompoundTag.getList(String, int)` | `getList(String)` returning `Optional<ListTag>`; `getListOrEmpty(String)` added | 1.21.8 |
| `CompoundTag.contains(String, int)` | gone; `contains(String)` is in every version | 1.21.8 |
| `CommandSourceStack.hasPermission(int)` | gone; `permissions()` returns a `PermissionSet`, tested by `PermissionCheck.check` | 1.21.11 |
| `Commands.LEVEL_ALL`, `LEVEL_MODERATORS`, `LEVEL_GAMEMASTERS`, `LEVEL_ADMINS`, `LEVEL_OWNERS` | `int` became `PermissionCheck` | 1.21.11 |
| `Level.isClientSide` (the field) | private; the method `isClientSide()` is public in every version | 1.21.11 |
| `Player.displayClientMessage(message, true)` | `sendOverlayMessage(message)` | 26.1 |
| `Player.drop(ItemStack, boolean)` | `drop(ItemStack, boolean, Prediction)` | 26.3 |

- Checked: 1.21.8 vanilla `MC/nbt/CompoundTag.java:277-365`, `MC/nbt/ListTag.java:254`; 1.21.11 vanilla `MC/commands/CommandSourceStack.java:377`, `MC/server/permissions/PermissionCheck.java:11`, `MC/commands/Commands.java:163`, `MC/world/level/Level.java:128, 160`; 26.1 vanilla `MC/world/entity/player/Player.java:1334`; 26.3 vanilla `MC/world/entity/LivingEntity.java:777`
- Versions: all compared
- Asked by: batch-002 C2; Cited by: none yet

### PF-121 Which methods the mod overrides have the same signature in every version?
- Fact:
  - Same everywhere (5): `createBlockStateDefinition`, `getStateForPlacement`, `newBlockEntity`, `getUpdatePacket`, `BlockEntity.setLevel`.
  - Same parameters, public in 1.20.1 and protected from 1.21.1 (12), so an override declared public is valid everywhere: `getShape`, `getCollisionShape`, `getVisualShape`, `getInteractionShape`, `getRenderShape`, `getShadeBrightness`, `getFluidState`, `hasAnalogOutputSignal`, `rotate`, `mirror`, `onPlace`, `tick`.
  - Different only in 1.20.1 (5), and different later (8):

| Method | 1.20.1 | 1.21.1 | Later |
| --- | --- | --- | --- |
| `playerWillDestroy` | returns void | returns `BlockState` | same |
| `isPathfindable` | state, level, position, type | state, type | same |
| `useWithoutItem` | `use(state, level, pos, player, hand, hit)` | state, level, pos, player, hit | same |
| `BlockEntity.getUpdateTag` | no parameter | takes `HolderLookup.Provider` | same |
| `CustomPacketPayload.type` | no such class | returns `Type` | same |
| `useItemOn` | part of `use` | returns `ItemInteractionResult` | 1.21.4: returns `InteractionResult` |
| `updateShape` | state, direction, neighbour state, `LevelAccessor`, pos, neighbour pos | same | 1.21.4: state, `LevelReader`, `ScheduledTickAccess`, pos, direction, neighbour pos, neighbour state, `RandomSource` |
| `getLightBlock` | state, level, pos | same | 1.21.4: state only; 26.1: renamed `getLightDampening` |
| `propagatesSkylightDown` | state, level, pos | same | 1.21.4: state only |
| `onRemove` | state, level, pos, new state, moved | same | 1.21.8: gone; `affectNeighborsAfterRemoval` and `BlockEntity.preRemoveSideEffects` (PF-24) |
| `getAnalogOutputSignal` | state, level, pos | same | 1.21.11: `Direction` added |
| `loadAdditional` | `load(CompoundTag)` | `CompoundTag`, `HolderLookup.Provider` | 1.21.8: `ValueInput` |
| `saveAdditional` | `CompoundTag` | `CompoundTag`, `HolderLookup.Provider` | 1.21.8: `ValueOutput` |

  - Not overridden today, but also changed: `getOcclusionShape` (state only from 1.21.4), `getCloneItemStack` (1.21.1, 1.21.4), `neighborChanged` (1.21.4), `playerDestroy` (`ServerLevel`, `ServerPlayer` from 26.3), `BlockEntity.applyImplicitComponents` (1.21.8), and `codec()`, which a `BaseEntityBlock` must implement from 1.21.1 to 26.2 and which is gone in 26.3. `getBlockSupportShape`, `useShapeForLightOcclusion`, `canBeReplaced`, `attack` and `collectImplicitComponents` keep their parameters.
  - What these methods are asked and when: PF-26 (save and load), PF-28 (update packets), PF-62 and PF-63 (shape and light).
- Checked: 1.20.1 vanilla `MC/world/level/block/state/BlockBehaviour.java:149, 175, 303`; 1.21.4 vanilla same file `:165, 222, 326, 441`; 1.21.8 vanilla same file `:189`, `MC/world/level/block/entity/BlockEntity.java:248`; 1.21.11 vanilla `BlockBehaviour.java:347`; 26.1 vanilla same file `:304`; 26.2 vanilla same file `:124`
- Versions: all compared
- Asked by: batch-002 C3; Cited by: none yet

### PF-122 How does an `ItemStack`'s data differ between 1.20.1 and later?
- Fact:

| | 1.20.1 | 1.21.1, 1.21.4 | 1.21.8 and later |
| --- | --- | --- | --- |
| Extra data | one `CompoundTag`: `getTag`, `setTag`, `hasTag`, `getOrCreateTag` | data components: `getComponents`, `getComponentsPatch`, `has`, `remove` | same |
| Same item and data | `isSameItemSameTags` | `isSameItemSameComponents` | same |
| Save to a tag | `save(CompoundTag)` | `save(provider)`, `save(provider, Tag)`, `saveOptional(provider)` | none; codecs only |
| Load from a tag | `ItemStack.of(CompoundTag)` | `parse(provider, Tag)`, `parseOptional(provider, CompoundTag)` | none; codecs only |
| In a packet | `FriendlyByteBuf.writeItem`, `readItem` | `STREAM_CODEC` on a `RegistryFriendlyByteBuf` | same |

  - In every version: `copy`, `copyWithCount`, `isSameItem`, `matches` (same item, count and data), `isEmpty`, `getMaxStackSize`, and the field `CODEC`.
  - `CODEC` writes different data: `id`, `Count`, `tag` in 1.20.1; `id`, `count`, `components` from 1.21.1. The 1.21.1 codec refuses a count outside 1 to 99; the 1.20.1 one takes any integer. `OPTIONAL_CODEC`, which allows an empty stack, is from 1.21.1.
- Checked: 1.20.1 vanilla `MC/world/item/ItemStack.java:83-90, 173, 281, 444, 471-490`; 1.21.1 vanilla same file `:101-110, 284-290, 390-398, 618`
- Versions: all compared for the declarations; codec contents read in 1.20.1 and 1.21.1 only
- Asked by: batch-002 C4; Cited by: none yet

### PF-123 What else does 1.20.1 lack that the later versions share?
- Fact:
  - Registries in save and load: 1.20.1 passes none. `HolderLookup.Provider` exists there, but not its `createSerializationContext`. `RegistryOps.create(ops, provider)` is in every version. `Level.registryAccess()` too. Methods that gain a provider: PF-26.
  - Resource locations: 1.20.1 has public constructors, `new ResourceLocation(namespace, path)` and `new ResourceLocation(string)`. `fromNamespaceAndPath`, `parse`, `withDefaultNamespace` and `bySeparator` are from 1.21.1, where the constructor is private. `tryParse` and `tryBuild` are in every version (on `Identifier` from 1.21.11). Forge 1.20.1 adds `fromNamespaceAndPath`, `parse`, `withDefaultNamespace` and `bySeparator` to its patched class; vanilla and Fabric 1.20.1 do not have them.
  - Custom payload classes and stream codecs (PF-117).
  - `Player.blockInteractionRange`, `Player.hasInfiniteMaterials`.
  - Java: the checkouts compile 1.20.1 for Java 17, 1.21.1 to 1.21.11 for Java 21, and 26.1 to 26.3 for Java 25.
- Checked: 1.20.1 vanilla `MC/resources/ResourceLocation.java:47-55`, `MC/resources/RegistryOps.java:31`; 1.20.1 Forge `forge/patches/net/minecraft/resources/ResourceLocation.java.patch:48`; 1.21.1 vanilla `MC/resources/ResourceLocation.java:45-79`, `MC/core/HolderLookup.java:38`; `java_version` in each checkout's `gradle/platform.properties`
- Versions: all compared
- Unsettled: changes in the libraries Minecraft ships. One is visible in vanilla's own calls: Authlib's `GameProfile.getName()` and `getId()` are `name()` and `id()` from 1.21.11. Library source would settle the rest.
- Asked by: batch-002 C4; Cited by: none yet

### PF-124 What differs in vanilla Minecraft between 26.1, 26.1.1 and 26.1.2?
- Fact: Apart from import style, and marks that Fabric API leaves in these sources:
  - 26.1 to 26.1.1, three files: the data version (4786 to 4788) and the snapshot protocol number; one corrected condition in the client's social screen (`PlayerEntry`).
  - 26.1.1 to 26.1.2, five files: the data version (4790) and snapshot protocol number; a spectator's attack packet is ignored (`ServerGamePacketListenerImpl.handleAttack`); a tooltip change in `Checkbox` and `AbstractReportScreen`.
  - The release network protocol is 775 in all three.
  - No public or protected declaration differs in vanilla itself. Those that do differ come from Fabric API's access wideners and added interfaces.
  - So the same source compiles against vanilla in all three, and method and field descriptors, which compiled classes refer to, are the same. The only changed constants, which the compiler copies into class files, are the data version and snapshot protocol number in `SharedConstants`.
- Checked: `minecraft/` compared whole; 26.1, 26.1.1 and 26.1.2 vanilla `MC/SharedConstants.java:16-22, 204`, 26.1.2 `MC/server/network/ServerGamePacketListenerImpl.java:1762`
- Versions: 26.1, 26.1.1, 26.1.2
- Unsettled: the comparison is of decompiled source. Data files and assets were not compared, nor the libraries. Running one jar on all three settles it.
- Asked by: batch-002 C5; Cited by: none yet

### PF-125 What differs in Fabric API and NeoForge between 26.1, 26.1.1 and 26.1.2?
- Fact:
  - Fabric API 26.1 to 26.1.1: only the model-loading, renderer and Indigo modules change. One API signature changes, `submitBlockModel` in the block-model submission classes.
  - Fabric API 26.1.1 to 26.1.2: mostly additions. The lookup, command, key-mapping and block-getter modules are identical. In transfer only fluid rendering differs; in networking only mixins (payload id added to a decode error, a cap on initial collection size). A new permission module appears. Outside internal packages the only declarations that changed, deprecation aside, are the class `FabricDataGenerator` and `DataResourceStore.getOrThrow` (now has a default body).
  - NeoForge 26.1 to 26.1.1: the standalone-model classes, `IBlockExtension.getEnchantPowerBonus`, `AttributeTooltipContext.player`.
  - NeoForge 26.1.1 to 26.1.2: 66 public or protected declarations changed or gone, and others newly deprecated. Among the 66: `BlockEvent.BreakEvent` (now `BreakBlockEvent`, PF-54), and the `DeferredRegister` methods that took a `Properties` object rather than a supplier (`registerBlock`, `registerSimpleBlock`, `registerItem`, `registerSimpleItem`, `registerSimpleBlockItem`). No item `ResourceHandler` or transaction signature changes or goes; `SnapshotJournal` gains `isInTransaction`.
  - Type-checking today's mod modules: the Fabric module and common code of 26.1 and of 26.1.2 have no new errors on any of the three. The NeoForge module of 26.1 fails on 26.1.2 at those two points, `registerBlock` and `BreakEvent`. That of 26.1.2 fails on 26.1 and 26.1.1 at `BreakBlockEvent` only.
  - A compiled class that refers to a missing method or class fails when it is reached, so the same holds for class files: Fabric and common code can be shared as far as source shows; NeoForge code can be shared between 26.1 and 26.1.1, and with 26.1.2 only where it avoids the changed declarations.
- Checked: `fabric-api/` and `neoforge/net/` compared whole; 26.1.1 NeoForge `N/common/CommonHooks.java:578`, `N/registries/DeferredRegister.java:433`; 26.1.2 NeoForge `N/common/CommonHooks.java:601`, `N/event/level/block/BreakBlockEvent.java`, `N/transfer/transaction/SnapshotJournal.java`
- Versions: 26.1, 26.1.1, 26.1.2
- Unsettled: the FML loader and event bus source is absent, so whether one jar is accepted by all three, and whether those parts changed, is open. Only the compiled builds were compared; other NeoForge and Fabric API builds for the same Minecraft versions may differ. Loading one jar on each settles it.
- Asked by: batch-002 C5; Cited by: none yet

### PF-126 Do Forge and NeoForge change the source signature of any scope-list member?
- Fact: None is removed, renamed or given other parameters, another return type or narrower access. The common source of each version type-checks without new errors against vanilla and against that version's Forge and NeoForge patched Minecraft. What they change:
  - Marked deprecated: `BlockState.getLightEmission()` and `BlockState.rotate(Rotation)`, all Forge and NeoForge versions; `BuiltInRegistries.BLOCK`, `ITEM`, `BLOCK_ENTITY_TYPE` and `SOUND_EVENT`, Forge 1.20.1.
  - Overloads added: `BlockState.getLightEmission(level, pos)`, `BlockState.rotate(level, pos, rotation)` and the same on `Block`; on NeoForge `ItemStack.has` and `remove` taking a supplier, `ValueOutput.store(CompoundTag)`, and from 26.1 `ItemStack.matches` and `isSameItemSameComponents` against an `ItemStackTemplate`; on Forge 1.20.1 an `ItemStack` constructor with a tag.
  - Moved only: `ItemStack.getMaxStackSize` (NeoForge 26.1 on) and `Player.drop` (NeoForge 26.3) are declared again in the subclass.
  - The reverse can fail: source that uses a loader addition does not compile against vanilla, for example `fromNamespaceAndPath` on Forge 1.20.1 (PF-123).
- Checked: every scope-list name in every `minecraft-patched/` directory by script; patch files for scope classes that are patched but not kept there (such as `BlockItem`, `CompoundTag`, `ResourceKey`), added and removed declarations only
- Versions: Forge 1.20.1 to 1.21.11, NeoForge 1.21.1 to 26.3
- Unsettled: an added overload could make a call with a null or lambda argument ambiguous; none of today's calls is.
- Asked by: batch-002 C6; Cited by: none yet
