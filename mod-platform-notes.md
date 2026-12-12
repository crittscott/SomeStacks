# Some Stacks platform notes

Additional evidence recorded in this checkout. Each evidence mark retains its original scope; it does not establish verification on another version.

### Data and block entities

- 1.21.x and later: the client ignores a block-entity data packet whose tag is empty (vanilla's handler and NeoForge's `onDataPacket` both check `isEmpty`), so state that clears to "save nothing" must still put something in the update tag or clients keep the old state. 1.20.1 behaves the same: an empty update tag reaches its client as no tag, which the client skips. [recalled; head-shearing fix tested in game on 1.21.1/1.21.4]
- 1.21.1: container items keep their contents in `DataComponents.CONTAINER` and books their pages in `WRITABLE_BOOK_CONTENT`/`WRITTEN_BOOK_CONTENT`; vanilla item models do not read them (a bundle's model reads `BUNDLE_CONTENTS`). `ItemStack.remove(type)` on a copy leaves a stack that still encodes and decodes through `ItemStack.CODEC`. [recalled]
- 1.20.1: `BlockItem` merges a stack's `BlockEntityTag` into the block entity and calls `load`, and heads are not an op-only block entity. A creative player needs no operator rights to supply that NBT, so a `load` that keeps a whole compound stores and rebroadcasts whatever was sent. [recalled]
- 1.21.8: `ClientboundBlockEntityDataPacket.create(blockEntity)` carries `getUpdateTag`, and the client applies it with `loadWithComponents` on a `TagValueInput`. [recalled]
- 1.20.1: `ResourceLocation.isValidNamespace` is private; test a namespace with `ResourceLocation.tryBuild(namespace, "x") != null`. Its visibility on 1.21.8 is unchecked. [tested on 1.20.1: compile error]
- 1.21.8: `PackMetadataSection` is a record `(Component description, int packFormat, Optional<InclusiveRange<Integer>> supportedFormats)` whose public `CODEC` encodes the contents of `pack.mcmeta`'s `pack` object. [recalled]
- A non-special recipe needs an unlock advancement, or `doLimitedCrafting` blocks it and the recipe book never offers it. The path is `data/<ns>/advancements/recipes/...` on 1.20.1 and uses the `advancement` directory on later versions. [tested on 1.20.1]

### Block interaction

- 1.21.8: `ServerGamePacketListenerImpl.handleUseItemOn` calls `ServerPlayerGameMode.useItemOn` only when `ServerLevel.mayInteract(player, pos)` holds (world border and spawn protection), and `useItemOn` returns for a spectator before the block's `useItemOn`/`useWithoutItem` run; Forge/NeoForge `RightClickBlock` and Fabric `UseBlockCallback` fire ahead of that spectator check. So a stack block's use methods never see a spectator or a protected position, while the loader-event gesture path must check both itself. GameTests that call `ServerPlayerGameMode.useItemOn` directly skip the `mayInteract` step. [recalled for 1.21.8; settled for 1.20.1 in its Reinvention review answer 2]
- 1.21.8: an Adventure-mode player's item `useOn` is refused unless the item's `can_place_on` allows the clicked block, so a sneaking torch click that the mod declines does not place the torch. `Player.mayBuild()` is false in Adventure mode. [recalled for 1.21.8]
- 1.21.8: `Block.UPDATE_LIMIT` (512) is the neighbor-update recursion depth `Level.setBlock(pos, state, flags)` passes to `markAndNotifyBlock`. [recalled for 1.21.8; compiled in 1.20.1 and 1.21.1]
- 1.21.8 Forge and NeoForge: after the server `RightClickBlock` (when not canceled, and past the spectator check), `ServerPlayerGameMode.useItemOn` runs the held stack's `onItemUseFirst(ItemStack, UseOnContext)` unless the event's `useItem` is denied, and returns its result if it is not `PASS`; only then come the block's `useItemOn`/`useWithoutItem` (skipped when `useBlock` is denied, or when sneaking with an item in either hand) and the item's `useOn`. Fabric has no such hook: the server `UseBlockCallback` listeners run first, then the block's use, then the item's. [recalled for 1.21.8; the 1.20.1 order was read from Forge 47.4.0 sources]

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
- There is no Forge `FakePlayer` after 1.20.1. 1.21.8: the mod's own `server/SyntheticPlayer` (a `ServerPlayer` with a packet-dropping connection) is the one synthetic player for Forge automation and GameTests. [compiled in 1.21.8]
- 1.21.1 (Forge 52): `SimpleChannel.send(payload, PacketDistributor.ALL.noArg())` sends one packet to every player. [recalled; the same call compiled in this project's 1.21.3 waypoint]

## NeoForge

- 1.21.8 (NeoForge 21.8): a config registered as `ModConfig.Type.SERVER` without a file name is written to `<game>/config/<modid>-server.toml` (`FMLPaths.CONFIGDIR`), not `<world>/serverconfig/`, where Forge writes it. [recalled for 1.21.8; observed on 1.21.1]
- 1.21.1: `PacketDistributor.sendToAllPlayers(payload)` builds one clientbound packet and broadcasts it to the current server's players. [recalled; the call compiled in this project's 1.21.3 waypoint]
- 1.21.1 Forge 52 and NeoForge: a listener without `receiveCanceled = true` is skipped once an earlier listener cancels the event; `addListener(priority, receiveCanceled, eventClass, consumer)` and `unregister(consumer)` add and remove a temporary listener. A canceled client `RightClickBlock` still lets vanilla send the block-use packet. [recalled]

- 1.21.8 Forge 58 and NeoForge 21.8: `ServerPlayerGameMode.useItem` posts the server `PlayerInteractEvent.RightClickItem`, and a canceled event returns without calling `Item.use`. A canceled client `RightClickItem` may still send `ServerboundUseItemPacket`. [recalled for 1.21.8; `claimedAirCycleSpendsNoHeldItem` covers the server half; the owner verifies the client half in game with a snowball]
- 1.21.8 Forge 58 (EventBus 7): there is no `receiveCanceled`, so `ForgeStackInteractionEvents.onRightClickItem` (HIGHEST) returns `ServerGestureState.consumeAirUseClaim(...)` as its cancel boolean; if another HIGHEST listener cancels first, the one-shot claim is not used up. [recalled for 1.21.8; compiled in 1.21.8]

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
- 1.21.8: `ServerChunkCache` has no `sendToTrackingPlayersAndSelf` (compile error); the tracking-and-self send is `broadcastAndSend(Entity, Packet)`, as in 1.20.1 through 1.21.4. Fabric API 1.21.8 names the packet factory `createS2CPacket`. [compiled: the missing name; `broadcastAndSend` recalled]
- 1.21.8: `EntityTrackingEvents.START_TRACKING` fires at the tail of `ServerEntity.addPairing` (fabric-networking-api-v1 `EntityTrackerEntryMixin`), after the entity's spawn packet is sent, so a packet about the entity sent from it reaches a client that already has the entity. (Fabric API's 1.21.1 branch fires it at the head, before the spawn packet.) [source]
- `ClientPlayConnectionEvents.JOIN` passes the live `ClientPacketListener`; use it instead of looking one up. [tested]
- 1.21.1: a play-phase `ClientPlayNetworking` receiver's context supplies `player()`, the local player. [recalled]
- A login query reply can carry a version, which distinguishes a version mismatch from a missing mod. [tested]
- Client gametests (`fabric-client-gametest-api-v1`): classes implementing `FabricClientGameTest` are listed under the `fabric-client-gametest` entrypoint and run in turn when the client starts with `-Dfabric.client.gametest`. `ClientGameTestContext` offers `worldBuilder()` (singleplayer worlds, and `createServer()` for a dedicated server the client `connect()`s to), `waitTick(s)`, `waitFor`, `waitForScreen`, `setScreen`, `runOnClient`/`computeOnClient`, `getInput()`, and `takeScreenshot(name)` returning the saved file. A singleplayer context's `getWorldSave().open()` reopens the world after `close()`. [recalled]
- `FabricCreativeInventoryScreen.setSelectedItemGroup` switches the creative screen's tab from code. [recalled]
- 1.21.1 (Fabric API 1.21.1 branch): `ServerConfigurationNetworking.getSendable(handler)` and `ClientConfigurationNetworking.getSendable()` return every channel id the peer declared, unfiltered by this side's payload registry (`AbstractChanneledNetworkAddon.registerChannel` adds each declared id, capped only by count and name length), so a peer's `somestacks:protocol_<N>` marker is visible even when this side registers a different one. The client `getSendable`/`canSend`/`getSender` throw outside the configuration phase. [source]
- 1.21.8: the handshake is the configuration-phase marker channel `somestacks:protocol_<N>`, and both refusal sites read the peer's channels through `ServerConfigurationNetworking.getSendable(handler)` and `ClientConfigurationNetworking.getSendable()`. Both exist in Fabric API 1.21.8 with the same meaning (channels the peer declared it can receive), as do `canSend` overloads; the client `getSendable` throws `IllegalStateException` outside the configuration phase. [source, Fabric API 1.21.8: `fabric-networking-api-v1/.../ServerConfigurationNetworking.java`, `.../client/networking/v1/ClientConfigurationNetworking.java`] That `getSendable` stays unfiltered by this side's registry, as in 1.21.1, is [recalled].
- 1.21.8 (Fabric API 1.21.8 branch, `fabric-events-interaction-v0`): the client fires `UseBlockCallback` from `ClientPlayerInteractionManagerMixin.interactBlock` (vanilla `MultiPlayerGameMode.useItemOn`). A non-`PASS` result ends vanilla's handling; when `result.isAccepted()` it first sends the block-use packet (not only for `SUCCESS`), so a block click an earlier client listener takes with `SUCCESS` still reaches the server, while `FAIL` sends nothing. The `UseBlockCallback` invoker stops at the first non-`PASS` listener. That `isAccepted()` is true for `SUCCESS`, `SUCCESS_SERVER` and `CONSUME` and false for `FAIL`/`PASS` is [recalled]. [source, Fabric API 1.21.8: `fabric-events-interaction-v0/src/client/java/net/fabricmc/fabric/mixin/event/interaction/client/ClientPlayerInteractionManagerMixin.java`, `.../api/event/player/UseBlockCallback.java`]


