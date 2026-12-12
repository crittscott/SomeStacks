# Some Stacks platform notes

Additional evidence recorded in this checkout. Each evidence mark retains its original scope; it does not establish verification on another version.

### Data and block entities

- 1.21.x and later: the client ignores a block-entity data packet whose tag is empty (vanilla's handler and NeoForge's `onDataPacket` both check `isEmpty`), so state that clears to "save nothing" must still put something in the update tag or clients keep the old state. 1.20.1 behaves the same: an empty update tag reaches its client as no tag, which the client skips. [recalled; head-shearing fix tested in game on 1.21.1/1.21.4]
- 1.21.1: container items keep their contents in `DataComponents.CONTAINER` and books their pages in `WRITABLE_BOOK_CONTENT`/`WRITTEN_BOOK_CONTENT`; vanilla item models do not read them (a bundle's model reads `BUNDLE_CONTENTS`). `ItemStack.remove(type)` on a copy leaves a stack that still encodes and decodes through `ItemStack.CODEC`. [recalled]
- 1.20.1: `BlockItem` merges a stack's `BlockEntityTag` into the block entity and calls `load`, and heads are not an op-only block entity. A creative player needs no operator rights to supply that NBT, so a `load` that keeps a whole compound stores and rebroadcasts whatever was sent. [recalled]
- 26.1: `PackMetadataSection` is a record of a description `Component` and an `InclusiveRange<PackFormat>` of supported formats, encoded per pack type through `PackMetadataSection.SERVER_TYPE` (a `MetadataSectionType` with `name()` "pack" and `codec()`), which writes `min_format`/`max_format`. [recalled]
- A non-special recipe needs an unlock advancement, or `doLimitedCrafting` blocks it and the recipe book never offers it. The path is `data/<ns>/advancements/recipes/...` on 1.20.1 and uses the `advancement` directory on later versions. [tested on 1.20.1]

### Block interaction

- 26.1: `ServerGamePacketListenerImpl.handleUseItemOn` calls `ServerPlayerGameMode.useItemOn` only when `ServerLevel.mayInteract(player, pos)` holds (world border and spawn protection), and `useItemOn` returns for a spectator before the block's `useItemOn`/`useWithoutItem` run; NeoForge `RightClickBlock` and Fabric `UseBlockCallback` fire ahead of that spectator check. So a stack block's use methods never see a spectator or a protected position, while the loader-event gesture path must check both itself. GameTests that call `ServerPlayerGameMode.useItemOn` directly skip the `mayInteract` step. [recalled, not confirmed for 26.1; settled for 1.20.1 in its Reinvention review answer 2; Fabric's `UseBlockCallback` javadoc, Fabric API `26.1` branch, says it is hooked in before the spectator check]
- 26.1: an Adventure-mode player's item `useOn` is refused unless the item's `can_place_on` allows the clicked block, so a sneaking torch click that the mod declines does not place the torch. `Player.mayBuild()` is false in Adventure mode. [recalled, not confirmed for 26.1]
- 26.1: `Block.UPDATE_LIMIT` (512) is the neighbor-update recursion depth `Level.setBlock(pos, state, flags)` passes to `markAndNotifyBlock`. [recalled, not confirmed for 26.1; compiled in 1.20.1 and 1.21.1]
- 26.1 NeoForge: after the server `RightClickBlock` (when not canceled, and past the spectator check), `ServerPlayerGameMode.useItemOn` runs the held stack's `onItemUseFirst(ItemStack, UseOnContext)` unless the event's `useItem` is denied, and returns its result if it is not `PASS`; only then come the block's `useItemOn`/`useWithoutItem` (skipped when `useBlock` is denied, or when sneaking with an item in either hand) and the item's `useOn`. Fabric has no such hook: the server `UseBlockCallback` listeners run first, then the block's use, then the item's. [recalled, not confirmed for 26.1; the 1.20.1 order was read from Forge 47.4.0 sources; the `UseFirstChecks` GameTests exercise the use-first order on NeoForge]

### Commands

- 1.20.1: a distant command spawn can return true from `tryAddFreshEntityWithPassengers` while an immediate `getEntity(UUID)` does not return that entity. Treating this lookup as an insertion failure discards accepted distant spawns. [tested in game: fixed-distance cutoff in Minecraft and Animania authoring grids; diagnostic confirmed this branch]
- Brigadier evaluates `requires` at parse time for each execution, but the client's copy of the tree is only resent on login, reload, and permission change, not on `/gamemode`. Mutable state in `requires` gives stale tab completion. [recalled]
- `StringArgumentType.word()` stops at `:`, and `FloatArgumentType` accepts a dot only, whatever the locale. [recalled]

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
- 1.21.1 (Forge 52): `SimpleChannel.send(payload, PacketDistributor.ALL.noArg())` sends one packet to every player. [recalled; the same call compiled in this project's 1.21.3 waypoint]

## NeoForge

- 26.1 NeoForge: a config registered as `ModConfig.Type.SERVER` without a file name is written to `<game>/config/<modid>-server.toml` (`FMLPaths.CONFIGDIR`), not `<world>/serverconfig/`, where `somestacks-server.toml` there overrides it per world. [recalled for 26.1; observed on 1.21.1]
- 1.21.1: `PacketDistributor.sendToAllPlayers(payload)` builds one clientbound packet and broadcasts it to the current server's players. [recalled; the call compiled in this project's 1.21.3 waypoint]
- 1.21.1 Forge 52 and NeoForge: a listener without `receiveCanceled = true` is skipped once an earlier listener cancels the event; `addListener(priority, receiveCanceled, eventClass, consumer)` and `unregister(consumer)` add and remove a temporary listener. A canceled client `RightClickBlock` still lets vanilla send the block-use packet. [recalled]

- 26.1 NeoForge: `ServerPlayerGameMode.useItem` posts the server `PlayerInteractEvent.RightClickItem`, and a canceled event returns without calling `Item.use`. A canceled client `RightClickItem` may still send `ServerboundUseItemPacket`. [recalled for 26.1; `claimedAirCycleSpendsNoHeldItem` covers the server half; the owner verifies the client half in game with a snowball]

## Fabric

- `ServerLivingEntityEvents.MOB_CONVERSION` fires only from `Mob.convertTo`. On 1.20.1 villager-to-witch and pig-to-zombified-piglin lightning conversions, and the mooshroom shear, build the new mob by hand and need their own hook. The villager path ends in `addFreshEntityWithPassengers`, the pig path in `addFreshEntity`. [tested]
- `ClientPacketListener`'s send-command methods are injected and run through the client dispatcher, so calling `sendCommand` from a client command recurses without end. To reach the server from a client command, throw one of the two exception types Fabric forwards, such as `BUILT_IN_EXCEPTIONS.dispatcherParseException()`. [source]
- Fabric API's client-command merge (`ClientCommandInternals.copyChildren`, all versions through 26.x) adds each copied node to the received server tree before copying its children. When the server also sends that root literal, Brigadier's same-name merge keeps the server node and the client subtree is attached to a discarded copy, so chat parsing and completion lack it while execution through Fabric's own dispatcher is unaffected. Add whole client trees to `ClientPacketListener.getCommands()` after `handleCommands` instead. [source]
- `UseEntityCallback` fires for both the positioned and the plain interaction packet. [source]
- The use callbacks fire before vanilla's spectator check. [recalled]
- Fabric API loads mod language files on the server, so `Language.getInstance()` can supply fallback text there. [source]
- `ServerLifecycleEvents.SYNC_DATA_PACK_CONTENTS` is the counterpart of Forge's `OnDatapackSyncEvent` and fires per player on reload; `END_DATA_PACK_RELOAD` is the once-per-reload signal. [tested]
- `getAttachedOrCreate` on a persistent attachment makes a read write to the save. Use `getAttached` for reads. [tested]
- For a tracking broadcast, build one packet with `ServerPlayNetworking.createS2CPacket` and send it with `ServerChunkCache.broadcastAndSend`, the mechanism Forge's `TRACKING_ENTITY_AND_SELF` uses. [tested]
- 1.21.1: `ServerPlayNetworking.createS2CPacket(CustomPacketPayload)` wraps a registered payload in one vanilla packet that `PlayerList.broadcastAll` can send to everyone; the payload is still encoded per connection by the pipeline. [recalled]
- `ClientPlayConnectionEvents.JOIN` passes the live `ClientPacketListener`; use it instead of looking one up. [tested]
- 1.21.1: a play-phase `ClientPlayNetworking` receiver's context supplies `player()`, the local player. [recalled]
- A login query reply can carry a version, which distinguishes a version mismatch from a missing mod. [tested]
- Client gametests (`fabric-client-gametest-api-v1`): classes implementing `FabricClientGameTest` are listed under the `fabric-client-gametest` entrypoint and run in turn when the client starts with `-Dfabric.client.gametest`. `ClientGameTestContext` offers `worldBuilder()` (singleplayer worlds, and `createServer()` for a dedicated server the client `connect()`s to), `waitTick(s)`, `waitFor`, `waitForScreen`, `setScreen`, `runOnClient`/`computeOnClient`, `getInput()`, and `takeScreenshot(name)` returning the saved file. A singleplayer context's `getWorldSave().open()` reopens the world after `close()`. [recalled]
- `FabricCreativeInventoryScreen.setSelectedItemGroup` switches the creative screen's tab from code. [recalled]
- 1.21.1 (Fabric API 1.21.1 branch): `ServerConfigurationNetworking.getSendable(handler)` and `ClientConfigurationNetworking.getSendable()` return every channel id the peer declared, unfiltered by this side's payload registry (`AbstractChanneledNetworkAddon.registerChannel` adds each declared id, capped only by count and name length), so a peer's `somestacks:protocol_<N>` marker is visible even when this side registers a different one. The client `getSendable`/`canSend`/`getSender` throw outside the configuration phase. [source]
- 26.1: the handshake is the configuration-phase marker channel `somestacks:protocol_<N>`, and both refusal sites read the peer's channels through `ServerConfigurationNetworking.getSendable(handler)` and `ClientConfigurationNetworking.getSendable()`. Both return `Set<Identifier>` (the channels the peer declared it can receive), as do the `canSend` overloads taking an `Identifier` or a payload type. The client method throws `IllegalStateException` outside the configuration phase, whatever the `canSend` javadoc says; the server method takes a `ServerConfigurationPacketListenerImpl`, so it is reachable only for a connection in configuration, and has no explicit throw. The mod calls them during `ServerConfigurationConnectionEvents.CONFIGURE` and `ClientConfigurationConnectionEvents.START`, both in the configuration phase. That `getSendable` stays unfiltered by this side's registry, as in 1.21.1, is [recalled]. [source, Fabric API `26.1` branch: `fabric-networking-api-v1/src/main/java/net/fabricmc/fabric/api/networking/v1/ServerConfigurationNetworking.java`, `.../src/client/java/net/fabricmc/fabric/api/client/networking/v1/ClientConfigurationNetworking.java`]
- 26.1 (Fabric API `26.1` branch, `fabric-events-interaction-v0`): the client fires `UseBlockCallback` from `MultiPlayerGameModeMixin.interactBlock` (an injection into vanilla `MultiPlayerGameMode.useItemOn` before `startPrediction`), after returning early for a spectator. A non-`PASS` result ends vanilla's handling and becomes the return value; when `result.consumesAction()` it first sends the block-use packet through `startPrediction`, so a block click an earlier client listener takes with `SUCCESS` still reaches the server, while `FAIL` sends nothing. The `UseBlockCallback` invoker returns the first result that is not `PASS`, so later listeners do not run. That `InteractionResult.Fail.consumesAction()` is false is [recalled]. [source, Fabric API `26.1` branch: `fabric-events-interaction-v0/src/client/java/net/fabricmc/fabric/mixin/event/interaction/client/MultiPlayerGameModeMixin.java`, `.../src/main/java/net/fabricmc/fabric/api/event/player/UseBlockCallback.java`]

## Architectury and Loom

- 26.1: Minecraft ships unobfuscated and the build applies `dev.architectury.loom-no-remap`, so no Mixin config (common, Fabric, or Forge-family) names a `refmap` and no refmap is generated; every loader resolves Mixin targets by the Mojang names the code is written in. [source: active build scripts and Mixin configs; owner reports successful builds]
- `@ExpectPlatform` needs a per-loader class, so its one-line forwarding is forced. [tested]
- 26.1: the no-remap build uses one common access widener. Fabric injects it into `shadowJar` with `loom.injectAccessWidener`; Forge and NeoForge convert it on their Shadow tasks through `loom.getForge().convertAccessWideners` and `loom.getNeoForge().convertAccessWideners`. There is no `remapJar` task. [source: active loader build scripts; owner reports successful builds, production rules not independently inspected]
- GeckoLib publishes no common artifact for 1.20.1. Common compiles against the Fabric artifact with `modCompileOnly`. Only `GeoRenderEvent` differs by loader. [tested]

## Libraries and other mods

- Maven `VersionRange` reads a bare version as a soft recommendation that matches everything, so it is not a drop-in reader for data where a bare version means an exact one. [recalled]
- GeckoLib's 26.1 branch: `GeoEntityRenderer.createRenderState(entity, partialTick)` is `@ApiStatus.Internal` and final, but not marked for removal. [source]
- Twilight Forest's `AbstractTrophyBlock.use` always consumes the click, so an item's `useOn` never runs on a trophy unless the player sneaks. [recalled]
- GeckoLib 5.4 runs `PerBoneRender` tasks after `RenderUtil.transformToBone`, which ends at the bone's pivot; GeckoLib 5.2 gave them the bone's frame at the model origin. A pose set in a renderer's `preRenderPass` (such as a model scale) is included. [GeckoLib source; tested on 1.21.11]

## For modkit

- 26.1: `ValueInput.lookup()` is deprecated on common's compile classpath and NeoForge 26.1's `Blocks.registerBlock(String, Function, Properties)` overload is marked for removal; each is retained with a local suppression (`StackBlockEntity`, `NeoForgeRegistry`). [recalled for 26.1]
- 26.1: Fabric API `FakePlayer.get(ServerLevel, GameProfile)` caches one fake player per level and profile, and its connection drops packets; the call is in `FabricEditAuthority`. [recalled for 26.1]
- 26.1 NeoForge: `ServerAboutToStartEvent` is posted after SERVER configs load, so it cannot migrate a config before it is read. [recalled for 26.1]
- 26.1: `BlockEntity.loadWithComponents(ValueInput)` is final and replaces the component map outside `loadAdditional`; the Fabric client-update mixin injects at its head and the mod does not override it. [recalled for 26.1]
- 26.1: `SimpleJsonResourceReloadListener<T>` takes a codec (`ExtraCodecs.JSON` for raw JSON) and a `FileToIdConverter.json(directory)`; `BarTextureStore` extends it. [recalled for 26.1]
- 26.1: `Minecraft.startUseItem` dereferences `gameMode` and `player` as its first statements, so both are non-null at a `HEAD` injection; `MinecraftMixin` relies on it. [recalled for 26.1]
- 26.1: `Level.setBlock(pos, state, flags)` returns false and changes nothing when `pos` is outside build height. [recalled for 26.1]
- 26.1 NeoForge: `EventHooks.onBlockPlace(Entity, BlockSnapshot, Direction)` takes the clicked face, as vanilla `BlockItem` passes `UseOnContext.getClickedFace()`, and resolves `EntityPlaceEvent.getPlacedAgainst()` as the state at `pos.relative(direction.getOpposite())`; a mod placing a block on top of its support passes `Direction.UP`, as `NeoForgeGrowthPlacement` does. [recalled for 26.1; gametest `placeEventNamesTheBlockPlacedAgainst` is to settle it]
- 26.1 NeoForge: `ModConfigSpec.save()` on the server thread leads to the mod's `ModConfigEvent.Reloading` handling running before the save returns. Its file watcher later rereads the file off-thread, so in GameTests several checks saving the native config in one tick let a watcher reread replace values just set; such checks run in their own test environments (`GameTestCatalog.Environment`'s `CONFIG_*` values). [recalled for 26.1]
- 26.1 NeoForge: the server's policy reaches connected clients through NeoForge's own SERVER-config sync, not `ConfigSyncPkt`; a config file reload reaches the running server through `NeoForgeServerConfig.onConfigChanged` calling `SomeStacksServer.onConfigFileChanged()`, which `ConfigurationChecks.configFileReloadReachesTheRunningServer` covers. That NeoForge re-sends a reloaded or saved SERVER config to connected clients is [recalled for 26.1]; only an in-game check confirms it.
- 26.1 Fabric API: the GameTest module registers test functions and instances only for `@GameTest` methods of `fabric-gametest` entrypoints, so tests built from a list are registered by the mod itself: functions in `BuiltInRegistries.TEST_FUNCTION` during `onInitialize`, environments and instances from `DynamicRegistrySetupCallback`, which the server fires before data packs load into its dynamic registries (`SomeStacksGameTests`). [Fabric API source; tested by GameTests on 26.1]
- 26.1 NeoForge: `RegisterGameTestsEvent` on the mod bus registers test environments and test instances in code; test functions go through a `DeferredRegister` on `Registries.TEST_FUNCTION` (`SomeStacksGameTests`). [recalled for 26.1; tested by GameTests on 26.1]
