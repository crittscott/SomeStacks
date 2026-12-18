# Threads and sides

Format and rules: `INDEX.md`. Paths are under `platform-<version>/`, shortened: `MC/` = `minecraft/net/minecraft/`; `F/` = `forge/net/minecraftforge/`; `FP/` = `forge/minecraft-patched/net/minecraft/`; `N/` = `neoforge/net/neoforged/neoforge/`; `NP/` = `neoforge/minecraft-patched/net/minecraft/`; `FA/` = `fabric-api/`; `FN/` = `fabric-api/fabric-networking-api-v1/net/fabricmc/fabric/`; `FE/` = `fabric-api/fabric-lifecycle-events-v1/net/fabricmc/fabric/`. "All versions" means every release version in `sources.md`, at the loader builds there; lower declared minimum builds are not checked. Sources under "Checked" were read; those under "Versions" were compared by script and reread only where they differ.

### PF-108 Which threads call into a mod?
- Fact:

| Thread | What it calls |
| --- | --- |
| Server thread | ticks, commands, server events, block and block-entity methods of a server level, block-entity load and save (PF-27) |
| Client game thread, which is also the render thread | client ticks, client packets after hand-off, block entities of the client level, block-entity renderers (PF-101), GUI |
| Netty threads | payload decoding; payload handlers in the cases of PF-78 to PF-80; some Fabric disconnect callbacks (PF-113) |
| Background workers ("Worker-Main") | chunk meshing (PF-105), server light (PF-109), world generation, the prepare half of reload listeners (PF-110) |
| Not settled | config reload events on Forge and NeoForge (PF-111); command registration from 1.21.1 (PF-89) |

  - On a server level, `getBlockEntity` called from any thread but the level's own returns null. On a client level there is no such check.
- Checked: 1.20.1 vanilla `MC/Util.java:85, 131-150`, `MC/world/level/Level.java:151, 564-572`, `MC/server/MinecraftServer.java:248`, `MC/client/Minecraft.java:706`, `MC/server/level/ChunkMap.java:192-200`
- Versions: 26.3 same (`MC/util/Util.java:106, 200-208`, `MC/world/level/Level.java:150, 693-701`, `MC/server/MinecraftServer.java:302`, `MC/client/Minecraft.java:890`). The other versions were compared only for the points in the entries named.
- Asked by: batch-001 B20; Cited by: none yet

### PF-109 On which thread does the light engine ask blocks questions?
- Fact:
  - Server: on a background worker. `checkBlock` only queues a task; the light tasks run one at a time on the worker pool.
  - Client: on the client thread, after queued light data is applied.
  - Forge and NeoForge pass the level and position to `getLightEmission` there. On the server, a block entity lookup through that level returns null off-thread (PF-108), and a chunk lookup through it waits for the server thread.
  - 1.20.1 and 1.21.1 also pass the level to `getLightBlock` and the occlusion shape.
  - The test in `setBlock` that decides whether to relight (PF-67) runs on the thread that sets the block.
- Checked: 1.20.1 vanilla `MC/server/level/ThreadedLevelLightEngine.java:54-67, 180-212`, `MC/server/level/ChunkMap.java:192-200`, `MC/server/level/ServerChunkCache.java:139-140, 291`, `MC/world/level/lighting/LightEngine.java:66-92`, `MC/client/renderer/LevelRenderer.java:1142-1144`; the `BlockLightEngine` patch in Forge 1.20.1 and 1.21.11, NeoForge 1.21.1 and 26.3
- Versions: the server class has the same structure in 1.21.1, 1.21.11 and 26.1, and is identical from 26.1 to 26.3; 1.21.4 and 1.21.8 not yet compared. Later versions pass no level to the light block and occlusion calls (PF-67). 26.3 runs client light from `MC/client/multiplayer/ClientLevel.java:492-494`.
- Asked by: batch-001 B20, B22; Cited by: PF-67

### PF-110 On which thread do resource and data-pack reload callbacks run?
- Fact:
  - A listener built on `SimplePreparableReloadListener` runs `prepare` on a background worker and `apply` on the game thread of its side: the client thread for resource packs, the server thread for data packs. No `apply` runs until every listener has prepared; they apply in registration order.
  - Server data packs: the new data replaces the old on the server thread after that. Fabric's `START_DATA_PACK_RELOAD` fires at the start of `reloadResources`, on the caller's thread; `END_DATA_PACK_RELOAD` when the reload completes.
  - Forge and NeoForge add server listeners through `AddReloadListenerEvent`, called `AddServerReloadListenersEvent` on NeoForge from 1.21.4.