## Architectury and Loom

- Common Mixins compile in `common/src/main/java` and need their own refmap, named by `loom.mixin.defaultRefmapName` in common and by the `refmap` key in the common Mixin config: Fabric resolves them against intermediary names, and the Fabric module's refmap covers only Mixins compiled there. Forge and NeoForge run on Mojang names, so their jars exclude that refmap and their dev runs set `mixin.env.disableRefMap`. Architectury's transformer logs a request to remove the `refmap` key during development runs; the key stays because Fabric production needs it. A wrong refmap surfaces only at runtime, so check a production-jar launch after changing this. [tested on 1.21.1; this checkout's build files match]
- `@ExpectPlatform` needs a per-loader class, so its one-line forwarding is forced. [tested]
- Forge and NeoForge receive the Fabric access widener converted to an access transformer at remap time; one file serves every loader. [tested] Loom's `forge { convertAccessWideners = true; extraAccessWideners.add <widener name> }` does the conversion by filling `remapJar`'s `atAccessWideners`; NeoForge sets `atAccessWideners` directly because whether its extension has the same switches is unknown. [recalled]
- GeckoLib publishes no common artifact for 1.20.1. Common compiles against the Fabric artifact with `modCompileOnly`. Only `GeoRenderEvent` differs by loader. [tested]

## Libraries and other mods

- Maven `VersionRange` reads a bare version as a soft recommendation that matches everything, so it is not a drop-in reader for data where a bare version means an exact one. [recalled]
- Twilight Forest's `AbstractTrophyBlock.use` always consumes the click, so an item's `useOn` never runs on a trophy unless the player sneaks. [recalled]

## For modkit

- Fabric API `FakePlayer.get(ServerLevel, GameProfile)` caches one fake player per level and profile, and its connection drops packets. [signature compiled in 1.21.8; caching and dropping recalled, unverified]
- 1.21.8 GameTests: a mod's test functions registered into `BuiltInRegistries.TEST_FUNCTION` (Forge and NeoForge through a `DeferredRegister`, Fabric with `Registry.register` from a `main` entrypoint) run from plain `data/<ns>/test_instance/*.json` instances on all three loaders, one JSON per test shared from common resources, with timeout and environment taken from the JSON; Fabric's GameTest server runs these alongside its `@GameTest` methods. [tested: Finish GameTest counts on all three loaders]
- Forge and NeoForge post `ServerAboutToStartEvent` after SERVER configs load, so that event cannot migrate a config before it is read. [recalled, unverified]
- 1.21.8: `BlockEntity.loadWithComponents(ValueInput)` is final and replaces the component map outside `loadAdditional`. [recalled for 1.21.8; overriding it is not attempted]
- 1.21.8: `SimpleJsonResourceReloadListener<T>` takes a codec (`ExtraCodecs.JSON` for raw JSON) and a `FileToIdConverter.json(directory)`, and passes `apply(Map<ResourceLocation, T>, ...)` keyed by id without `.json`. [constructor shape compiled in 1.21.8; key form recalled, unverified]
- 1.21.8: `Minecraft.startUseItem` dereferences `gameMode` (`isDestroying`) and `player` (`isHandsBusy`) as its first statements, so both are non-null whenever it runs, including at a `HEAD` injection. [recalled for 1.21.8; the mixin at its head compiled in 1.21.8]
- 1.21.4 only (1.21.8's `CompoundTag.getList(key)` returns an `Optional<ListTag>`; the mod iterates the raw `ListTag` instead): `CompoundTag.getList(key, type)` returns a new empty `ListTag` when the key is absent, is not a list, or holds a nonempty list of another element type; a `ListTag` is homogeneous, so every element of the returned list has the requested type. [recalled for 1.21.4; not a 1.21.8 fact]
- 1.21.8: `Level.setBlock(pos, state, flags)` returns false and changes nothing when `pos` is outside build height. [recalled for 1.21.8]
- 1.21.8 Forge 58 and NeoForge 21.8: `ForgeEventFactory.onBlockPlace(Entity, BlockSnapshot, Direction)` and NeoForge `EventHooks.onBlockPlace(Entity, BlockSnapshot, Direction)` take the clicked face, as vanilla `BlockItem` passes `UseOnContext.getClickedFace()`, and resolve `EntityPlaceEvent.getPlacedAgainst()` as the state at `pos.relative(direction.getOpposite())`. A mod placing a block on top of its support passes `Direction.UP`. [signatures compiled in 1.21.8; the placed-against resolution recalled for 1.21.8, to be settled by gametest `placeEventNamesTheBlockPlacedAgainst`]
- 1.21.8 NeoForge 21.8: `ModConfigSpec.save()` on the server thread leads to the mod's `ModConfigEvent.Reloading` handling running before the save returns (observed on 1.21.1; [recalled] for 1.21.8). Its file watcher later rereads the file off-thread, so in GameTests several checks saving the native config in one tick let a watcher reread replace values just set; such checks run in their own test environments (the `config_*` test environments in common's GameTest resources, which each such check's test instance names) and, on NeoForge, start only once the watcher has settled. [recalled for 1.21.8]
