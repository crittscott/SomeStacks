# Some Stacks platform notes

Additional evidence recorded in this checkout. Each evidence mark retains its original scope; it does not establish verification on another version.

### Data and block entities

- 1.21.x and later: the client ignores a block-entity data packet whose tag is empty (vanilla's handler and NeoForge's `onDataPacket` both check `isEmpty`), so state that clears to "save nothing" must still put something in the update tag or clients keep the old state. 1.20.1 behaves the same: an empty update tag reaches its client as no tag, which the client skips. [recalled; head-shearing fix tested in game on 1.21.1/1.21.4]
- 26.1.2: `ClientboundBlockEntityDataPacket.create(blockEntity)` carries `getUpdateTag`, and the client applies it with `loadWithComponents` on a `TagValueInput`, so a test can replay an update on a detached copy of the block entity that way. [recalled]
- 1.21.1: container items keep their contents in `DataComponents.CONTAINER` and books their pages in `WRITABLE_BOOK_CONTENT`/`WRITTEN_BOOK_CONTENT`; vanilla item models do not read them (a bundle's model reads `BUNDLE_CONTENTS`). `ItemStack.remove(type)` on a copy leaves a stack that still encodes and decodes through `ItemStack.CODEC`. [recalled]
- 1.20.1: `BlockItem` merges a stack's `BlockEntityTag` into the block entity and calls `load`, and heads are not an op-only block entity. A creative player needs no operator rights to supply that NBT, so a `load` that keeps a whole compound stores and rebroadcasts whatever was sent. [recalled]
- 26.1.2: `PackMetadataSection` takes a description and an `InclusiveRange<PackFormat>` of supported formats, and `PackMetadataSection.SERVER_TYPE` is the data-pack `MetadataSectionType` whose `name()` is `pack` and whose `codec()` writes the section; `WorldVersion.packVersion(PackType)` returns a `PackFormat`. [recalled; the format accessor is compiled in this checkout]
- A non-special recipe needs an unlock advancement, or `doLimitedCrafting` blocks it and the recipe book never offers it. The path is `data/<ns>/advancements/recipes/...` on 1.20.1 and uses the `advancement` directory on later versions. [tested on 1.20.1]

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
- There is no Forge `FakePlayer` after 1.20.1.
- 1.21.11: Forge fires `onPlayerDestroyItem` from `hurtAndBreak`, so a tool worn out by mod code needs no separate report, while a stack emptied by `ItemStack.consume` does; the mod reports that one through `ForgeEventFactory.onPlayerDestroyItem(Player, ItemStack, InteractionHand)`. [recalled; the Forge gametests `harvestBreakingShearsReportsThem` and `usingTheLastSlimyEyeReportsIt` depend on it]
- 1.21.1 (Forge 52): `SimpleChannel.send(payload, PacketDistributor.ALL.noArg())` sends one packet to every player. [recalled; the same call compiled in this project's 1.21.3 waypoint]

## NeoForge

- 1.21.1: `PacketDistributor.sendToAllPlayers(payload)` builds one clientbound packet and broadcasts it to the current server's players. [recalled; the call compiled in this project's 1.21.3 waypoint]
- 1.21.1 Forge and NeoForge: a listener without `receiveCanceled = true` is skipped once an earlier listener cancels the event; `addListener(priority, receiveCanceled, eventClass, consumer)` and `unregister(consumer)` add and remove a temporary listener. A canceled client `RightClickBlock` still lets vanilla send the block-use packet. [recalled]

## Architectury and Loom

- 26.1.2: every loader builds with `loom-no-remap` and runs on unobfuscated Mojang names, so no Mixin config names a `refmap`, no build script names or excludes one, and no Mixin annotation processor runs. Common Mixins compile in `common/src/main/java` and target the pinned names directly. Remapped versions differ (a common refmap may be needed for Fabric there), so do not copy their refmap setup here. [source: active build scripts and Mixin configs]
- `@ExpectPlatform` needs a per-loader class, so its one-line forwarding is forced. [tested]
- 26.1.2: the no-remap build uses one common access widener. Fabric injects it into `shadowJar` with `loom.injectAccessWidener`; Forge and NeoForge convert it on their Shadow tasks through `loom.getForge().convertAccessWideners` and `loom.getNeoForge().convertAccessWideners`. There is no `remapJar` task. [source: active loader build scripts; owner reports successful builds, production rules not independently inspected]
- GeckoLib publishes no common artifact for 1.20.1. Common compiles against the Fabric artifact with `modCompileOnly`. Only `GeoRenderEvent` differs by loader. [tested]

## Libraries and other mods

- 26.1.2: vanilla's `LivingEntityRenderState` has no `partialTick` field (common compile failed on it), though NeoForge-built mods such as Ice and Fire CE read `state.partialTick`, so it comes from NeoForge. [tested for vanilla; NeoForge origin inferred from source]

- Guava `MapMaker().weakKeys()` compares keys by identity and holds values strongly, so a value that references its own key keeps the entry alive. [recalled]
- Maven `VersionRange` reads a bare version as a soft recommendation that matches everything, so it is not a drop-in reader for data where a bare version means an exact one. [recalled]
- GeckoLib's 26.1 branch: `GeoEntityRenderer.createRenderState(entity, partialTick)` is `@ApiStatus.Internal` and final, but not marked for removal. [source]
- Twilight Forest's `EntityEvents.createSkullCandle` skips a sneaking player, so a candle click on a skull needs sneak released, including on a shared fake player. [source, 1.21.x branch]
- Twilight Forest's `AbstractTrophyBlock.use` always consumes the click, so an item's `useOn` never runs on a trophy unless the player sneaks. [recalled]
- GeckoLib 5.4 runs `PerBoneRender` tasks after `RenderUtil.transformToBone`, which ends at the bone's pivot; GeckoLib 5.2 gave them the bone's frame at the model origin. A pose set in a renderer's `preRenderPass` (such as a model scale) is included. [GeckoLib source; tested on 1.21.11]
- Uranus 3.0 (26.1.2): `BasicEntityModel`/`AdvancedEntityModel` are standalone classes, not vanilla `EntityModel`s, drawn with their own `renderToBuffer`; `AdvancedModelBox` still has `boxName`, `getParent()`, and `translateAndRotate(PoseStack)`, and `AdvancedEntityModel.getAllParts()` remains. [Ice and Fire CE 26.1.2 source; Uranus jar signatures]
- Ice and Fire CE 2.2 (26.1.2): most mob renderers extend its `LegacyMobRenderer`, a plain `EntityRenderer` whose state extends `LivingEntityRenderState` but is filled without `LivingEntityRenderer.extractRenderState`. Its `submit` calls `setupAnim` on the shared model, snapshots the box pose for the deferred draw, then runs `LegacyEntityFeature`s (added with public `addLayer`) inside the model pose `LivingEntityRenderer` gives layers. The ghost overrides `submit` but ends with `super.submit`, so `LegacyMobRenderer` features still run for it. The cockatrice renderer extends `EntityRenderer` directly, draws static `ADULT_MODEL`/`BABY_MODEL`, and in 2.2.1 submits its model once through `LegacyMobRenderer.ModelPose.submit` inside the model pose; 2.2-beta.4 called `submitCustomGeometry` directly there. [source, 2.2-beta.4 and 2.2.1-bugfix]
