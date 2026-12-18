# Registration

Format and rules: `INDEX.md`. Paths are under `platform-<version>/`, shortened: `MC/` = `minecraft/net/minecraft/`; `F/` = `forge/net/minecraftforge/`; `FP/` = `forge/minecraft-patched/net/minecraft/`; `N/` = `neoforge/net/neoforged/neoforge/`; `NP/` = `neoforge/minecraft-patched/net/minecraft/`; `FA/` = `fabric-api/`; `FL/` = `fabric-loader/net/fabricmc/loader/`. "All versions" means every release version in `sources.md`, at the loader builds there; lower declared minimum builds are not checked. Sources under "Checked" were read; those under "Versions" were compared by script and reread only where they differ.

### PF-86 Fabric: when does a mod register blocks, block-entity types and sounds?
- Fact: In its `main` entry point, by calling `Registry.register` directly. Entry points run in the order `main`, then `client` on a client or `server` on a dedicated server. Fabric delays vanilla's registry freeze until after them: on a client, at the start of `Minecraft.run`; on a dedicated server, in 1.20.1 just before the server is set up, from 1.21.1 in the server's `Main` after mod initialisation. A sound is a `SoundEvent` (`createVariableRangeEvent`) put in the sound registry. Tags are data files; code only names one with `TagKey.create`.
- Checked: 1.20.1 `FL/impl/game/minecraft/Hooks.java:45-65`, `FA/fabric-registry-sync-v0/net/fabricmc/fabric/mixin/registry/sync/MinecraftServerMixin.java:38-49`, `FA/fabric-registry-sync-v0/net/fabricmc/fabric/mixin/registry/sync/client/MinecraftClientMixin.java:49-56`, `MC/sounds/SoundEvent.java:29`, `MC/tags/TagKey.java:33`; 1.21.1 `FA/fabric-registry-sync-v0/net/fabricmc/fabric/mixin/registry/sync/MainMixin.java:39-48`
- Versions: entry-point order same in 26.3 (compared); `SoundEvent.createVariableRangeEvent` same in 26.3. The dedicated-server freeze hook is at the same point in 1.21.4 to 26.3 (compared by search); the client one there is not yet compared.
- Asked by: batch-001 B15; Cited by: none yet

### PF-87 Forge and NeoForge: when does a mod register blocks, block-entity types and sounds?
- Fact: In `RegisterEvent`, posted once per registry on the mod event bus between an unfreeze and a freeze; `DeferredRegister` is a wrapper that listens for it. NeoForge runs it on the main thread. After registration come config loading, common setup, then sided setup (`FMLClientSetupEvent` or `FMLDedicatedServerSetupEvent`). The setup events are dispatched to mods in parallel, off the main thread; their `enqueueWork` goes back to it.
- Checked: 1.20.1 Forge `F/registries/GameData.java:308-329`; 1.21.1 NeoForge `N/registries/GameData.java:80-133`, `N/internal/CommonModLoader.java:46-87`
- Versions: other versions: the same events exist, order not yet compared.
- Unsettled: how `@Mod`, `@EventBusSubscriber` and parallel dispatch work inside; FML's source is absent on both loaders.
- Asked by: batch-001 B15; Cited by: none yet

### PF-88 What must a block and a block-entity type be given when constructed?
- Fact:
  - Block: from 1.21.4 `BlockBehaviour.Properties` must carry the block's registry key (`setId`) before the block is constructed; otherwise the constructor throws "Block id not set". 1.20.1 and 1.21.1 have no such key.
  - Block-entity type: 1.20.1 and 1.21.1 use vanilla's `BlockEntityType.Builder.of(...).build(type)`. From 1.21.4 the type takes a factory and a set of blocks; that constructor is private in vanilla up to 26.1.2 and public from 26.2.
  - Access while it is private: NeoForge makes it public with an access transformer. Fabric offers `FabricBlockEntityTypeBuilder`, in all versions.
- Checked: 1.20.1 and 1.21.1 vanilla `MC/world/level/block/entity/BlockEntityType.java:281, 293`; 1.21.4 vanilla `MC/world/level/block/state/BlockBehaviour.java:112, 1227-1228, 1354`, `MC/world/level/block/entity/BlockEntityType.java:248`, NeoForge `neoforge/META-INF/accesstransformer.cfg:225-226`; 26.2 vanilla `MC/world/level/block/entity/BlockEntityType.java:18`
- Versions: constructor lines 1.21.8 252, 1.21.11 291, 26.1 285. NeoForge transformer lines 1.21.11 223-224, 26.1 236-237.
- Unsettled: how Forge 1.21.4 to 1.21.11 opens the constructor; its access transformer was not found in the gathered source. A compile check settles it.
- Asked by: batch-001 B15; Cited by: none yet

