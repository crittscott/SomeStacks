# Platform notes

Facts about how Minecraft 1.21.11, its loaders, and the build's libraries behave, learned the hard way. General rules belong in `CLAUDE.md` and `dev/code-conventions.md`; this file holds what is true only of a particular platform. Nothing here is about one mod: facts only this mod depends on, such as the behavior of mods it integrates with, are in `dev/mod/mod-platform-notes.md`.

modkit renders this file for this checkout's Minecraft version; do not edit it here. Record a new general fact under "For modkit" in `dev/mod/mod-platform-notes.md`, and the owner moves it into modkit.

Every fact is scoped to the version it was learned on unless it says otherwise. Do not assume it holds on another version; check it when porting.

Each fact ends with how it is known:

- **[tested]**: a build, gametest, or in-game check depended on it.
- **[source]**: read from published source (Fabric API, a library, a JVM spec).
- **[recalled]**: from memory, unconfirmed. Treat as a hypothesis.

Upgrade the mark when a build or test settles a fact, and correct or delete a fact that turns out wrong.

## Minecraft

### Rendering

- 1.20.1 and 1.21.1 draw items immediately and have no use for item render state code; 1.21.4 and later use it. [tested on 1.20.1]
- 1.20.1: the render pose holds the view rotation `V = Rx(pitch) Ry(yaw + 180)`, and `cameraOrientation` is `Ry(-yaw) Rx(pitch)`. The true inverse of `V` is `cameraOrientation * Ry(180)`; without the 180 degree turn, pitch doubles instead of canceling. [tested in game; the matrices themselves are recalled]
- The view convention differs by version, so derive what each version's pose holds instead of copying a fix. 1.21.1, 1.21.4, and 1.21.8 pass `cameraOrientation`; 1.21.11 and later have been treated as world-space poses. [recalled]
- `PoseStack.mulPose(Quaternionf)` multiplies the pose by the quaternion without modifying it, so one quaternion can be shared across draws. [recalled]
- `ItemColor` is asked once per tinted quad, and `item/generated` makes a quad for each edge pixel run, so a tint callback can run dozens of times per item per frame. [recalled]

### Interaction and items

- 1.20.1: `Player.mayUseItemAt(pos, face, stack)` tests the block at `pos.relative(face.getOpposite())`. Callers pass the position next to the clicked block: `clicked.relative(face)`. [tested]
- 1.21.1: `Player.mayUseItemAt(pos, face, stack)` is true when `abilities.mayBuild`, and otherwise tests the stack's `can_place_on` component (`DataComponents.CAN_PLACE_ON`, an `AdventureModePredicate` of `BlockPredicate`s) against the block at `pos.relative(face.getOpposite())`. [recalled]
- 1.20.1: `ServerPlayer.canHarmPlayer` already includes the server's PvP setting. [tested]
- 1.20.1: the server swings the arm when the interaction result is `SUCCESS`, not `CONSUME`. Server paths return `CONSUME`. [recalled]
- `ItemStack.useOn` awards `Stats.ITEM_USED`, and `ServerPlayerGameMode.useItemOn` fires `ITEM_USED_ON_BLOCK`. A cancelled click event returns before both, so a handler that takes over must award them itself. [recalled]
- 1.21.1: `Block.playerWillDestroy(Level, BlockPos, BlockState, Player)` returns `BlockState` and runs on both sides before a player's break removes the block, reached from `ServerPlayerGameMode.destroyBlock(BlockPos)` (Forge/NeoForge through `onDestroyedByPlayer`). Explosions, commands, and `Level.destroyBlock` never call it. [recalled]
- `LivingEntity.heal` is called without a health check by some vanilla code, for example horse regeneration. [recalled]
- 1.21.1: `Minecraft.startUseItem` acts only when `!gameMode.isDestroying()` and walks the hands only when `!player.isHandsBusy()` (true while steering a boat); a `HEAD` injection runs before both gates. It reaches `MultiPlayerGameMode.useItem`, where Fabric fires `UseItemCallback`, only for a nonempty hand. [recalled]
- `Player` overrides `LivingEntity.actuallyHurt` without calling super, so an injection on `LivingEntity` misses players. [tested]
- `dropCustomDeathLoot` and the loot table drop run only inside the `shouldDropLoot() && doMobLoot` gate in `dropAllDeathLoot`. A drop rolled by mod code is not covered by that gate. [tested]
- `LivingEntity.hurt` returns false on the client before `actuallyHurt`, and the client's trade menu uses `ClientSideMerchant`, not an `AbstractVillager`. [recalled]
- `ItemStack.isSameItemSameTags` is the 1.20.1 name; later versions need the component equivalent. [tested on 1.20.1]
- The name of `DamageSource.isDirect` appears to differ between release lines. [recalled]
- 1.21.8: `ServerPlayer` implements `WaypointTransmitter`, so inside a `ServerPlayer` subclass the simple name `Connection` resolves to the inherited `WaypointTransmitter.Connection`, not the imported `net.minecraft.network.Connection`; qualify it. [compiled: Forge gametest error]

