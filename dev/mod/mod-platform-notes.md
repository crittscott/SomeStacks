# Some Stacks platform notes

Additional evidence recorded in this checkout. Each evidence mark retains its original scope; it does not establish verification on another version.

### Data and block entities

- 1.20.1: `BlockItem` merges a stack's `BlockEntityTag` into the block entity and calls `load`, and heads are not an op-only block entity. A creative player needs no operator rights to supply that NBT, so a `load` that keeps a whole compound stores and rebroadcasts whatever was sent. [recalled]
- 1.20.1: an empty block-entity update tag reaches the client as no tag, and the client then skips the load, so state that clears to "save nothing" must still put something in the update tag or clients keep the old state. [tested in game on Fabric: a sheared plain head kept its eyes; the packet's empty-to-null step is recalled]
- 1.20.1: `ItemStack.save` writes `id`, `Count`, and a copy of the stack's data under `tag`. A filled container block item (a shulker box) carries its contents in `tag.BlockEntityTag.Items`, a banner item its `Patterns` in `tag.BlockEntityTag`, and written and writable books their text in `tag.pages`. `BlockItem.BLOCK_ENTITY_TAG` and `WrittenBookItem.TAG_PAGES` name those keys, and `LightEngine.MAX_LEVEL` is the light maximum, 15. [recalled]
- 1.20.1: `ResourceLocation.isValidNamespace` is private; test a namespace with `ResourceLocation.tryBuild(namespace, "x") != null`. [tested: compile error]
- 1.20.1: `PackMetadataSection` is a class built from a description and one `int` pack format, with no codec; its `TYPE` serializer is a `MetadataSectionType` whose `toJson` writes the section and whose `getMetadataSectionName` is `pack`. Later versions replace it with a codec record carrying supported-format ranges. [recalled]
- A non-special recipe needs an unlock advancement, or `doLimitedCrafting` blocks it and the recipe book never offers it. The path is `data/<ns>/advancements/recipes/...` on 1.20.1 and uses the `advancement` directory on later versions. [tested on 1.20.1]

### Commands

- 1.20.1: a distant command spawn can return true from `tryAddFreshEntityWithPassengers` while an immediate `getEntity(UUID)` does not return that entity. Treating this lookup as an insertion failure discards accepted distant spawns. [tested in game: fixed-distance cutoff in Minecraft and Animania authoring grids; diagnostic confirmed this branch]
- Brigadier evaluates `requires` at parse time for each execution, but the client's copy of the tree is only resent on login, reload, and permission change, not on `/gamemode`. Mutable state in `requires` gives stale tab completion. [recalled]
- `StringArgumentType.word()` stops at `:`, and `FloatArgumentType` accepts a dot only, whatever the locale. [recalled]

## Architectury and Loom

- 1.20.1: common Mixins compile in `common/src/main/java` and need their own refmap, named (e.g. `<modid>-common.refmap.json`) by `loom.mixin.defaultRefmapName` in common; each loader module's refmap covers only Mixins compiled there. The common Mixin config names no `refmap` key, so development runs resolve it by Mojang names; Architectury's production transforms add the refmap to the config, and Forge's transform rewrites it to SRG names, which Forge runs on. A wrong refmap surfaces only at runtime, so check a production-jar launch after changing this. [tested]
- `@ExpectPlatform` needs a per-loader class, so its one-line forwarding is forced. [tested]
- Forge receives the Fabric access widener converted to an access transformer at remap time; one file serves both loaders. [tested] Loom's `forge { convertAccessWideners = true; extraAccessWideners.add <widener name> }` does the conversion by filling `remapJar`'s `atAccessWideners`. [recalled]
- GeckoLib publishes no common artifact for 1.20.1. Common compiles against the Fabric artifact with `modCompileOnly`. Only `GeoRenderEvent` differs by loader. [tested]

## Libraries and other mods

- Maven `VersionRange` reads a bare version as a soft recommendation that matches everything, so it is not a drop-in reader for data where a bare version means an exact one. [recalled]
- Twilight Forest's `AbstractTrophyBlock.use` always consumes the click, so an item's `useOn` never runs on a trophy unless the player sneaks. [recalled]
- GeckoLib 4: the entity compile-render-layers event fires for every `GeoEntityRenderer`, non-living entities included. `BakedGeoModel` is a record and `GeoBone` defines `equals`, so two baked models of the same structure compare equal; key caches by identity. [recalled]

- Twilight Forest 1.20.x: `twilightforest.client.model.tileentity` contains `UrGhastTrophyModel` with face part `body`, `AlphaYetiTrophyModel` with `main`, and `KnightPhantomTrophyModel` with `helmet`. [source: published model files in the [1.20.x source tree](https://github.com/TeamTwilight/twilightforest/tree/1.20.x/src/main/java/twilightforest/client/model/tileentity)]

## For modkit

- 1.20.1: `BlockState.onPlace` and `onRemove` are called only from `LevelChunk.setBlockState`, and only when the level is not client-side. [source: Forge 47.4.0 official-mapped sources, read with owner permission]
- 1.20.1: `BlockEntity.setChanged()` calls `level.blockEntityChanged(pos)` and, for a non-air state, `level.updateNeighbourForOutputSignal(pos, block)`; use `level.blockEntityChanged` alone to mark data dirty without notifying comparators. [source: Forge 47.4.0 official-mapped sources, read with owner permission]
- 1.20.1: `ServerGamePacketListenerImpl.handleUseItemOn` runs `ServerPlayerGameMode.useItemOn` only when `level.mayInteract(player, pos)`; `useItemOn` fires Forge's `RightClickBlock`, then returns before `BlockState.use` for spectators, then (on Forge, unless `useItem` is `DENY`) runs `onItemUseFirst` before `BlockState.use`. Calling `useItemOn` directly, as GameTests do, skips the `mayInteract` check. [source: Forge 47.4.0 official-mapped sources, read with owner permission]
- Forge 1.20.x: `ModConfigEvent` is posted only on the mod event bus of the container that registered the `ModConfig` (`ModConfig.fireEvent` → `ModContainer.dispatchConfigEvent` → `FMLModContainer`'s handler posting on its own bus). [source: published MinecraftForge 1.20.x `fmlcore` and `javafmllanguage` sources, read with owner permission]
- Fabric API 1.20.1 (`fabric-events-interaction-v0`): the client fires `UseBlockCallback` from a Mixin in `MultiPlayerGameMode.useItemOn`, after the spectator check and before vanilla sends the packet. A non-`PASS` result ends vanilla's handling; `SUCCESS` alone first sends `ServerboundUseItemOnPacket`, so a block click an earlier client listener takes with `SUCCESS` still reaches the server, while `CONSUME` or `FAIL` sends nothing. [source: Fabric API `1.20.1` branch, `ClientPlayerInteractionManagerMixin.interactBlock`] The `UseBlockCallback` invoker stops at the first non-`PASS` listener. [recalled]
- Fabric API 1.20.1: a typed `ClientPlayNetworking` receiver (`registerGlobalReceiver(PacketType, ...)`) runs on the render thread and passes `client.player` unchecked, so a packet received during login reaches it with a null player. [source: Fabric API 1.20.1 published source]
- Fabric 1.20.1: a custom block model that draws from block entity data (`FabricBakedModel` with `isVanillaAdapter() == false`, emitting through `emitBlockQuads`) renders only when a Fabric Renderer API implementation is installed. Fabric's own Indigo provides one, but Sodium replaces Indigo without providing one (Indium adds it), so with Sodium alone such a model draws nothing. Content-driven geometry that must render under any graphics mod stays in a block entity renderer. [source: Fabric API 1.20.1 published source; Sodium behavior recalled]
- 1.20.1 Fabric (Fabric API 0.92 `fabric-gametest-api-v1`) and Forge 47: a static vanilla `@GameTestGenerator` method returning `TestFunction`s registers its tests on both loaders: on Fabric in a `fabric-gametest` entrypoint class with a public no-argument constructor that does not implement `FabricGameTest`, and on Forge in a `@GameTestHolder` class that is also the GameTest mod's `@Mod` class. The structure id passed to `TestFunction` is used as given (`somestacks:somestacks_empty`), and generated tests in batches `somestacks`, `somestacks.commands`, and `somestacks.gallery_budget` all run. [tested: Fabric and Forge `runGameTestServer`, every generated test counted]