### PF-89 When and where are commands registered?
- Fact: All loaders fire their event from vanilla's `Commands` constructor: Fabric `CommandRegistrationCallback`, Forge and NeoForge `RegisterCommandsEvent`. `Commands` is built again for every data-pack load, so the callback runs at start-up and at each `/reload`, before the new data is in use. In 1.20.1 it is built on the calling thread. From 1.21.1 it is built in a later stage of background registry loading, so the callback may run on a worker thread.
- Checked: 1.20.1 vanilla `MC/server/ReloadableServerResources.java:72-82`, Fabric `FA/fabric-command-api-v2/net/fabricmc/fabric/mixin/command/CommandManagerMixin.java:44-46`, Forge `FP/commands/Commands.java:228`; 1.21.1 vanilla `MC/server/ReloadableServerResources.java:79-92`; 26.3 vanilla `MC/server/ReloadableServerResources.java:84-98`
- Versions: event lines in `commands/Commands.java`: Forge 1.21.1 255, 1.21.4 260, 1.21.8 288, 1.21.11 304; NeoForge 1.21.1 254, 1.21.4 259, 1.21.8 287, 1.21.11 303, 26.1 305, 26.3 313.
- Unsettled: which thread it is in practice from 1.21.1; logging the thread name in the callback settles it.
- Asked by: batch-001 B15; Cited by: none yet

### PF-90 When and where are key mappings registered?
- Fact: Client only. Fabric: `KeyBindingHelper.registerKeyBinding`, from 26.1 `KeyMappingHelper`; it throws once vanilla's `Options` has been initialised. Forge and NeoForge: `RegisterKeyMappingsEvent`, posted in the `Minecraft` constructor after `Options` exists; from 1.21.8 NeoForge posts it inside the `Options` constructor. It is a mod-bus event; Forge 1.21.11 posts it on the event's own bus. A key's category is a string up to 1.21.8, and a registered `KeyMapping.Category` from 1.21.11.
- Checked: 1.20.1 Fabric `FA/fabric-key-binding-api-v1/net/fabricmc/fabric/impl/client/keybinding/KeyBindingRegistryImpl.java:54`, Forge `F/client/ForgeHooksClient.java:956-957, 1275`, `FP/client/Minecraft.java:457, 586`; 1.21.1 NeoForge `N/client/ClientHooks.java:738-739, 1031`; 1.21.11 vanilla `MC/client/KeyMapping.java`
- Versions: compared by search only. NeoForge 1.21.4 as 1.21.1; `NP/client/Options.java` 1.21.8 1146, 1.21.11 1388, 26.1 1427, 26.3 1499. Forge 1.21.11 `F/client/ForgeHooksClient.java:625-626, 798`.
- Asked by: batch-001 B15; Cited by: none yet

### PF-91 How is a block-entity renderer registered?
- Fact: By giving a factory for the block-entity type to vanilla's `BlockEntityRenderers.register`. The factories are run at every client resource reload, which replaces all renderer objects (PF-98). Fabric mods call that method from the client entry point, through Fabric API's access widener; Fabric's own `BlockEntityRendererRegistry` exists in all versions but is deprecated in favour of it. Forge and NeoForge also post `EntityRenderersEvent.RegisterRenderers` on the mod bus.
- Checked: 1.20.1 vanilla `MC/client/renderer/blockentity/BlockEntityRenderers.java:15-33`, `MC/client/renderer/blockentity/BlockEntityRenderDispatcher.java:125-131`, Fabric `FA/fabric-transitive-access-wideners-v1/fabric-transitive-access-wideners-v1.accesswidener:73`
- Versions: same method in all versions, with a render-state type parameter from 1.21.11. Fabric 26.x ships the deprecated wrapper with the same note, but the widener file itself was not found in the gathered 26.3 source. NeoForge transformer: 1.21.4 line 65, 1.21.11 66, 26.1 62.
- Asked by: batch-001 B15; Cited by: none yet