### Data and block entities

- 1.21.x and later: the client ignores a block-entity data packet whose tag is empty (vanilla's handler and NeoForge's `onDataPacket` both check `isEmpty`), so state that clears to "save nothing" must still put something in the update tag or clients keep the old state. 1.20.1 behaves the same: an empty update tag reaches its client as no tag, which the client skips. [recalled; a fix relying on it tested in game on 1.21.1/1.21.4]
- 1.21.1: container items keep their contents in `DataComponents.CONTAINER` and books their pages in `WRITABLE_BOOK_CONTENT`/`WRITTEN_BOOK_CONTENT`; vanilla item models do not read them (a bundle's model reads `BUNDLE_CONTENTS`). `ItemStack.remove(type)` on a copy leaves a stack that still encodes and decodes through `ItemStack.CODEC`. [recalled]
- 1.20.1: `BlockItem` merges a stack's `BlockEntityTag` into the block entity and calls `load`, and heads are not an op-only block entity. A creative player needs no operator rights to supply that NBT, so a `load` that keeps a whole compound stores and rebroadcasts whatever was sent. [recalled]
- 1.21.11: Minecraft's own classes are null-annotated for NullAway: `LivingEntity.getAttribute` and `ItemStack.get` for a component are declared nullable, so a GameTest fixture that requires the result asserts it first, and `Identifier.equals` declares its argument non-null, so a possibly absent identifier is compared through `Objects.equals`. [compiled: NullAway diagnostics]
- 1.21.11: `PackMetadataSection` is `(Component description, InclusiveRange<PackFormat> supportedFormats)`, `SharedConstants.getCurrentVersion().packVersion(PackType)` returns a `PackFormat` with `major()`/`minor()`, and `PackMetadataSection.SERVER_TYPE` is a `MetadataSectionType` record carrying the section name (`pack`) and the data-pack codec, which writes `min_format`/`max_format`. [recalled; `packVersion(...).major()/minor()` compiled on 1.21.11]
- A non-special recipe needs an unlock advancement, or `doLimitedCrafting` blocks it and the recipe book never offers it. The path is `data/<ns>/advancements/recipes/...` on 1.20.1 and uses the `advancement` directory on later versions. [tested on 1.20.1]

### Deprecations retained

- 1.21.11: `Mth.getSeed(Vec3i)`, `Enchantment.isSupportedItem`, the `RegistryFriendlyByteBuf(ByteBuf, RegistryAccess)` constructor, `AgeableMobRenderer`, and `Item.appendHoverText` are deprecated on common's compile classpath, and each still compiles for every loader of this checkout. [compiled: deprecation warnings]
- 1.21.11: vanilla's age-swapping mob renderers still extend `AgeableMobRenderer`, which holds their separate adult and baby models, and `Item.appendHoverText` still adds an item's own tooltip lines. [recalled]

### Commands

- 1.20.1: a distant command spawn can return true from `tryAddFreshEntityWithPassengers` while an immediate `getEntity(UUID)` does not return that entity. Treating this lookup as an insertion failure discards accepted distant spawns. [tested in game: fixed-distance cutoff in authoring grids; diagnostic confirmed this branch]
- Brigadier evaluates `requires` at parse time for each execution, but the client's copy of the tree is only resent on login, reload, and permission change, not on `/gamemode`. Mutable state in `requires` gives stale tab completion. [recalled]
- `StringArgumentType.word()` stops at `:`, and `FloatArgumentType` accepts a dot only, whatever the locale. [recalled]

### Text

- `Component.translatable` sends only the key, and the receiver resolves it. A client without the mod sees the raw key; use `translatableWithFallback`. [tested]
- Lang files may not be available on a dedicated server under Forge, so resolving a lang key at reload time can yield the raw key. [recalled]


## Fabric

- `ServerLivingEntityEvents.MOB_CONVERSION` fires only from `Mob.convertTo`. On 1.20.1 villager-to-witch and pig-to-zombified-piglin lightning conversions, and the mooshroom shear, build the new mob by hand and need their own hook. The villager path ends in `addFreshEntityWithPassengers`, the pig path in `addFreshEntity`. [tested]
- `ClientPacketListener`'s send-command methods are injected and run through the client dispatcher, so calling `sendCommand` from a client command recurses without end. To reach the server from a client command, throw one of the two exception types Fabric forwards, such as `BUILT_IN_EXCEPTIONS.dispatcherParseException()`. [source]
- Fabric API's client-command merge (`ClientCommandInternals.copyChildren`, all versions through 26.x) adds each copied node to the received server tree before copying its children. When the server also sends that root literal, Brigadier's same-name merge keeps the server node and the client subtree is attached to a discarded copy, so chat parsing and completion lack it while execution through Fabric's own dispatcher is unaffected. Add whole client trees to `ClientPacketListener.getCommands()` after `handleCommands` instead. [source]
- `UseEntityCallback` fires for both the positioned and the plain interaction packet. [source]
- The use callbacks fire before vanilla's spectator check. [recalled]
- Fabric API loads mod language files on the server, so `Language.getInstance()` can supply fallback text there. [source]
- `ServerLifecycleEvents.SYNC_DATA_PACK_CONTENTS` is the counterpart of Forge's `OnDatapackSyncEvent` and fires per player on reload; `END_DATA_PACK_RELOAD` is the once-per-reload signal. [tested]
- `getAttachedOrCreate` on a persistent attachment makes a read write to the save. Use `getAttached` for reads. [tested]
- For a tracking broadcast, build one packet with `ServerPlayNetworking.createS2CPacket` and send it with `ServerChunkCache.broadcastAndSend`, the mechanism Forge's `TRACKING_ENTITY_AND_SELF` uses. [tested on earlier versions]
- 1.21.1: `ServerPlayNetworking.createS2CPacket(CustomPacketPayload)` wraps a registered payload in one vanilla packet that `PlayerList.broadcastAll` can send to everyone; the payload is still encoded per connection by the pipeline. [recalled]
- 1.21.11: the tracking-and-self send is `ServerChunkCache.sendToTrackingPlayersAndSelf(Entity, Packet)`; 26.1.2 has no `broadcastAndSend`, and the 1.21.11 name is carried from there. [recalled]
- 1.21.11: `EntityTrackingEvents.START_TRACKING` fires at the tail of `ServerEntity.addPairing` (fabric-networking-api-v1 `ServerEntityMixin`, `@At("TAIL")`), after the entity's spawn packet is sent, so a packet about the entity sent from it reaches a client that already has the entity. `STOP_TRACKING` fires at the head of `removePairing`. [source]
- 1.21.11: Fabric API's `LootTableEvents.MODIFY_DROPS` runs after any loot table rolls its drops, with the table, the `LootContext`, and the mutable drop list, so one listener can change chosen stacks of a finished roll instead of adding a function to every pool. [recalled]
- `ClientPlayConnectionEvents.JOIN` passes the live `ClientPacketListener`; use it instead of looking one up. [tested]
- 1.21.1: a play-phase `ClientPlayNetworking` receiver's context supplies `player()`, the local player. [recalled]
- A login query reply can carry a version, which distinguishes a version mismatch from a missing mod. [tested]
- 1.21.11: the Fabric API of this checkout deprecates `AttachmentRegistry.builder()`, which still registers a persistent attachment. [deprecation: compiled; the registration is tested by the persistence GameTests]


## Forge

- 1.21.1: The JVM verifier loads a client class such as `LocalPlayer` when a method passes it where a supertype such as `Player` is expected. If that call sits in a lambda inside a class that the server loads, the dedicated server fails with "invalid dist DEDICATED_SERVER", even when `DistExecutor` guards the call. Put the call in a separate class. [tested: Forge `runGameTestServer` crash]
- 1.20.1: `LivingDropsEvent` fires after the loot gate in `dropAllDeathLoot`, whatever `doMobLoot` says, because it also carries equipment drops. A listener must check the game rule itself. [tested]
- 1.20.1: `LivingDamageEvent` fires from both `actuallyHurt` implementations. `LivingHealEvent` fires before the heal. [tested]
- 1.20.1: `ForgeEventFactory.onLivingConvert` is patched into the hand-built lightning conversions, so `LivingConversionEvent` covers them. [tested]
- 1.20.1: `TradeWithVillagerEvent` is posted from `AbstractVillager.notifyTrade`. [tested]
- 1.20.1: `onPlayerDestroyItem` is called from `Player.interactOn` and similar callers, not `hurtAndBreak`. A cancelled interaction that breaks a tool must call it itself. [tested]
- 1.20.1: `RightClickBlock` fires before vanilla's spectator check; so does `EntityInteractSpecific`. [recalled]
- 1.20.1: `EntityInteractSpecific` fires before an armor stand's own `interactAt`. [tested]
- 1.20.1: `getPersistentData` has no non-creating read. [recalled]
- 1.20.1: `SimpleChannel` prepends a one-byte handler index to the encoded body, which counts against the vanilla packet limit. `IndexedMessageCodec.consume` validates packet direction before decoding. [settled during review; not re-verified]
- 1.20.1: a loot modifier is the normal way to change existing loot, because Forge has no way to add a function to an existing pool. [recalled]
- 1.20.1: `AddLayers.getRenderer` casts generically and throws `ClassCastException` for non-living renderers. Walk `EntityRenderDispatcher.renderers`, widened by an access widener, instead. [tested]
- There is no Forge `FakePlayer` after 1.20.1.
- 1.21.11: Forge fires `onPlayerDestroyItem` from `hurtAndBreak`, so a tool worn out by mod code needs no separate report, while a stack emptied by `ItemStack.consume` does; report that one through `ForgeEventFactory.onPlayerDestroyItem(Player, ItemStack, InteractionHand)`. [recalled; Forge gametests depend on it]
- 1.21.1 (Forge 52): `SimpleChannel.send(payload, PacketDistributor.ALL.noArg())` sends one packet to every player. [recalled; the same call compiled on a 1.21.3 waypoint]
- 1.21.11: `GameTestHelper.makeMockServerPlayerInLevel` is marked for removal on the Forge GameTest classpath; with no Forge `FakePlayer`, it is the server player Forge GameTests can create. [compiled: removal warnings]
- 1.21.11: `EntityRenderersEvent.AddLayers.getModelTypes()` lists the player-model types that have player and mannequin renderers, so `getPlayerRenderer` and `getMannequinRenderer` for a listed type are non-null although declared nullable. [recalled]


## NeoForge

- 1.21.1: `PacketDistributor.sendToAllPlayers(payload)` builds one clientbound packet and broadcasts it to the current server's players. [recalled; the call compiled on a 1.21.3 waypoint]
- 1.21.1 Forge and NeoForge: a listener without `receiveCanceled = true` is skipped once an earlier listener cancels the event; `addListener(priority, receiveCanceled, eventClass, consumer)` and `unregister(consumer)` add and remove a temporary listener. A canceled client `RightClickBlock` still lets vanilla send the block-use packet. [recalled]
- NeoForge 1.21.11: `EntityRenderersEvent.AddLayers.getSkins()` and `getEntityTypes()` list the keys of the event's renderer maps, so `getPlayerRenderer`, `getMannequinRenderer` and `getRenderer` for a listed key are non-null although declared nullable. [recalled]


## Mixin

- In a multi-target `@Mixin({A.class, B.class})`, every injection must exist on every target. A method only `A` declares fails at launch, so split the class. [reasoned, not run]
- An injector with a method list counts matches across the list, so a name absent on one loader does not fail `defaultRequire: 1` while another name matches. [tested]
- `@Pseudo` tolerates a missing target class only, not a missing method in a class that exists. [recalled]
- A Mixin config's package may hold only Mixins. [tested]
- `require`, not `@Pseudo`, decides what a miss does. A config with `required: false` and `defaultRequire: 0` lets an optional integration degrade to nothing. [tested]


## Architectury and Loom

- Common Mixins compile in `common/src/main/java` and need their own refmap, named by `loom.mixin.defaultRefmapName` in common and by the `refmap` key in the common Mixin config: Fabric resolves them against intermediary names, and the Fabric module's refmap covers only Mixins compiled there. Forge and NeoForge run on Mojang names, so their jars exclude that refmap and their dev runs set `mixin.env.disableRefMap`. A wrong refmap surfaces only at runtime, so check a production-jar launch after changing this. [recalled; the 1.21.11 build files implement it, production-jar launch not checked here]
- `@ExpectPlatform` needs a per-loader class, so its one-line forwarding is forced. [tested]
- Forge and NeoForge receive the Fabric access widener converted to an access transformer at remap time; one file serves every loader. [tested] Loom's `forge { convertAccessWideners = true; extraAccessWideners.add <widener name> }` does the conversion by filling `remapJar`'s `atAccessWideners`; NeoForge sets `atAccessWideners` directly because whether its extension has the same switches is unknown. [recalled]


## Libraries

- 1.21.11: NullAway 0.14.4 runs under Error Prone 2.53.0 on JDK 21 with `AnnotatedPackages=<the mod's package>`, `AcknowledgeRestrictiveAnnotations=true`, and `CheckContracts=true`, checking production and GameTest sources against JSpecify `@Nullable`. [tested: Analyze before the NullAway carry]
- 1.21.11: JetBrains `@Contract("null -> false")` is on common's compile classpath without a new dependency, and with `CheckContracts` NullAway checks the predicate and narrows its argument at callers. [recalled from 1.20.1 and 1.21.1, where it was tested]
- 1.21.11: `Identifier` keeps its namespace and path in private final `String` fields, so fixed IDs held in enums have immutable state despite lacking Error Prone's `@Immutable`. [recalled]
- Maven `VersionRange` reads a bare version as a soft recommendation that matches everything, so it is not a drop-in reader for data where a bare version means an exact one. [recalled]
- 1.21.11: the night-config on the Fabric classpath deprecates `UnmodifiableConfig.valueMap()`; it still returns the table's key-value view. [deprecation: compiled; the view is recalled]