- Checked: 1.20.1 vanilla `MC/server/packs/resources/SimplePreparableReloadListener.java:8-28`, `MC/server/packs/resources/SimpleReloadInstance.java:30-93`, `MC/server/MinecraftServer.java:1376-1418`, `MC/client/Minecraft.java:581, 888`, Fabric `FE/mixin/event/lifecycle/MinecraftServerMixin.java:89-98`, Forge `F/event/ForgeEventFactory.java:809`
- Versions: the listener has the same prepare and apply split in all versions; its `reload` parameters change in 1.21.4 (no profilers) and 1.21.11 (a shared state object). NeoForge 1.21.1 `N/event/EventHooks.java:819`, 1.21.11 816, 26.3 838.
- Asked by: batch-001 B20; Cited by: none yet

### PF-111 On which thread do config-file reload callbacks run?
- Fact: Fabric has no config system. Forge and NeoForge have `ModConfigEvent.Reloading`. Forge's documentation says it can fire at any time and may not be on the server or client thread. NeoForge's own listener for it takes a lock, queues the bytes, and sends them later from another hook.
- Checked: 1.20.1 Forge `F/fml/event/config/ModConfigEvent.java:35-46` (documentation); 26.3 NeoForge `N/network/ConfigSync.java:73-129`
- Versions: the event exists in Forge 1.21.1 (41) and 1.21.11 (31); the thread is not compared.
- Unsettled: which thread posts the event. The code that does is in FML, whose source is absent. Logging the thread name in a listener settles it.
- Asked by: batch-001 B20; Cited by: none yet

### PF-112 What runs when a server stops, and on which thread?
- Fact:
  - All of it runs on the server thread. After the tick loop ends, `stopServer` closes the network, saves and disconnects the players, then saves the levels. Added 2026-12-16: the chunks are unloaded and saved in a loop before the final `saveAllChunks` (PF-137).
  - Fabric: `SERVER_STOPPING` at the start of `stopServer`, `SERVER_STOPPED` at its end. `stopServer` is called in a `finally`, so `SERVER_STOPPING` also fires after a crash.
  - Forge and NeoForge: `ServerStoppingEvent` after a normal end of the tick loop, before `stopServer`; it does not fire after a crash. `ServerStoppedEvent` in the `finally`, after `stopServer`, in both cases.
  - From 1.21.11 `stopServer` first closes the packet queue; handing a packet to the server thread after that throws (PF-77).
- Checked: 1.20.1 vanilla `MC/server/MinecraftServer.java:563-583, 650-710`, Forge `FP/server/MinecraftServer.java:723-751`, Fabric `FE/mixin/event/lifecycle/MinecraftServerMixin.java:54-61`; 1.21.11 vanilla `MC/server/MinecraftServer.java:652-671, 737-813`; 26.3 vanilla same file `:628-647, 708-785`
- Versions: stopping and stopped lines: Forge 1.21.1 749 and 775, 1.21.4 769 and 795, 1.21.8 758 and 784, 1.21.11 813 and 835; NeoForge 1.21.1 750 and 776, 1.21.4 772 and 798, 1.21.8 760 and 786, 1.21.11 818 and 840, 26.1 812 and 834, 26.2 805 and 827, 26.3 792 and 814. Fabric 1.21.11 and 26.3 same.
- Unsettled: whether every connected player's logout event (PF-113) fires during a stop. The disconnect handling does its work only if the player's channel has already closed (1.20.1 `MC/network/Connection.java:503-516`, `MC/server/network/ServerGamePacketListenerImpl.java:352-356`). Stopping a server with a player on it settles it.
- Asked by: batch-001 B20; Cited by: none yet

### PF-113 On which thread do disconnect callbacks run?
- Fact:
  - Vanilla: a closed channel is noticed on the Netty thread, but `onDisconnect` runs on the game thread of its side, from the next connection tick or from an explicit disconnect.
  - Server, Forge and NeoForge: `PlayerLoggedOutEvent` fires in `PlayerList.remove`, on the server thread.
  - Client, Forge and NeoForge: `ClientPlayerNetworkEvent.LoggingOut` fires in the client's disconnect method, on the client thread, before its player and level are cleared. It can also fire with no player; its fields may then be null.
  - Fabric, `ServerPlayConnectionEvents.DISCONNECT` and `ClientPlayConnectionEvents.DISCONNECT`: fired once, either when the channel closes, on the Netty thread, or from the disconnect handling, on the game thread, whichever comes first.