### PF-92 How is client-only code kept off a dedicated server?
- Fact:
  - Fabric: client code starts from the `client` entry point, which a dedicated server never runs. Loading a class marked `@Environment(CLIENT)` on a dedicated server throws.
  - Forge: `@Mod.EventBusSubscriber(value = Dist.CLIENT, bus = MOD)` on a class limits its listeners to the client.
  - NeoForge: `@Mod(value = id, dist = Dist.CLIENT)` gives a second mod class that is constructed only on a client; `@EventBusSubscriber(value = Dist.CLIENT)` limits listeners.
- Checked: 1.20.1 Fabric `FL/impl/game/minecraft/Hooks.java:45-65`, `FL/impl/transformer/FabricTransformer.java:54-60`; 1.20.1 Forge, used in `F/client/model/data/ModelDataManager.java:34`; 1.21.1 Forge, used in `F/client/ClientForgeMod.java:23`; 1.21.1 NeoForge, used in `N/client/ClientNeoForgeMod.java:47`, `N/client/model/data/ModelDataManager.java:33`
- Versions: Fabric 26.3 same (`FabricTransformer` 63). Forge 1.21.4 to 1.21.11 and NeoForge 1.21.4 to 26.3: not yet compared.
- Unsettled: what Forge and NeoForge do when a dedicated server loads a client class; that code is in FML, whose source is absent. Starting a dedicated server with such a reference settles it.
- Asked by: batch-001 B15; Cited by: none yet

### PF-289 Which server-side loader names change by version?
- Fact, Fabric (names the same in every version unless listed):

| Use | Name | Change |
| --- | --- | --- |
| Ticks | `ServerTickEvents.START_SERVER_TICK`, `END_SERVER_TICK` | none |
| | `START_WORLD_TICK`, `END_WORLD_TICK` | `START_LEVEL_TICK`, `END_LEVEL_TICK` from 26.1 |
| Level load and unload | `ServerWorldEvents` | `ServerLevelEvents` from 26.1 |
| Stopping | `ServerLifecycleEvents.SERVER_STOPPING`, `SERVER_STOPPED`, `SERVER_STARTED` | none |
| Join, leave | `ServerPlayConnectionEvents.JOIN`, `DISCONNECT`, `INIT` | none |
| Click | `UseBlockCallback`, `AttackBlockCallback` | none (parameter `world` named `level` from 26.1) |
| Break | `PlayerBlockBreakEvents.BEFORE`, `AFTER`, `CANCELED` | none (PF-264) |
| Place | none (no Fabric place event) | |
| Item storage | `ItemStorage.SIDED` | none (PF-269) |
| Commands | `CommandRegistrationCallback.register(dispatcher, registryAccess, environment)` | none |
| Payloads | 1.20.1: `ServerPlayNetworking.registerGlobalReceiver(ResourceLocation, PlayChannelHandler)` or `(PacketType<T>, PlayPacketHandler<T>)` with `FabricPacket`; `send(player, id, buf)` or `send(player, FabricPacket)` | from 1.21.1: `registerGlobalReceiver(CustomPacketPayload.Type<T>, PlayPayloadHandler<T>)`, `send(player, CustomPacketPayload)`, and payload types registered with `PayloadTypeRegistry.playC2S()`, `playS2C()` (and the configuration pair); from 26.1 those four are `serverboundPlay()`, `clientboundPlay()`, `serverboundConfiguration()`, `clientboundConfiguration()` |

- Fact, Forge (1.20.1 to 1.21.11; no Forge source for 26.x):

