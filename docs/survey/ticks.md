# Server tick order and saving

Format and rules: `INDEX.md`. Paths are under `platform-<version>/`, shortened: `MC/` = `minecraft/net/minecraft/`; `FP/` = `forge/minecraft-patched/net/minecraft/`; `NP/` = `neoforge/minecraft-patched/net/minecraft/`; `FE/` = `fabric-api/fabric-lifecycle-events-v1/net/fabricmc/fabric/`. "All versions" means every release version in `sources.md`, at the loader builds there; lower declared minimum builds are not checked. Sources under "Checked" were read; those under "Versions" were compared by script and reread only where they differ.

### PF-133 In what order does a server tick run, and where do the tick events fire?
- Fact: One server tick, in order:
  1. Server start hook: Forge's and NeoForge's server tick event before the tick; Fabric `START_SERVER_TICK`.
  2. Data-pack tick functions.
  3. For each level in turn (overworld first), steps a to i:
     - a. Level start hook. Forge and NeoForge post theirs just before `ServerLevel.tick`; Fabric's `START_WORLD_TICK` is at the start of it.
     - b. World border, weather, sleep, then game time (PF-135).
     - c. Scheduled block ticks, scheduled fluid ticks, raids.
     - d. Chunk source: mob spawning and random ticks, the broadcast of changed blocks (PF-29), entity tracking, then chunk unloads with their saves.
     - e. Block events.
     - f. Entity ticks.
     - g. Block-entity ticks. Steps f and g are skipped once the level has had no players and no forced chunks for 300 ticks.
     - h. Entity section manager (loads, saves and unloads entities).
     - i. Level end hook. Fabric `END_WORLD_TICK` at the end of `ServerLevel.tick`; Forge's and NeoForge's level tick event after the tick, just after it returns.
  4. Connections (each player's own tick is here), then the player list. From 1.21.1, waiting chunks are then sent to players.
  5. Autosave, if due.
  6. Server end hook: Forge's and NeoForge's server tick event after the tick; Fabric `END_SERVER_TICK`. These are the last thing in `tickServer`.
  - So a level end hook comes after that level's broadcast, unloads and block-entity ticks, but before the later levels tick and before autosave. The server end hook comes after all of them, autosave included. Blocks changed in a server end hook are broadcast in the next tick; so are blocks a level end hook changes in its own level.
  - Fabric's level hooks are named `START_LEVEL_TICK` and `END_LEVEL_TICK` from 26.1.
  - No tick hook fires while the server is paused. Dedicated server, 1.21.4 and later: when empty for the configured time, `tickServer` autosaves once and then returns before the hooks. Single-player: while the game is paused (PF-136).
  - While `/tick freeze` is on (from 1.21.1), game time, scheduled ticks, block events and block-entity ticks stop, but the broadcast, unloads, autosave and all the hooks still run.
- Checked: 1.20.1 vanilla `MC/server/MinecraftServer.java:827-850, 883-925`, `MC/server/level/ServerLevel.java:316-401`, `MC/server/level/ServerChunkCache.java:337-411`, `MC/client/server/IntegratedServer.java:78-111`; 1.20.1 Forge `FP/server/MinecraftServer.java:867-893, 950-960`; 1.21.1 NeoForge `NP/server/MinecraftServer.java:950-982, 1070-1080`; 1.20.1 Fabric `FE/mixin/event/lifecycle/MinecraftServerMixin.java:64-72`, `FE/mixin/event/lifecycle/ServerWorldMixin.java:31-40`; 1.21.4 vanilla `MC/server/MinecraftServer.java:937-981`; 26.3 vanilla `MC/server/level/ServerLevel.java:361-475`, `MC/server/level/ServerChunkCache.java:314-402`
- Versions: same order in all versions and loaders. Lines of autosave and of the server event after the tick: Forge 1.21.1 966, 980; 1.21.4 1009, 1022; 1.21.8 998, 1011; 1.21.11 1058, 1071. NeoForge 1.21.1 967, 981; 1.21.4 1012, 1025; 1.21.8 1000, 1013; 1.21.11 1063, 1076; 26.1 1027, 1040; 26.3 1007, 1020. Fabric 26.3 `MinecraftServerMixin` 77-85, `ServerLevelMixin` 33-42.
- Asked by: batch-004 G2; Cited by: none yet

### PF-134 Is a player's use-item-on packet handled between ticks or during one?
- Fact: Outside `tickServer` in every version, with one exception for 1.20.1 to 1.21.8.
  - 1.20.1 to 1.21.8: the packet is queued as a server task. Tasks run while the server waits for the next tick: after the server end hook of one tick, before the server start hook of the next.
  - Exception, 1.20.1 to 1.21.8: queued tasks also run wherever the server thread waits through the server's own `managedBlock`, for example during a data-pack reload. If that happens inside a tick, a packet can be handled there. Waiting for a chunk does not do this: it runs only the chunk source's own tasks.
  - 1.21.11 and later: the packet goes into a `PacketProcessor` queue, which is emptied once per loop, just before `tickServer`. That is before the server start hook. Packets are no longer handled in the wait or inside `managedBlock`.
  - In all versions the handler sees the game time of the previous tick, and its changes are broadcast in the next level tick.
  - A save can come between the handling and the next end hook: the single-player pause save, the chunk unload and early saves of the next tick, and, for the server end hook, autosave (PF-136).
- Checked: 1.20.1 vanilla `MC/network/protocol/PacketUtils.java:18-46`, `MC/server/MinecraftServer.java:650-713, 744-778`; 1.21.11 vanilla `MC/network/PacketProcessor.java:12-64`, `MC/server/MinecraftServer.java:1048-1058`; 26.3 vanilla `MC/server/MinecraftServer.java:708-788, 990-1000`
- Versions: 1.21.1 to 1.21.8 as 1.20.1; 26.1 to 26.3 as 1.21.11.
- Asked by: batch-004 G2; Cited by: none yet

### PF-135 When in a tick does a level's game time advance?
- Fact: In the overworld's `ServerLevel.tick`, by one, after weather and sleep and before scheduled block ticks. The other levels do not advance it: they read the overworld's value, and tick after it, so every level's scheduled ticks see the new time. Functions scheduled with `/schedule` run at that moment. The server start hook and the overworld's level start hook see the old time; the other levels' start hooks and every end hook see the new time. It does not advance while ticking is frozen or the server is paused.
- Checked: 1.20.1 vanilla `MC/server/level/ServerLevel.java:336-346, 408-417`, `MC/world/level/storage/DerivedLevelData.java:44-46, 109-110`; 26.3 vanilla `MC/server/level/ServerLevel.java:389-398, 482-490`
- Versions: same in all versions. From 26.1 the server's clocks are separate and advance before any level ticks (`MC/server/MinecraftServer.java` 26.1 `tickChildren`, 1089-1152).
- Asked by: batch-004 G2; Cited by: none yet

### PF-136 Where in the server tick are chunks saved?
- Fact:
  - Unload saves: in each level's chunk-source step, after the broadcast and before block events, entities and block entities (PF-133, step d). In the same place at most 20 changed chunks per tick are saved early, without unloading.
  - Autosave: near the end of `tickServer`, after all levels, connections and players. Every 6000 ticks in 1.20.1; later at an interval the server computes from its tick rate. It saves every visible chunk that is marked unsaved; to 1.21.1 it skips a chunk saved within the last 10 seconds.
  - Between the end of a level's block-entity ticks and its level end hook: nothing saves block chunks. Only the entity sections are handled.
  - Between the end of a level's block-entity ticks and the server end hook: the later levels save their own chunks in their own ticks, and autosave saves all levels. So autosave runs before the server end hook and after every level end hook.
  - Other saves: `/save-all`, wherever the command runs. Single-player: one full save when the server becomes paused, at the start of `tickServer` before any hook; from 1.21.11 having no players also counts as paused. Dedicated server, 1.21.4 and later: one autosave when it pauses for being empty. 26.1 and later: one full save at server start. Dedicated server, 1.21.11 and later: a save asked for through the management interface.
  - Fabric has `BEFORE_SAVE` and `AFTER_SAVE` around `saveAllChunks`, from 1.21.1. They do not fire for unload saves or early saves.
- Checked: 1.20.1 vanilla `MC/server/MinecraftServer.java:836-842`, `MC/server/level/ChunkMap.java:454-571`, `MC/server/level/ServerChunkCache.java:337-350`, `MC/client/server/IntegratedServer.java:78-97`; 1.21.4 vanilla `MC/server/MinecraftServer.java:937-991`, `MC/server/level/ChunkMap.java:444-573`; 1.21.11 vanilla `MC/client/server/IntegratedServer.java:110-123`; 26.3 vanilla `MC/server/dedicated/DedicatedServer.java:273`, `MC/client/server/IntegratedServer.java:110, 131-143`; 26.3 Fabric `FE/mixin/event/lifecycle/MinecraftServerMixin.java:114-122`
- Versions: compared in all versions. Early saves are picked from all visible chunks to 1.21.1, and from 1.21.4 from the list of chunks that became unsaved (PF-131).
- Asked by: batch-004 G3; Cited by: none yet

### PF-137 At server stop, what is the last hook before the levels are saved?
- Fact:
  - Fabric: `SERVER_STOPPING`, at the start of `stopServer`, also after a crash.
  - Forge and NeoForge: `ServerStoppingEvent`, before `stopServer`, only after a normal end of the tick loop. After a crash there is no server event before the saving.
  - After that, `stopServer` saves the players and takes them out of the server. It then repeats the chunk-source step of every level, without the level tick around it and so without tick hooks, until no chunk work is left. In that loop the chunks are unloaded: each is saved first, and its block entities get `setRemoved` after (PF-128). Only then does it call `saveAllChunks` and close the levels.
  - While that loop waits, queued server tasks can still run.
  - Fabric's `BEFORE_SAVE` (from 1.21.1) therefore fires, at a stop, when the loop has already saved and unloaded chunks. `ServerWorldEvents.UNLOAD` fires after the saving.
  - Some hooks run for each chunk just before its save inside the loop: Fabric `CHUNK_UNLOAD` and `BLOCK_ENTITY_UNLOAD`, and Forge `ChunkEvent.Unload`. NeoForge `ChunkEvent.Unload` is before the save in 1.21.1 and after it from 1.21.4. `onChunkUnloaded` and `setRemoved` are always after the save. The same holds for unloads while the server runs.
- Checked: 1.20.1 vanilla `MC/server/MinecraftServer.java:563-619`, `MC/server/level/ChunkMap.java:500-509, 543-571`; 1.20.1 Forge `FP/server/level/ChunkMap.java:546-552`; 1.20.1 Fabric `FE/mixin/event/lifecycle/MinecraftServerMixin.java:54-57, 84-87`, `FE/mixin/event/lifecycle/ThreadedAnvilChunkStorageMixin.java:44-51`; 1.21.1 NeoForge `NP/server/level/ChunkMap.java:531-537`; 1.21.4 NeoForge `NP/server/level/ChunkMap.java:553-559`
- Versions: lines of the stopping events are in PF-112. `stopServer` same order in all versions (26.3 628-683). Unload order: NeoForge the same from 1.21.4 to 26.3; Forge 1.21.1 524-530, 1.21.4 545-551, 1.21.8 541-547, 1.21.11 537-543.
- Asked by: batch-004 G3; Cited by: none yet

### PF-265 Forge and NeoForge: which level tick event is posted after `ServerLevel.tick`?
- Fact:
  - Forge 1.20.1: `TickEvent.LevelTickEvent` with `phase == TickEvent.Phase.END`, posted on `MinecraftForge.EVENT_BUS` by `ForgeEventFactory.onPostLevelTick`.
  - Forge 1.21.1 and 1.21.4: `TickEvent.LevelTickEvent.Post` (a subclass), posted on `MinecraftForge.EVENT_BUS`.
  - Forge 1.21.8 and 1.21.11: `TickEvent.LevelTickEvent.Post`, posted on its own `TickEvent.LevelTickEvent.Post.BUS`.
  - NeoForge 1.21.1 to 26.3: `net.neoforged.neoforge.event.tick.LevelTickEvent.Post`, posted on `NeoForge.EVENT_BUS` by `EventHooks.fireLevelTickPost`.
  - On both loaders it is posted in `MinecraftServer.tickChildren` for each level right after that level's tick, on server and client levels alike (the event carries the level; Forge also a `LogicalSide`).
- Checked: 1.20.1 Forge `forge/net/minecraftforge/event/ForgeEventFactory.java:953-956`, `forge/net/minecraftforge/event/TickEvent.java:24, 74`, `FP/server/MinecraftServer.java:960`; 1.21.1 Forge `ForgeEventFactory.java:820-822`, `TickEvent.java:95-121`; 1.21.11 Forge `ForgeEventFactory.java:776-778`, `FP/server/MinecraftServer.java:1186`; 1.21.1 NeoForge `neoforge/net/neoforged/neoforge/event/EventHooks.java:999-1001`, `neoforge/net/neoforged/neoforge/event/tick/LevelTickEvent.java:20, 62`, `NP/server/MinecraftServer.java:1070-1080`; 26.3 NeoForge `EventHooks.java:1010-1012`, `NP/server/MinecraftServer.java:1132-1142`
- Versions: Forge 1.21.4 `ForgeEventFactory.java:812-814`, 1.21.8 `:791-793`. No Forge source for 26.1 and later. See PF-133 for the whole tick order.
- Asked by: batch-019 L4; Cited by: none yet

### PF-276 Is there an event when a server level is unloaded before the server stops?
- Fact: No event fires for a server level unloading while the server runs, because vanilla unloads server levels only while stopping. The unload events fire inside `MinecraftServer.stopServer`: after the server-stopping event (posted when the tick loop ends) and after `saveAllChunks`, once per level, just before `level.close()`.
  - Forge: `LevelEvent.Unload` (`MinecraftForge.EVENT_BUS` in 1.20.1; through `ForgeEventFactory.onLevelUnload` from 1.21.1; on `LevelEvent.Unload.BUS` in 1.21.11).
  - NeoForge: `LevelEvent.Unload` on `NeoForge.EVENT_BUS`. On both Forge and NeoForge the same event also fires on the client when the client level is replaced or left.
  - Fabric: `ServerWorldEvents.UNLOAD` `(MinecraftServer, ServerLevel)` to 1.21.11; `ServerLevelEvents.UNLOAD` from 26.1; fired from a mixin just before `ServerLevel.close()` in `stopServer`.
- Checked: 1.20.1 Forge `FP/server/MinecraftServer.java:595-640, 723`; 1.21.1 NeoForge `NP/server/MinecraftServer.java:609-660, 750`; 1.21.11 Forge `forge/net/minecraftforge/event/ForgeEventFactory.java:841`, `FP/server/MinecraftServer.java:667-706, 813`; 26.3 NeoForge `NP/server/MinecraftServer.java:650-690, 792`; 1.20.1 Fabric API `FE/mixin/event/lifecycle/MinecraftServerMixin.java:86`; 26.3 Fabric API `FE/mixin/event/lifecycle/MinecraftServerMixin.java:94-97`
- Versions: compared in 1.20.1, 1.21.1, 1.21.11 and 26.3 on each loader. See PF-133 to PF-137 for the stop order.
- Asked by: batch-020 Q-5; Cited by: none yet