- Checked: 1.20.1 vanilla `MC/network/Connection.java:132-134, 274-291, 503-516`, `MC/server/network/ServerConnectionListener.java:168-191`, `MC/client/multiplayer/ClientPacketListener.java:809-821`, `MC/server/network/ServerGamePacketListenerImpl.java:1146-1154`, Forge `FP/server/players/PlayerList.java:395`, `FP/client/Minecraft.java:2177-2216`, Fabric `FN/impl/networking/AbstractNetworkAddon.java:127-131`, `FN/mixin/networking/ClientConnectionMixin.java:88-93`; 26.3 NeoForge `NP/client/Minecraft.java:2205-2256`
- Versions: Fabric 1.21.1 `ClientConnectionMixin` 70-82, 26.1 `ConnectionMixin` 89-101, the rest the same. Client logout call: Forge 1.21.1 2204, 1.21.4 2142, 1.21.8 2189, 1.21.11 2258; NeoForge 1.21.1 2208, 1.21.4 2156, 1.21.8 2200, 1.21.11 2283, 26.1 2297, 26.2 2179, 26.3 2221. Server logout call: Forge 1.21.1 364, 1.21.4 337, 1.21.8 344, 1.21.11 312; NeoForge 1.21.1 370, 1.21.4 344, 1.21.8 353, 1.21.11 322, 26.1 316, 26.2 312, 26.3 316.
- Asked by: batch-001 B20; Cited by: principles AR-11

### PF-114 Single-player: what do the client and server threads share?
- Fact:
  - One process: every static field, including the built-in registries with their `Block`, `Item` and `BlockEntityType` objects, and each mod's static state.
  - The integrated server has its own "Server thread", as a dedicated server does. Server and client levels are separate objects, so their chunks, players and block entities are too.
  - Client code can reach the server object through `Minecraft.getSingleplayerServer()`.
  - Leaving a world stops the server, not the process, so static state outlives it. The client goes on drawing frames while it waits for the server to stop.
  - The integrated server pauses when the client is paused. In 1.21.11 and later it also pauses while it has no players.
- Checked: 1.20.1 vanilla `MC/server/MinecraftServer.java:248`, `MC/client/Minecraft.java:2411`, `MC/client/server/IntegratedServer.java:79-95, 196-220`, Forge `FP/client/Minecraft.java:2177-2216`; 1.21.11 vanilla `MC/client/server/IntegratedServer.java:111-121`
- Versions: 1.21.1 to 1.21.8 have no pause without players. 26.1 and 26.3 as 1.21.11.
- Asked by: batch-001 B21; Cited by: none yet

### PF-115 Single-player: do packets over the local connection share objects between the two threads?
- Fact:
  - 1.20.1: yes. The local connection has no encoder or decoder, so the packet object itself is handed over. A block-entity data packet, for example, carries the same `CompoundTag` object that `getUpdateTag` returned on the server.
  - From 1.21.1: no. The local connection has the same packet encoder and decoder as a remote one; only the length framing is left out. The receiver gets its own decoded copy.
- Checked: 1.20.1 vanilla `MC/network/Connection.java:400-410`, `MC/server/network/ServerConnectionListener.java:131-140`, `MC/network/protocol/game/ClientboundBlockEntityDataPacket.java:20-46`; 1.21.1 vanilla `MC/network/Connection.java:539-582`
- Versions: 1.21.4 (551-562), 1.21.8 (543-554), 1.21.11 (496-520) and 26.3 (458-493) keep the same local pipeline method. NeoForge's documentation says the same of its payloads (`N/network/event/RegisterPayloadHandlersEvent.java:28`, 1.21.1 to 26.3).
  - 1.20.1, mod payloads: Fabric and Forge write them to a buffer in the send call, and only the buffer is handed over, so the mod's own objects are not shared (PF-185).
  - Corrected 2026-12-16: the mod payload line was unsettled before.
- Asked by: batch-001 B21; Cited by: principles AR-11

### PF-116 How does a mod tell which side it is on?
- Fact: There are two different questions.
  - Which program is running: Fabric `FabricLoader.getInstance().getEnvironmentType()`; Forge and NeoForge `FMLEnvironment.dist`, on NeoForge 1.21.11 and later `FMLEnvironment.getDist()`. In single-player the answer is "client", also for code on the server thread.
  - Which side a piece of code serves: `level.isClientSide()`, on every loader and version. The field `isClientSide` is public up to 1.21.8 and private in 1.21.11 and later.
  - With no level at hand, Forge and NeoForge have `EffectiveSide`. Both create the server thread in the thread group `SidedThreadGroups.SERVER`, and NeoForge its server Netty threads too.