| Use | Name | Change |
| --- | --- | --- |
| Listening | `MinecraftForge.EVENT_BUS.addListener` | from 1.21.8 each event has its own `BUS` field (`Event.BUS.addListener`) and cancelling is by the listener's return value (PF-49, PF-198) |
| Ticks | `TickEvent.ServerTickEvent` and `LevelTickEvent` with `phase` | `.Pre` and `.Post` subclasses from 1.21.1; `TickEvent.Phase` gone in 1.21.11 (PF-265) |
| Stopping | `ServerStoppingEvent` | own `BUS` from 1.21.8 |
| Join, leave | `PlayerEvent.PlayerLoggedInEvent`, `PlayerLoggedOutEvent` | own `BUS` from 1.21.8 |
| Click | `PlayerInteractEvent.RightClickBlock`, `LeftClickBlock` | own `BUS` from 1.21.8 |
| Place | `BlockEvent.EntityPlaceEvent`, `EntityMultiPlaceEvent` | own `BUS` from 1.21.8; in 1.21.11 `BlockEvent` is a sealed interface and `EntityPlaceEvent` a sealed class, still reached as `BlockEvent.EntityPlaceEvent` |
| Break | `BlockEvent.BreakEvent` | PF-262 |
| Capability | `getCapability` override, `ForgeCapabilities.ITEM_HANDLER`, `AttachCapabilitiesEvent` | PF-269, PF-275 |
| Commands | `RegisterCommandsEvent` | own `BUS` from 1.21.8 |
| Payloads | `NetworkRegistry.newSimpleChannel(...)`, `net.minecraftforge.network.simple.SimpleChannel`; `PacketDistributor.PLAYER.with(Supplier<ServerPlayer>)` | from 1.21.1: `ChannelBuilder.named(id).simpleChannel()`, `net.minecraftforge.network.SimpleChannel`, `PacketDistributor.PLAYER.with(ServerPlayer)`; `ChannelBuilder.named(ResourceLocation)` becomes `named(Identifier)` in 1.21.11 with the vanilla rename |

- Fact, NeoForge (1.21.1 to 26.3; names the same unless listed): `ServerTickEvent.Pre`/`Post`, `LevelTickEvent.Post`, `ServerStoppingEvent`, `PlayerEvent.PlayerLoggedInEvent`/`PlayerLoggedOutEvent`, `PlayerInteractEvent.RightClickBlock`/`LeftClickBlock`, `BlockEvent.EntityPlaceEvent`/`EntityMultiPlaceEvent`, `RegisterCommandsEvent`, `RegisterCapabilitiesEvent`, `RegisterPayloadHandlersEvent` with `PayloadRegistrar.playToServer`, `playToClient`, `playBidirectional` (and the configuration and common forms), `PacketDistributor.sendToPlayer` and the other server `sendTo...` methods. Changes: `BlockEvent.BreakEvent` becomes `event.level.block.BreakBlockEvent` in 26.1.2 (PF-263); `Capabilities.ItemHandler.BLOCK` becomes `Capabilities.Item.BLOCK` in 1.21.11 (PF-269); `PacketDistributor.sendToServer` moved to the client-only `ClientPacketDistributor` in 1.21.8 (PF-198).
- Checked: by script, existence of each class and member in every version each loader exists for: Fabric API `fabric-lifecycle-events-v1` (`ServerTickEvents`, `ServerLifecycleEvents`, `ServerWorldEvents`, `ServerLevelEvents`), `fabric-networking-api-v1` (`ServerPlayConnectionEvents`, `ServerPlayNetworking`, `PayloadTypeRegistry`), `fabric-events-interaction-v0` (`UseBlockCallback`, `AttackBlockCallback`, `PlayerBlockBreakEvents`), `fabric-command-api-v2/.../CommandRegistrationCallback.java`, `fabric-transfer-api-v1/.../ItemStorage.java`; Forge `F/event/TickEvent.java`, `F/event/server/ServerStoppingEvent.java`, `F/event/entity/player/PlayerEvent.java`, `F/event/entity/player/PlayerInteractEvent.java`, `F/event/level/BlockEvent.java`, `F/event/RegisterCommandsEvent.java`, `F/network/` (`NetworkRegistry`, `ChannelBuilder`, `SimpleChannel`, `PacketDistributor`); NeoForge `N/event/tick/ServerTickEvent.java`, `N/event/server/ServerStoppingEvent.java`, `N/event/entity/player/PlayerEvent.java`, `N/event/entity/player/PlayerInteractEvent.java`, `N/event/level/BlockEvent.java`, `N/event/RegisterCommandsEvent.java`, `N/network/event/RegisterPayloadHandlersEvent.java`, `N/network/registration/PayloadRegistrar.java`, `N/network/PacketDistributor.java`, `N/capabilities/RegisterCapabilitiesEvent.java`
- Versions: all compared for existence and names. Signatures were read only where cited; the handler parameter types of the Forge and NeoForge payload registration were not compared.
- Unsettled: handler signatures of payload registration per version (read each `PayloadRegistrar` and `SimpleChannel.messageBuilder` if a shim needs them).
- Asked by: batch-023 question 5; Cited by: none yet
