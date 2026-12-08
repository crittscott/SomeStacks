# Some Stacks platform notes

Additional evidence recorded in this checkout. Each evidence mark retains its original scope; it does not establish verification on another version.

### Data and block entities

- 1.21.x and later: the client ignores a block-entity data packet whose tag is empty (vanilla's handler and NeoForge's `onDataPacket` both check `isEmpty`), so state that clears to "save nothing" must still put something in the update tag or clients keep the old state. 1.20.1 behaves the same: an empty update tag reaches its client as no tag, which the client skips. [recalled; head-shearing fix tested in game on 1.21.1/1.21.4]
- 26.3: `ClientboundBlockEntityDataPacket.create(blockEntity)` takes its tag from `getUpdateTag` with the block entity's level registries, and the client applies a non-empty tag through `loadWithComponents`. [recalled]
- 1.21.1: container items keep their contents in `DataComponents.CONTAINER` and books their pages in `WRITABLE_BOOK_CONTENT`/`WRITTEN_BOOK_CONTENT`; vanilla item models do not read them (a bundle's model reads `BUNDLE_CONTENTS`). `ItemStack.remove(type)` on a copy leaves a stack that still encodes and decodes through `ItemStack.CODEC`. [recalled]
- 1.20.1: `BlockItem` merges a stack's `BlockEntityTag` into the block entity and calls `load`, and heads are not an op-only block entity. A creative player needs no operator rights to supply that NBT, so a `load` that keeps a whole compound stores and rebroadcasts whatever was sent. [recalled]
- A non-special recipe needs an unlock advancement, or `doLimitedCrafting` blocks it and the recipe book never offers it. The path is `data/<ns>/advancements/recipes/...` on 1.20.1 and uses the `advancement` directory on later versions. [tested on 1.20.1]
- 26.2: `CriteriaTriggers` moved from `net.minecraft.advancements` to `net.minecraft.advancements.triggers`, and `BlockPredicate` from `net.minecraft.advancements.criterion` to `net.minecraft.advancements.predicates`. [source, NeoForged 26.2 primer]
- 26.3: the `minecraft:recipe_unlocked` trigger reads `conditions.recipes`, a recipe holder set, in place of `recipe`. The old key fails the whole registry load, so no server starts. [tested]

### Block interaction

- 26.3: `ServerGamePacketListenerImpl.handleUseItemOn` calls `ServerPlayerGameMode.useItemOn` only when `ServerLevel.mayInteract(player, pos)` holds (world border and spawn protection), and `useItemOn` returns for a spectator before the block's `useItemOn`/`useWithoutItem` run; NeoForge `RightClickBlock` and Fabric `UseBlockCallback` fire ahead of that spectator check. So a stack block's use methods never see a spectator or a protected position, while the loader-event gesture path must check both itself. GameTests that call `ServerPlayerGameMode.useItemOn` directly skip the `mayInteract` step. [recalled, not confirmed for 26.3 except that `WorldEdits` calls `ServerLevel.mayInteract` and Fabric's `UseBlockCallback` javadoc, Fabric API `26.3` branch, says it is hooked in before the spectator check; settled for 1.20.1 in its Reinvention review answer 2]
- 26.3: an Adventure-mode player's item `useOn` is refused unless the item's `can_place_on` allows the clicked block, so a sneaking torch click that the mod declines does not place the torch. `Player.mayBuild()` is false in Adventure mode. [recalled, not confirmed for 26.3; `StackInteractions` calls `mayBuild()`]
- 26.3: `Block.UPDATE_LIMIT` (512) is the neighbor-update recursion depth `Level.setBlock(pos, state, flags)` passes to `markAndNotifyBlock`. [recalled; `NeoForgeGrowthPlacement` passes it and compiles in 26.3, as in 1.20.1 and 1.21.1]
- 26.3 NeoForge: after the server `RightClickBlock` (when not canceled, and past the spectator check), `ServerPlayerGameMode.useItemOn` runs the held stack's `onItemUseFirst(ItemStack, UseOnContext)` unless the event's `useItem` is denied, and returns its result if it is not `PASS`; only then come the block's `useItemOn`/`useWithoutItem` (skipped when `useBlock` is denied, or when sneaking with an item in either hand) and the item's `useOn`. Fabric has no such hook: the server `UseBlockCallback` listeners run first, then the block's use, then the item's. [recalled, not confirmed for 26.3; the 1.20.1 order was read from Forge 47.4.0 sources; the `UseFirstChecks` GameTests exercise the use-first order on NeoForge]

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
- NeoForge 26.2.0.57: `PlayerInteractEvent.EntityInteractSpecific` does not exist, so `EntityInteract` is the entity-click event. [tested]
- 1.20.1: `getPersistentData` has no non-creating read. [recalled]
- 1.20.1: `SimpleChannel` prepends a one-byte handler index to the encoded body, which counts against the vanilla packet limit. `IndexedMessageCodec.consume` validates packet direction before decoding. [settled during review; not re-verified]
- 1.20.1: a loot modifier is the normal way to change existing loot, because Forge has no way to add a function to an existing pool. [recalled]
- 1.20.1: `AddLayers.getRenderer` casts generically and throws `ClassCastException` for non-living renderers. Walk `EntityRenderDispatcher.renderers`, widened by an access widener, instead. [tested]
- There is no Forge `FakePlayer` after 1.20.1.
- 1.21.11: Forge fires `onPlayerDestroyItem` from `hurtAndBreak`, so a tool worn out by mod code needs no separate report, while a stack emptied by `ItemStack.consume` does; the mod reports that one through `ForgeEventFactory.onPlayerDestroyItem(Player, ItemStack, InteractionHand)`. [recalled; the Forge gametests `harvestBreakingShearsReportsThem` and `usingTheLastSlimyEyeReportsIt` depend on it]
- 1.21.1 (Forge 52): `SimpleChannel.send(payload, PacketDistributor.ALL.noArg())` sends one packet to every player. [recalled; the same call compiled in this project's 1.21.3 waypoint]

## NeoForge

- 1.21.1: `PacketDistributor.sendToAllPlayers(payload)` builds one clientbound packet and broadcasts it to the current server's players. [recalled; the call compiled in this project's 1.21.3 waypoint]
- 1.21.1 Forge and NeoForge: a listener without `receiveCanceled = true` is skipped once an earlier listener cancels the event; `addListener(priority, receiveCanceled, eventClass, consumer)` and `unregister(consumer)` add and remove a temporary listener. A canceled client `RightClickBlock` still lets vanilla send the block-use packet. [recalled]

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
- 26.3: the tracking-and-self send is `ServerChunkCache.sendToTrackingPlayersAndSelf(Entity, Packet)`; 26.1.2 has no `broadcastAndSend`, and 26.3 is assumed to match. [recalled]
- Fabric API 0.163.0+26.3: `LootTableEvents.MODIFY_DROPS` runs after a loot table rolls, with `(table, context, drops)` and a mutable drop list, so a listener can change individual stacks instead of adding a function to every pool. [recalled]
- 26.3: `EntityTrackingEvents.START_TRACKING` fires at the tail of `ServerEntity.addPairing` (fabric-networking-api-v1 `ServerEntityMixin` at Fabric API 0.163.0+26.3, `@At("TAIL")`), after the entity's spawn packet is sent, so a packet about the entity sent from it reaches a client that already has the entity. `STOP_TRACKING` fires at the head of `removePairing`. [source]
- 1.21.1: `ServerPlayNetworking.createS2CPacket(CustomPacketPayload)` wraps a registered payload in one vanilla packet that `PlayerList.broadcastAll` can send to everyone; the payload is still encoded per connection by the pipeline. [recalled]
- `ClientPlayConnectionEvents.JOIN` passes the live `ClientPacketListener`; use it instead of looking one up. [tested]
- 1.21.1: a play-phase `ClientPlayNetworking` receiver's context supplies `player()`, the local player. [recalled]
- A login query reply can carry a version, which distinguishes a version mismatch from a missing mod. [tested]
- Fabric API 0.163.0+26.3: networking classes use `createClientboundPacket`, packet contexts expose `packetListener()`, and `PayloadTypeRegistry` uses `clientboundPlay`, `serverboundPlay`, `clientboundConfiguration`, and `serverboundConfiguration`. [source]
- Fabric API 0.163.0+26.3: `SYNC_DATA_PACK_CONTENTS` passes `(player, joined)` and fires for joining players as well as successful reloads. [source]
- Client gametests (`fabric-client-gametest-api-v1`): classes implementing `FabricClientGameTest` are listed under the `fabric-client-gametest` entrypoint and run in turn when the client starts with `-Dfabric.client.gametest`. `ClientGameTestContext` offers `worldBuilder()` (singleplayer worlds, and `createServer()` for a dedicated server the client `connect()`s to), `waitTick(s)`, `waitFor`, `waitForScreen`, `setScreen`, `runOnClient`/`computeOnClient`, `getInput()`, and `takeScreenshot(name)` returning the saved file. A singleplayer context's `getWorldSave().open()` reopens the world after `close()`. [recalled]
- `FabricCreativeInventoryScreen.setSelectedItemGroup` switches the creative screen's tab from code. [recalled]
- 1.21.1 (Fabric API 1.21.1 branch): `ServerConfigurationNetworking.getSendable(handler)` and `ClientConfigurationNetworking.getSendable()` return every channel id the peer declared, unfiltered by this side's payload registry (`AbstractChanneledNetworkAddon.registerChannel` adds each declared id, capped only by count and name length), so a peer's `somestacks:protocol_<N>` marker is visible even when this side registers a different one. The client `getSendable`/`canSend`/`getSender` throw outside the configuration phase. [source]
- 26.3: the handshake is the configuration-phase marker channel `somestacks:protocol_<N>`, and both refusal sites read the peer's channels through `ServerConfigurationNetworking.getSendable(handler)` and `ClientConfigurationNetworking.getSendable()`. Both return `Set<Identifier>` (the channels the peer declared it can receive). The client method throws `IllegalStateException` outside the configuration phase, as does `canSend(Identifier)` (the payload-type overload delegates to it), whatever their javadoc says; the server method takes a `ServerConfigurationPacketListenerImpl` and only null-checks it (`Objects.requireNonNull`). The mod calls them during `ServerConfigurationConnectionEvents.CONFIGURE` and `ClientConfigurationConnectionEvents.START`, both in the configuration phase. That `getSendable` stays unfiltered by this side's registry, as in 1.21.1, is [recalled]. [source, Fabric API `26.3` branch on GitHub, read for this checkout: `fabric-networking-api-v1/src/main/java/net/fabricmc/fabric/api/networking/v1/ServerConfigurationNetworking.java`, `.../src/client/java/net/fabricmc/fabric/api/client/networking/v1/ClientConfigurationNetworking.java`]
- 26.3 (Fabric API `26.3` branch, `fabric-events-interaction-v0`): the client fires `UseBlockCallback` from `MultiPlayerGameModeMixin.interactBlock` (an injection before vanilla `MultiPlayerGameMode.useItemOn`'s `startPrediction`), after returning early for a spectator. A non-`PASS` result ends vanilla's handling and becomes the return value; when `result.consumesAction()` it first sends the block-use packet through `startPrediction`, so a block click an earlier client listener takes with `SUCCESS` still reaches the server, while `FAIL` sends nothing (the event javadoc says the same). The invoker is `EventFactory.invokerUntil(..., PASS, ...)`, which by its name stops at the first non-`PASS` result; that it does is [recalled]. That `InteractionResult.Fail.consumesAction()` is false is [recalled]. [source, Fabric API `26.3` branch on GitHub, read for this checkout: `fabric-events-interaction-v0/src/client/java/net/fabricmc/fabric/mixin/event/interaction/client/MultiPlayerGameModeMixin.java`, `.../src/main/java/net/fabricmc/fabric/api/event/player/UseBlockCallback.java`]

## Architectury and Loom

- 26.3: the build applies `dev.architectury.loom-no-remap`, so nothing is remapped and no refmap exists. Mixin configs carry no `refmap` key, common's `build.gradle` sets no refmap name, and Mixins target the unobfuscated names directly. [source: active build scripts and Mixin configs]
- `@ExpectPlatform` needs a per-loader class, so its one-line forwarding is forced. [tested]
- 26.3: the no-remap build uses one common access widener. Fabric injects it into `shadowJar` with `loom.injectAccessWidener`; Forge and NeoForge convert it on their Shadow tasks through `loom.getForge().convertAccessWideners` and `loom.getNeoForge().convertAccessWideners`. There is no `remapJar` task. [source: active loader build scripts; owner reports successful builds, production rules not independently inspected]
- GeckoLib publishes no common artifact for 1.20.1. Common compiles against the Fabric artifact with `modCompileOnly`. Only `GeoRenderEvent` differs by loader. [tested]

## Libraries and other mods

- Maven `VersionRange` reads a bare version as a soft recommendation that matches everything, so it is not a drop-in reader for data where a bare version means an exact one. [recalled]
- GeckoLib's 26.1 branch: `GeoEntityRenderer.createRenderState(entity, partialTick)` is `@ApiStatus.Internal` and final, but not marked for removal. [source]
- Twilight Forest's `AbstractTrophyBlock.use` always consumes the click, so an item's `useOn` never runs on a trophy unless the player sneaks. [recalled]
- GeckoLib 5.4 runs `PerBoneRender` tasks after `RenderUtil.transformToBone`, which ends at the bone's pivot; GeckoLib 5.2 gave them the bone's frame at the model origin. A pose set in a renderer's `preRenderPass` (such as a model scale) is included. [GeckoLib source; tested on 1.21.11]
