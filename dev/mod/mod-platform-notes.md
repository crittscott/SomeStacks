# Some Stacks platform notes

Additional evidence recorded in this checkout. Each evidence mark retains its original scope; it does not establish verification on another version.

### Data and block entities

- 1.21.x: the client ignores a block-entity data packet whose tag is empty (vanilla's handler and NeoForge's `onDataPacket` both check `isEmpty`), so state that clears to "save nothing" must still put something in the update tag or clients keep the old state. 1.20.1 behaves the same: an empty update tag reaches its client as no tag, which the client skips. [recalled; matches in-game head-shearing behavior on 1.21.1/1.21.4]
- 1.21.1: container items keep their contents in `DataComponents.CONTAINER` and books their pages in `WRITABLE_BOOK_CONTENT`/`WRITTEN_BOOK_CONTENT`; vanilla item models do not read them (a bundle's model reads `BUNDLE_CONTENTS`). `ItemStack.remove(type)` on a copy leaves a stack that still encodes and decodes through `ItemStack.CODEC`. [recalled]
- 1.21.1: an item's data component values are immutable; `ItemStack.set` stores a new value, and `get` returns the stored instance until then, so a weak identity-keyed cache by component value goes stale only by losing its key. [recalled]
- 1.20.1: `ResourceLocation.isValidNamespace` is private [tested on 1.20.1: compile error]; its visibility on 1.21.1 has not been checked, so namespaces are tested with `ResourceLocation.tryBuild(namespace, "x") != null`.
- 1.20.1: `BlockItem` merges a stack's `BlockEntityTag` into the block entity and calls `load`, and heads are not an op-only block entity. A creative player needs no operator rights to supply that NBT, so a `load` that keeps a whole compound stores and rebroadcasts whatever was sent. [recalled]
- A non-special recipe needs an unlock advancement, or `doLimitedCrafting` blocks it and the recipe book never offers it. The path is `data/<ns>/advancements/recipes/...` on 1.20.1 and uses the `advancement` directory on later versions. [tested on 1.20.1]

### Block interaction

- 1.21.1: `ServerGamePacketListenerImpl.handleUseItemOn` calls `ServerPlayerGameMode.useItemOn` only when `ServerLevel.mayInteract(player, pos)` holds (world border and spawn protection), and `useItemOn` returns for a spectator before the block's `useItemOn`/`useWithoutItem` run; Forge/NeoForge `RightClickBlock` and Fabric `UseBlockCallback` fire ahead of that spectator check. So a stack block's use methods never see a spectator or a protected position, while the loader-event gesture path must check both itself. GameTests that call `ServerPlayerGameMode.useItemOn` directly skip the `mayInteract` step. [recalled; settled for 1.20.1 in its Reinvention review answer 2 and assumed unchanged in 1.21.1]
- 1.21.1: an Adventure-mode player's item `useOn` is refused unless the item's `can_place_on` allows the clicked block, so a sneaking torch click that the mod declines does not place the torch. `Player.mayBuild()` is false in Adventure mode. [recalled]
- 1.21.1: `Block.UPDATE_LIMIT` (512) is the neighbor-update recursion depth `Level.setBlock(pos, state, flags)` passes to `markAndNotifyBlock`. [recalled; compiled in 1.20.1, compilation in 1.21.1 confirms the field]
- 1.21.1 Forge and NeoForge: after the server `RightClickBlock` (when not canceled, and past the spectator check), `ServerPlayerGameMode.useItemOn` runs the held stack's `onItemUseFirst(ItemStack, UseOnContext)` unless the event's `useItem` is `DENY`/`TriState.FALSE`, and returns its result if it is not `PASS`; only then come the block's `useItemOn`/`useWithoutItem` (skipped when `useBlock` is denied, or when sneaking with an item in either hand) and the item's `useOn`. Fabric has no such hook: the server `UseBlockCallback` listeners run first, then the block's use, then the item's. [1.20.1 order read from Forge 47.4.0 sources; the 1.21.1 Forge and NeoForge order and the `onItemUseFirst` signature are recalled]

### Commands

- 1.20.1: a distant command spawn can return true from `tryAddFreshEntityWithPassengers` while an immediate `getEntity(UUID)` does not return that entity. Treating this lookup as an insertion failure discards accepted distant spawns. [tested in game: fixed-distance cutoff in Minecraft and Animania authoring grids; diagnostic confirmed this branch]
- Brigadier evaluates `requires` at parse time for each execution, but the client's copy of the tree is only resent on login, reload, and permission change, not on `/gamemode`. Mutable state in `requires` gives stale tab completion. [recalled]
- `StringArgumentType.word()` stops at `:`, and `FloatArgumentType` accepts a dot only, whatever the locale. [recalled]

## Forge

- Forge 52 `SimpleChannel.send(msg, PacketDistributor.PLAYER.with(player))` writes through `player.connection.getConnection().send(packet)`, vanilla `Connection.send`, not the listener's `send`; there is no remote-channel check on that path. A test connection must record at `Connection.send` to see Forge sends. [verified from Forge 52.1.2 source, with owner permission]

- 1.20.1: `LivingDropsEvent` fires after the loot gate in `dropAllDeathLoot`, whatever `doMobLoot` says, because it also carries equipment drops. A listener must check the game rule itself. [tested]
- 1.20.1: `LivingDamageEvent` fires from both `actuallyHurt` implementations. `LivingHealEvent` fires before the heal. [tested]
- 1.20.1: `ForgeEventFactory.onLivingConvert` is patched into the hand-built lightning conversions, so `LivingConversionEvent` covers them. [tested]
- 1.20.1: `TradeWithVillagerEvent` is posted from `AbstractVillager.notifyTrade`. [tested]
- 1.20.1: `onPlayerDestroyItem` is called from `Player.interactOn` and similar callers, not `hurtAndBreak`. A cancelled interaction that breaks a tool must call it itself. [tested]
- 1.21.1: Forge fires `PlayerDestroyItemEvent` from `hurtAndBreak` itself, but not from `ItemStack.consume`, so a mod path that uses up a stack calls `ForgeEventFactory.onPlayerDestroyItem(Player, ItemStack, InteractionHand)`. [the first half is what the Forge gametest `harvestBreakingShearsReportsThem` relies on; the method signature is recalled]
- 1.20.1: `RightClickBlock` fires before vanilla's spectator check; so does `EntityInteractSpecific`. [recalled]
- 1.20.1: `EntityInteractSpecific` fires before an armor stand's own `interactAt`. [tested]
- 1.20.1: `getPersistentData` has no non-creating read. [recalled]
- 1.20.1: `SimpleChannel` prepends a one-byte handler index to the encoded body, which counts against the vanilla packet limit. `IndexedMessageCodec.consume` validates packet direction before decoding. [settled during review; not re-verified]
- 1.20.1: a loot modifier is the normal way to change existing loot, because Forge has no way to add a function to an existing pool. [recalled]
- 1.20.1: `AddLayers.getRenderer` casts generically and throws `ClassCastException` for non-living renderers. Walk `EntityRenderDispatcher.renderers`, widened by an access widener, instead. [tested]
- There is no Forge `FakePlayer` after 1.20.1.
- 1.21.1 (Forge 52): `SimpleChannel.send(payload, PacketDistributor.ALL.noArg())` sends one packet to every player. [recalled; the same call compiled in this project's 1.21.3 waypoint]

## NeoForge

- 1.21.1 (NeoForge 21.1): a config registered as `ModConfig.Type.SERVER` without a file name is written to `<game>/config/<modid>-server.toml` (`FMLPaths.CONFIGDIR`), not `<world>/serverconfig/`, where Forge 52 writes it. [observed: GameTest run directories of this checkout, 2026-12-08]
- 1.21.1: `PacketDistributor.sendToAllPlayers(payload)` builds one clientbound packet and broadcasts it to the current server's players. [recalled; the call compiled in this project's 1.21.3 waypoint]
- 1.21.1 Forge and NeoForge: a listener without `receiveCanceled = true` is skipped once an earlier listener cancels the event; `addListener(priority, receiveCanceled, eventClass, consumer)` and `unregister(consumer)` add and remove a temporary listener. A canceled client `RightClickBlock` still lets vanilla send the block-use packet. [recalled]

- 1.21.1 Forge and NeoForge: `ServerPlayerGameMode.useItem` posts the server `PlayerInteractEvent.RightClickItem`, and a canceled event returns without calling `Item.use`. A canceled client `RightClickItem` may still send `ServerboundUseItemPacket`. [recalled; the owner verifies the second half in game with a snowball]

## Fabric

- 1.21.1 (Fabric API 1.21.1 branch): `ServerConfigurationNetworking.getSendable(handler)` and `ClientConfigurationNetworking.getSendable()` return every channel id the peer declared, unfiltered by this side's payload registry (`AbstractChanneledNetworkAddon.registerChannel` adds each declared id, capped only by count and name length), so a peer's `somestacks:protocol_<N>` marker is visible even when this side registers a different one. The client `getSendable`/`canSend`/`getSender` throw outside the configuration phase. [source]
- 1.21.1 (Fabric API 0.116.17+1.21.1, `fabric-events-interaction-v0`): the client fires `UseBlockCallback` from `ClientPlayerInteractionManagerMixin.interactBlock` (vanilla `MultiPlayerGameMode.useItemOn`), after its spectator check. A non-`PASS` result ends vanilla's handling; `SUCCESS` alone first sends the block-use packet, so a block click an earlier client listener takes with `SUCCESS` still reaches the server, while `CONSUME` or `FAIL` sends nothing. [source: Fabric API `1.21.1` branch] The `UseBlockCallback` invoker stops at the first non-`PASS` listener. [recalled]

## Architectury and Loom

- Common Mixins compile in `common/src/main/java` and need their own refmap, named by `loom.mixin.defaultRefmapName` in common and by the `refmap` key in the common Mixin config: Fabric resolves them against intermediary names, and the Fabric module's refmap covers only Mixins compiled there. Forge and NeoForge run on Mojang names, so their jars exclude that refmap and their dev runs set `mixin.env.disableRefMap`. A wrong refmap surfaces only at runtime, so check a production-jar launch after changing this. [tested]
- `@ExpectPlatform` needs a per-loader class, so its one-line forwarding is forced. [tested]
- Forge and NeoForge receive the Fabric access widener converted to an access transformer at remap time; one file serves every loader. [tested] Loom's `forge { convertAccessWideners = true; extraAccessWideners.add <widener name> }` does the conversion by filling `remapJar`'s `atAccessWideners`; NeoForge sets `atAccessWideners` directly because whether its extension has the same switches is unknown. [recalled]
- GeckoLib publishes no common artifact for 1.20.1. Common compiles against the Fabric artifact with `modCompileOnly`. Only `GeoRenderEvent` differs by loader. [tested]
- 1.21.1: FTB Chunks publishes no common artifact; common compiles its claim API (`dev.ftb.mods.ftbchunks.api`) against `ftb-chunks-fabric` with `modCompileOnly`, and the same class runs on NeoForge. [compiled]

## Libraries and other mods

- Maven `VersionRange` reads a bare version as a soft recommendation that matches everything, so it is not a drop-in reader for data where a bare version means an exact one. [recalled]
- Twilight Forest's `AbstractTrophyBlock.use` always consumes the click, so an item's `useOn` never runs on a trophy unless the player sneaks. [recalled]

## For modkit

- Fabric API `FakePlayer.get(ServerLevel, GameProfile)` caches one fake player per level and profile, and its connection drops packets. [recalled, unverified]
- Forge and NeoForge post `ServerAboutToStartEvent` after SERVER configs load, so that event cannot migrate a config before it is read. [recalled, unverified]
- 1.21.1: `BlockEntity.loadWithComponents` is final and replaces the component map outside `loadAdditional`. [recalled, unverified]
- 1.21.1: `SimpleJsonResourceReloadListener(Gson, String)` lists `<directory>/**.json` and passes `apply(Map<ResourceLocation, JsonElement>, ...)` keyed by id without `.json`. [recalled, unverified]
- 1.21.1: `Minecraft.startUseItem` dereferences `gameMode` (`isDestroying`) and `player` (`isHandsBusy`) as its first statements, so both are non-null whenever it runs, including at a `HEAD` injection. [recalled]
- 1.21.1: `CompoundTag.getList(key, type)` returns a new empty `ListTag` when the key is absent, is not a list, or holds a nonempty list of another element type; a `ListTag` is homogeneous, so every element of the returned list has the requested type. [recalled]
- 1.21.1: `Level.setBlock(pos, state, flags)` returns false and changes nothing when `pos` is outside build height. [recalled]
- 1.21.1 Forge and NeoForge: `ForgeEventFactory.onBlockPlace(Entity, BlockSnapshot, Direction)` and NeoForge `EventHooks.onBlockPlace(Entity, BlockSnapshot, Direction)` take the clicked face, as vanilla `BlockItem` passes `UseOnContext.getClickedFace()`, and resolve `EntityPlaceEvent.getPlacedAgainst()` as the state at `pos.relative(direction.getOpposite())`. A mod placing a block on top of its support passes `Direction.UP`. [recalled; verified by gametest `placeEventNamesTheBlockPlacedAgainst` once it passes]
- 1.21.1 NeoForge 21.1: `ModConfigSpec.save()` on the server thread leads to the mod's `ModConfigEvent.Reloading` handling running before the save returns (observed: GameTest log, `Reloaded` policy lines inline with command edits). Its file watcher later rereads the file off-thread, so in GameTests several checks saving the native config in one tick let a watcher reread replace values just set; such checks run in their own batches after a settle delay. [observed once; watcher mechanism inferred]
- 1.21.1 Fabric (fabric-gametest), Forge 52 and NeoForge 21.1: a static vanilla `@GameTestGenerator` method returning `TestFunction`s registers its tests on all three loaders: on Fabric in a `fabric-gametest` entrypoint class with a public no-argument constructor that does not implement `FabricGameTest`, and on Forge and NeoForge in a `@GameTestHolder` class that is also the GameTest mod's `@Mod` class. The structure id passed to `TestFunction` is used as given (`somestacks:somestacks_empty`), and generated tests in batches named `somestacks` and `somestacks.<name>` run on all three. [tested: each loader's `runGameTestServer` count]