- Checked: 1.20.1 vanilla `MC/world/level/Level.java:108, 160-161`, Fabric `FA/fabric-registry-sync-v0/net/fabricmc/fabric/mixin/registry/sync/MinecraftServerMixin.java:40` (use), Forge `FP/server/MinecraftServer.java:269`; 1.21.1 NeoForge `NP/server/MinecraftServer.java:283`, `NP/server/network/ServerConnectionListener.java:58-63`, `N/common/CommonHooks.java:1567` (use)
- Versions: `isClientSide()` 1.21.1 167, 1.21.8 171, 1.21.11 and 26.1 160, 26.3 164. Thread group: Forge 1.21.11 301; NeoForge 1.21.11 305, 26.1 320, 26.3 317.
- Unsettled: what `EffectiveSide` answers on a background worker or a Netty thread; its source (FML) is absent on both loaders. Logging it from a mesh or light callback settles it.
- Asked by: batch-001 B21; Cited by: none yet

### PF-285 On which threads are the shape methods of a `dynamicShape` block called?
- Fact: A `dynamicShape` block has no per-state cache, so each query below calls the block's `getShape` or `getCollisionShape` with a real level and position, on the thread that asks. (Without `dynamicShape` the same answers come from the cache built at start-up.) The loaders add no threads of their own to these paths.
  - Server thread: entity movement and collisions of server entities, pathfinding (`WalkNodeEvaluator`, PF-71, PF-278), support and sturdy-face tests (`isFaceSturdy`, `getBlockSupportShape`), explosions, block updates.
  - Server light worker (the `light` mailbox of `ChunkMap`, run on the background executor), 1.20.1 and 1.21.1 only: `LightEngine.getLightBlock` and `checkBlock` ask `state.getLightBlock(level, pos)`, which for a block that cannot occlude (`noOcclusion`) asks `propagatesSkylightDown(level, pos)`, whose default calls `getShape(level, pos)` (PF-274). The sky-light sources (`ChunkSkyLightSources`) ask the same when a chunk is initialised for light, with the chunk itself as the level, on a world-generation or loading worker, and on the server thread when a block is set. From 1.21.4 `getLightBlock` and `propagatesSkylightDown` are stored per state at start-up with an empty level, and the light engine reads no shape of a block that cannot occlude.
  - Client section-building workers (`ChunkRenderDispatcher` / `SectionRenderDispatcher` executor; on the render thread for sections rebuilt at once): ambient occlusion of a neighbouring block's model calls `getShadeBrightness(level, pos)` on the positions around it, whose default calls `isCollisionShapeFullBlock(level, pos)`, that is `getCollisionShape` of our block with the section's copy of the level (`RenderChunkRegion`). This is in every version (`ModelBlockRenderer` to 1.21.11, `BlockModelLighter` from 26.1). The same code reads `isViewBlocking` (default `isSuffocating`, which asks `blocksMotion` first and is false for a block that is not `isSolid`) and the face shapes of blocks that can occlude only.
  - Client render thread: movement and collisions of client entities and the local player, the hit test and outline (`getShape`, `getInteractionShape`), and the client light engine (not threaded: `LevelRenderer` runs `runLightUpdates` on the render thread), which in 1.20.1 and 1.21.1 asks `propagatesSkylightDown(level, pos)` as on the server.
- Checked: 1.20.1 vanilla `MC/world/level/block/state/BlockBehaviour.java:198-307, 564-580, 673-680, 893-903`, `MC/world/level/lighting/LightEngine.java:43-82`, `MC/world/level/lighting/ChunkSkyLightSources.java:132-139`, `MC/world/level/chunk/ChunkAccess.java:463-464`, `MC/world/level/chunk/ChunkStatus.java:261`, `MC/world/level/chunk/LevelChunk.java:469`, `MC/server/level/ChunkMap.java:192-196`, `MC/client/renderer/block/ModelBlockRenderer.java:284-304, 721-798`, `MC/client/multiplayer/ClientChunkCache.java:41`, `MC/client/renderer/LevelRenderer.java:1144`; 1.21.4 vanilla `ModelBlockRenderer.java:720-797`, `BlockBehaviour.java:556-580`; 26.3 vanilla `MC/client/renderer/block/BlockModelLighter.java:261-266` and its `getShadeBrightness` calls
- Versions: by search in 1.21.1, 1.21.4, 1.21.11, 26.1 and 26.3. The worker reads happen whenever a neighbouring block with ambient occlusion is meshed, not only when the block itself is.
- Asked by: batch-023 question 1; Cited by: none yet
