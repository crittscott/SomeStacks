# Networking

Format and rules: `INDEX.md`. Paths are under `platform-<version>/`, shortened: `MC/` = `minecraft/net/minecraft/`; `F/` = `forge/net/minecraftforge/`; `FP/` = `forge/minecraft-patched/net/minecraft/`; `N/` = `neoforge/net/neoforged/neoforge/`; `NP/` = `neoforge/minecraft-patched/net/minecraft/`; `FN/` = `fabric-api/fabric-networking-api-v1/net/fabricmc/fabric/`; `FR/` = `fabric-api/fabric-registry-sync-v0/net/fabricmc/fabric/`. "All versions" means every release version in `sources.md`, at the loader builds there; lower declared minimum builds are not checked. Sources under "Checked" were read; those under "Versions" were compared by script and reread only where they differ.

### PF-77 How does vanilla move a received packet to the game thread?
- Fact: A packet is decoded and first handled on a Netty thread. Its handler starts with `PacketUtils.ensureRunningOnSameThread`, which, off the game thread, queues the packet for the game thread and throws to stop the first run. The queued packet is dropped if the listener no longer accepts messages (it has disconnected). From 1.21.11 the queue is a separate `PacketProcessor`, emptied by the server in its tick loop and by the client in `runTick` just before its other queued tasks. Once closed (server stop), scheduling on it throws `RejectedExecutionException`.
- Checked: 1.20.1 vanilla `MC/network/protocol/PacketUtils.java:18-46`; 1.21.11 vanilla `MC/network/protocol/PacketUtils.java:22-31`, `MC/network/PacketProcessor.java:12-64`, `MC/server/MinecraftServer.java:345, 653, 1053`, `MC/client/Minecraft.java:1266-1268`
- Versions: 1.21.1 to 1.21.8 as 1.20.1, testing `shouldHandleMessage`. 26.1 to 26.3 as 1.21.11 (`PacketProcessor` identical 26.1 to 26.3).
- Asked by: batch-001 B14; Cited by: none yet

### PF-78 Fabric: on which thread does a payload handler run?
- Fact:
  - 1.20.1, raw `PlayChannelHandler` (buffer form): the Netty thread, both sides. On the client the buffer is released after the call.
  - 1.20.1, typed `FabricPacket` form: decoded on the Netty thread; the handler runs on the game thread through `server.execute` / `client.execute`, if the connection still accepts messages.
  - 1.21.1 to 1.21.8, play payloads: decoded on the Netty thread; the handler always runs on the game thread through `server.execute` / `client.execute`. There is no accepting-messages test, so it can run after the disconnect.
  - 1.21.11 and later, play payloads: Fabric puts the packet on vanilla's `PacketProcessor`, so the handler runs on the game thread, in order with vanilla packets, and is dropped after a disconnect (PF-77).
  - From 1.21.1, configuration-phase handlers: the Netty thread. From 1.21.11 a handler that throws vanilla's `RunningOnDifferentThreadException` is run again on the game thread.
  - Corrected 2026-12-16: the configuration-phase line covered only 1.21.1 to 1.21.8.
- Checked: 1.20.1 `FN/mixin/networking/ServerPlayNetworkHandlerMixin.java:61-66`, `FN/mixin/networking/client/ClientPlayNetworkHandlerMixin.java:58-63`, `FN/impl/networking/server/ServerPlayNetworkAddon.java:79-87`, `FN/impl/networking/client/ClientPlayNetworkAddon.java:84-97`, `FN/api/networking/v1/ServerPlayNetworking.java:99-123`, `FN/api/client/networking/v1/ClientPlayNetworking.java:90-110`; 1.21.1 `FN/impl/networking/server/ServerPlayNetworkAddon.java:68-72`, `FN/impl/networking/client/ClientPlayNetworkAddon.java:69-73`, `FN/impl/networking/server/ServerConfigurationNetworkAddon.java:105-107`; 26.1 `FN/mixin/networking/ServerGamePacketListenerImplMixin.java:63-73`, `FN/mixin/networking/client/ClientCommonPacketListenerImplMixin.java:49-71`
- Versions: 1.21.4 and 1.21.8 as 1.21.1; 1.21.11, 26.1.1 to 26.3 as 26.1. Payload types are registered with `PayloadTypeRegistry.playC2S()/playS2C()` from 1.21.1, renamed `serverboundPlay()/clientboundPlay()` in 26.1; registering one twice throws.
- Asked by: batch-001 B14; Cited by: none yet

### PF-79 Forge: on which thread does a payload handler run?
- Fact: Forge dispatches on the Netty thread, before vanilla's hand-off. A consumer registered with `consumerMainThread` is queued to the game thread; `consumerNetworkThread` runs on the Netty thread. In 1.20.1 a plain `registerMessage` consumer also runs on the Netty thread. `Context.enqueueWork` runs the work at once if already on the game thread, otherwise submits it to that side's task queue, not to vanilla's `PacketProcessor`, also in 1.21.11. From 1.21.1 a payload whose flow does not match the thread's logical side disconnects.
- Checked: 1.20.1 `FP/client/multiplayer/ClientPacketListener.java:2030-2032`, `FP/server/network/ServerGamePacketListenerImpl.java:1719-1721`, `F/network/simple/SimpleChannel.java:253-292`, `F/network/NetworkEvent.java:205-215`; 1.21.1 `F/network/SimpleChannel.java:253-343`, `F/event/network/CustomPayloadEvent.java:104-115`, `F/common/ForgeHooks.java:1133-1143`, `FP/client/multiplayer/ClientCommonPacketListenerImpl.java:150-154`, `FP/server/network/ServerCommonPacketListenerImpl.java:86-87`
- Versions: 1.21.4, 1.21.8 and 1.21.11 as 1.21.1 (1.21.8 turns the event into a record).
- Asked by: batch-001 B14; Cited by: none yet

### PF-80 NeoForge: on which thread does a payload handler run?
- Fact: The game thread by default (`HandlerThread.MAIN`); `PayloadRegistrar.executesOn(HandlerThread.NETWORK)` selects the Netty thread. Dispatch happens on the Netty thread, before vanilla's hand-off, and the default wraps the handler in `enqueueWork`. In 1.21.1 to 1.21.8 `enqueueWork` uses the game's task queue, or runs at once if already on the game thread. From 1.21.11 it uses vanilla's `PacketProcessor`, to which NeoForge adds a method taking a `Runnable`.
- Checked: 1.21.1 `N/network/registration/PayloadRegistrar.java:31-171`, `N/network/handling/MainThreadPayloadHandler.java:13-18`, `N/network/handling/ServerPayloadContext.java:29-44`, `N/network/handling/ClientPayloadContext.java:28-43`, `NP/client/multiplayer/ClientCommonPacketListenerImpl.java:158-168`, `NP/server/network/ServerCommonPacketListenerImpl.java:103-104`; 1.21.11 `NP/network/PacketProcessor.java:36-43`
- Versions: 1.21.4 as 1.21.1. From 1.21.8 client handlers may be registered separately in `RegisterClientPayloadHandlersEvent`, so common code can register a clientbound payload without a handler; start-up fails if one is left without a client handler (1.21.8 `N/client/network/registration/ClientNetworkRegistry.java:60-94`). `PayloadRegistrar` is the same from 1.21.8 to 26.3.
- Asked by: batch-001 B14; Cited by: none yet

### PF-81 Fabric: how is a missing or different mod on the other side noticed?
- Fact:
  - Fabric has no protocol version and no channel mismatch check. Each side tells the other which channels it can receive; `canSend` answers from that list. A payload on a channel with no receiver is ignored by Fabric.
  - Only registry sync refuses a connection: a client that lacks registry entries the server has disconnects itself. Single-player owners are skipped.
  - A client without Fabric's registry sync: 1.20.1 sends to it anyway; 1.21.1 lets it join silently; from 1.21.4 the server disconnects it, unless every synced registry is marked optional.
  - The channel list arrives before the play phase, so `canSend` is already right at the `JOIN` event: in 1.20.1 through a login query, from 1.21.1 through a configuration task.
- Checked: 1.20.1 `FN/impl/networking/NetworkingImpl.java:48-83`, `FR/impl/registry/sync/RegistrySyncManager.java:76, 319-386`; 1.21.1 `FN/impl/networking/CommonPacketsImpl.java:45-106`, `FR/impl/registry/sync/RegistrySyncManager.java:81-84`; 26.3 `FR/impl/registry/sync/RegistrySyncManager.java:74-94, 129-135`
- Versions: 1.21.4 (85), 1.21.8, 1.21.11 (87) and 26.1 to 26.2 (89) as 26.3.
- Asked by: batch-001 B14; Cited by: principles AR-19

### PF-82 Forge: how is a missing or different mod on the other side noticed?
- Fact:
  - Each channel has a version and a test of the other side's version. The lists are exchanged before play (1.20.1 in the login handshake, later in the configuration phase), and a failed test disconnects.
  - 1.20.1: the version is a string, and each side tests with its own predicate. A channel is optional if its predicate accepts the absent and vanilla markers. Missing registry entries also disconnect.
  - 1.21.1 to 1.21.11: the version is an integer, and the default test is equality. `optional()` allows absence on both sides. `optionalServer()` in fact lets a server accept clients that lack the channel, and `optionalClient()` lets a client join a server that lacks it. This is the opposite of their documentation.
  - The predicate names change meaning: in 1.20.1 `clientAcceptedVersions` is run on the client against the server's version; from 1.21.1 it is run on the server against the client's version.
  - Channels must be registered before the network lock, the last mod-loading state; later registration throws.
- Checked: 1.20.1 `F/network/NetworkRegistry.java:67-135`, `F/network/HandshakeHandler.java:180-193, 237-251, 285-317`, `F/server/ServerLifecycleHooks.java:171`, `F/common/ForgeStatesProvider.java:27`; 1.21.1 `F/network/ChannelBuilder.java:66-136, 191-197`, `F/network/NetworkRegistry.java:87-122`, `F/network/ForgePacketHandler.java:111-144`
- Versions: 1.21.4, 1.21.8 and 1.21.11 as 1.21.1.
- Corrected 2026-12-16: what `optionalServer()` and `optionalClient()` do (`F/network/ChannelBuilder.java:108-136`, `F/network/NetworkRegistry.java:87-122`). No document cites this entry.
- Asked by: batch-001 B14; Cited by: none yet

### PF-83 NeoForge: how is a missing or different mod on the other side noticed?
- Fact:
  - Payloads are compared in the configuration phase. A payload not marked optional and missing on one side disconnects. Version strings must be exactly equal, also for optional payloads that both sides have. An optional payload missing on one side is turned off.
  - A vanilla or other-loader peer is refused if any payload is not optional.
  - Sending a payload the peer did not negotiate throws `UnsupportedOperationException`; `hasChannel` answers first. Receiving an un-negotiated payload disconnects.
  - Payloads are registered in `RegisterPayloadHandlersEvent`, posted at the end of mod loading.
- Checked: 1.21.1 `N/network/registration/NetworkRegistry.java:125-133, 253-288, 352-470, 535-616`, `N/network/negotiation/NetworkComponentNegotiator.java:55-181`, `N/internal/CommonModLoader.java:86`
- Versions: same behaviour in 1.21.4 to 26.3.
- Asked by: batch-001 B14; Cited by: none yet

### PF-84 When can a server first send a play payload to a joining player?
- Fact:
  - The server's play listener is created and the login packet sent inside `PlayerList.placeNewPlayer`, on the server thread. A payload sent after that login packet reaches a client that has a level and player.
  - Fabric `ServerPlayConnectionEvents.JOIN` fires inside `placeNewPlayer`, after the login packet and before the player is added to the level (1.20.1: at the brand packet; later: at the abilities packet). The client's `JOIN` fires when it has finished handling the login packet.
  - Forge and NeoForge `PlayerLoggedInEvent` fires near the end of `placeNewPlayer`, after the player is added to the level.
  - From 1.21.1 a configuration phase comes before; `placeNewPlayer` runs when the client acknowledges its end.
- Checked: 1.20.1 `FN/mixin/networking/PlayerManagerMixin.java:30-33`, `FP/server/players/PlayerList.java:190-295`; 1.21.1 vanilla `MC/server/network/ServerConfigurationPacketListenerImpl.java:135-153`, `MC/client/multiplayer/ClientConfigurationPacketListenerImpl.java:114-142`, Forge `FP/server/players/PlayerList.java:179-268`, NeoForge `NP/server/players/PlayerList.java:183-274`
- Versions: same order in later versions (`PlayerLoggedInEvent`: Forge 1.21.4 241, 1.21.8 247, 1.21.11 221; NeoForge 1.21.4 248, 1.21.8 255, 1.21.11 231, 26.1 227, 26.2 227, 26.3 231). Fabric's injection point is the same from 1.21.1 to 26.3.
- Asked by: batch-001 B14; Cited by: none yet

### PF-85 For comparison: do the loaders sync configs at login?
- Fact:
  - Fabric: it has no config system.
  - Forge: server-type config files are sent whole at login (1.20.1) or in a configuration task (later). No re-send on change was found.
  - NeoForge: server-type files are sent whole in a configuration task. From 1.21.8 a file changed while the server runs is re-sent to connected players, and a local connection is skipped. 26.3 renames the types: `SERVER` becomes `SYNCED`, `COMMON` becomes `LOCAL`.
- Checked: 1.20.1 Forge `F/network/ConfigSync.java:29-44`, `F/network/HandshakeHandler.java:324-329`; 1.21.1 Forge `F/network/tasks/SyncConfigTask.java:36-46`; 1.21.1 NeoForge `N/network/ConfigSync.java:25-43`; 26.3 NeoForge `N/network/ConfigSync.java:45-129`, `N/common/NeoForgeEventHandler.java:78`
- Versions: Forge 1.21.4 to 1.21.11 as 1.21.1; NeoForge 1.21.4 as 1.21.1, 1.21.8 to 26.2 as 26.3 except the type names.
- Asked by: batch-001 B16; Cited by: none yet

### PF-179 Forge: what does the player see when the mod is missing or its version differs?
- Fact, with channels that accept only the same version:

| Case | Who ends it, and when | What the player sees |
| --- | --- | --- |
| Client refuses the server's version, or the server lacks the mod | client; 1.20.1 login phase, later configuration phase | 1.20.1: `ModMismatchDisconnectedScreen`. Later: the plain screen, see below |
| Server refuses the client's version, or the client lacks the mod | server, in the same phase; it first sends the list of mismatches | the same in each version |
| Vanilla, Fabric or other client | server, at the first packet | the plain disconnect screen, with the literal "This server has mods that require Forge to be installed on the client. Contact your server admin for more details." |
| Forge client, vanilla server | nobody. `canConnectToVanillaServer` only sets the mark in the server list | nothing |

  - 1.20.1, the mismatch screen: different versions are listed as "you have" and "server has". If the server lacks the mod, the heading says that the server is missing mods; if the client lacks it, that the client is missing them. The numbers are the mods' versions, not the channel versions. If only the channel version differs, both columns show the same number.
  - 1.21.1 to 1.21.11, all cases: the player sees the plain `DisconnectedScreen`, titled "Connection Lost", with the literal text "Connection closed - mismatched mod channel list". It names no mod, version or side. The mismatch screen is opened only by the login-phase listener, but the comparison runs in the configuration phase, whose listener opens the plain screen. No other code opens it.
  - 1.21.1 to 1.21.11, what the unused screen would show. Different versions: the "you have" column is always empty, because a map with string keys is asked with a `ResourceLocation`; "server has" shows the channel number that the refusing side received, which is the client's own number if the server refused. Server lacks the mod: `data.mods().get(namespace)` is null, because the map holds the server's mods, and `.name()` is called on it: `NullPointerException` while the screen is made. Client lacks the mod: the heading says that the server lacks it.
  - Order: the client tests the versions first, then the server, then registry contents are compared. If entries are missing on the client, the client closes with "Failed to synchronize registry data from server, closing connection", on the mismatch screen in 1.20.1 and on the plain screen later. Entries missing on the server never end a connection.
  - No channel option supplies a text. A client mod can replace the screen in `ScreenEvent.Opening`. A mod can also accept every version in its tests and compare for itself: 1.20.1 in a login message (`GatherLoginPayloadsEvent`), later in a configuration task (`GatherLoginConfigurationTasksEvent`). In 1.20.1 the order of login messages between channels is not fixed.
- Checked: 1.20.1 `F/network/HandshakeHandler.java:180-325`, `F/server/ServerLifecycleHooks.java:162-185`, `F/network/ConnectionData.java:86-115`, `F/network/NetworkRegistry.java:42, 82-90`, `F/client/ForgeHooksClient.java:874`, `F/client/gui/ModMismatchDisconnectedScreen.java`; 1.21.1 `F/network/ForgePacketHandler.java:60-300`, `F/network/tasks/ForgeNetworkConfigurationHandler.java`, `F/server/ServerLifecycleHooks.java:162-189`, `FP/client/Minecraft.java:1056`
- Versions: 1.21.4, 1.21.8 and 1.21.11 as 1.21.1.
  - The screen's only opener is `F/client/ForgeHooksClient.java` `onClientDisconnect` (1.21.1 `:1013`, 1.21.4 `:869`, 1.21.8 `:797`, 1.21.11 `:807`), called only from `FP/client/multiplayer/ClientHandshakePacketListenerImpl.java` (1.21.1 `:215`, 1.21.4 `:214`, 1.21.8 `:213`, 1.21.11 `:214`). The plain screen: `FP/client/multiplayer/ClientCommonPacketListenerImpl.java` (1.21.1 `:291-311`, 1.21.4 `:290-307`, 1.21.8 `:359-376`, 1.21.11 `:358-375`). The screen's columns: `F/client/gui/ModMismatchDisconnectedScreen.java:115-185`; the null value is used at `:141` (1.21.11 `:142`).
- Corrected 2026-12-16: the entry said that the mismatch screen is also shown from 1.21.1. Recheck ADR-5, which cites this entry.
- Unsettled: read, not run.
- Asked by: batch-010 N1, batch-011 P1; Cited by: ADR-5

### PF-180 NeoForge: what does the player see when the mod is missing or its version differs?
- Fact: the server compares the payload lists at the start of the configuration phase, and it ends the connection in both directions.
  - Both on NeoForge, payload not optional: the server sends the reason per payload, then disconnects with "Incompatible client! Please use NeoForge <version>" (vanilla key `multiplayer.disconnect.incompatible`). The client shows `ModMismatchDisconnectedScreen` instead, one line per channel: `Channel of mod "X" failed to connect: <reason>`. The reasons are "This channel is missing on the server side, but required on the client!", the same with the sides exchanged, and "The client wants the payload to be version: A, but the server wants it to be version: B!".
  - Names and versions both different: only names are reported, and versions are not compared. The negotiator first drops optional payloads missing on the other side. If any client payload is then unknown to the server, it returns "missing on the server side" for those. Otherwise, if any server payload is unknown to the client, it returns "missing on the client side". Only if all ids match does it compare directions, then versions.
  - The comparison covers the payloads of all mods together, so another mod's missing payload hides a version difference. Configuration and play payloads are compared separately, and the first list that fails ends it.
  - The version strings appear as the mod registered them. From 1.21.1 to 1.21.11 A and B are exchanged: A is the server's version. Corrected in 26.1.
  - Vanilla or other client: the server disconnects with "You are trying to connect to a server that is running NeoForge, but you are not. Please install NeoForge Version: <version> to connect to this server." The text carries a fallback, so a vanilla client can show it.
  - NeoForge client, vanilla server: the client disconnects itself when the brand payload arrives: "You are trying to connect to a server that is not running NeoForge, but you have mods that require it. A connection could not be established."
  - Order: payload comparison, then NeoForge's registry sync, then vanilla's registry data, then tasks added in `RegisterConfigurationTasksEvent`. Registry entries unknown to the client: the client disconnects with "The server send registries with unknown keys: ..." on the plain screen.
  - No option supplies a text. A client mod can replace the screen in `ScreenEvent.Opening`. Payloads marked `optional()` are let through when missing, but a mod's own comparison in a configuration task then runs after the registry sync.
- Checked: 1.21.1 `N/network/registration/NetworkRegistry.java:352-560`, `N/network/negotiation/NetworkComponentNegotiator.java:55-181`, `N/network/ConfigurationInitialization.java`, `NP/server/network/ServerConfigurationPacketListenerImpl.java:85-150`, `NP/client/multiplayer/ClientConfigurationPacketListenerImpl.java:176-212`, `N/network/handlers/ClientPayloadHandler.java:59-95`, `N/client/gui/ModMismatchDisconnectedScreen.java`, `NP/client/Minecraft.java:1060`; 26.1 `NetworkComponentNegotiator.java:174-180`
- Versions: 1.21.4 to 26.3 as 1.21.1, except the exchanged versions. `ScreenEvent.Opening` is posted from `Gui` from 26.2 (26.3 `NP/client/gui/Gui.java:265`).
- Added 2026-12-16: the two lines on names and versions. `NetworkComponentNegotiator.java` is the same in 1.21.1 to 1.21.8, only renamed in 1.21.11, and in 26.1 to 26.3 differs only in the exchanged versions. Recheck ADR-5.
- Unsettled: read, not run.
- Asked by: batch-010 N1, batch-011 P2; Cited by: ADR-5

### PF-181 Fabric: what does the player see when the mod is missing or its version differs?
- Fact: Fabric compares no versions (PF-81). Without a check by the mod:
  - Client lacks the mod, has Fabric API: registry sync disconnects the client itself, with a translated text: "Received %d registry entries that are unknown to this client. This is usually caused by a mismatched mod set between the client and server...", then the related namespaces. 1.20.1: in the play phase, after the join; from 1.21.1 in the configuration phase.
  - Vanilla client: 1.20.1 and 1.21.1, it joins. From 1.21.4 the server disconnects it with a literal English text: "This server requires Fabric Loader and Fabric API installed on your client!", the namespaces, and "Contact the server's administrator for more information!".
  - Server lacks the mod (Fabric or vanilla): nothing ends the connection.
  - Both have the mod with different versions: nothing, unless registry entries are unknown to the client.
  - A check written by the mod supplies its own text, on either side, and can run before registry sync (PF-183).
- Checked: 1.20.1 `FR/impl/registry/sync/FabricRegistryInit.java:29`, `FR/impl/registry/sync/RegistrySyncManager.java`, `FR/impl/client/registry/sync/FabricRegistryClientInit.java`; 1.21.1 `FabricRegistryInit.java:34`; 1.21.4 `RegistrySyncManager.java:85`, `FR/impl/client/registry/sync/ClientRegistrySyncHandler.java`
- Versions: 1.21.8 to 26.3 as 1.21.4.
- Unsettled: read, not run; also what a 1.20.1 vanilla client does when it meets unknown block ids.
- Asked by: batch-010 N1; Cited by: none yet

### PF-182 Can a disconnect text name the side to update, and can it be read without the mod's language file?
- Fact:
  - Yes to the second, in every version: `Component.translatableWithFallback(key, fallback, args)`. The fallback is sent inside the disconnect packet. A client that has the key shows its own language, any other shows the fallback with the arguments filled in.
  - A text made on the client (the mod is there, the server is wrong) needs no fallback.
  - The side that makes the text can name the older side only if it knows both version numbers. On Fabric it can, from a login query answer (1.20.1), from the peer's list of channel ids if the id contains the number, or from a payload (PF-183). Forge's screen lists both versions but does not say which side must change; NeoForge's line does likewise (PF-180).
- Checked: vanilla `MC/network/chat/Component.java` 1.20.1 `:171-176, 260, 374`, 1.21.1 `:184-189`, 26.3 `:158-163`; `MC/network/chat/contents/TranslatableContents.java` 1.20.1 `:53`, 1.21.1 `:42, 100`, 26.3 `:44`
- Versions: method present in all versions, by search.
- Asked by: batch-010 N1; Cited by: none yet

### PF-183 Fabric: how can a mod compare a version before play?
- Fact, 1.20.1, login query:
  - The server sends a query in `ServerLoginConnectionEvents.QUERY_START`; the client answers through a `ClientLoginNetworking` receiver. Login waits for every answer. A client without the mod, or without Fabric, answers "not understood", and the server's handler is told so. The server can then call `handler.disconnect(text)`. This comes before registry sync.
  - A server without the mod sends no query. The client sees only that none came, and can test `ClientPlayNetworking.canSend` at the play `JOIN` event.
- Fact, from 1.21.1, configuration phase:
  - Fabric first exchanges the lists of configuration channels, then fires `ServerConfigurationConnectionEvents.BEFORE_CONFIGURE` on the server. On the client `ClientConfigurationConnectionEvents.START` fires when the server's list arrives, or at the brand payload from a server without Fabric. In both events `canSend` and `getSendable` are already right, so either side can disconnect with its own text.
  - `getSendable` gives all channel ids of the peer, so a version number written in a channel id can be read without sending a payload. A number can also be sent in a payload by a configuration task.
  - A vanilla client answers Fabric's ping, so `BEFORE_CONFIGURE` fires for it too, with no channels. A vanilla server never sends a list; `START` fires at its brand payload.
  - The client's `START` comes before registry sync. On the server, registry sync is itself a `BEFORE_CONFIGURE` listener, so a mod's check is first only if registered earlier or in an event phase ordered before the default one.
  - After a disconnect in `BEFORE_CONFIGURE` no early task is started. `BEFORE_CONFIGURE` and `START` normally run on the Netty thread.
- Fact, one source for 1.21.1 to 26.3: the events, `registerGlobalReceiver`, `canSend`, `getSendable`, `send`, `addTask` and `completeTask` keep their names. Changed in 26.1: `PayloadTypeRegistry.configurationS2C/configurationC2S/playS2C/playC2S` to `clientboundConfiguration/serverboundConfiguration/clientboundPlay/serverboundPlay`; `createS2CPacket` to `createClientboundPacket`; `Context.networkHandler()` to `packetListener()`. The id class is renamed in 1.21.11 (PF-117). A check by `canSend` needs of these only the registration call.
- Checked: 1.20.1 `FN/impl/networking/server/ServerLoginNetworkAddon.java:72-190`, `FN/impl/networking/client/ClientLoginNetworkAddon.java:60-110`; 1.21.1 `FN/impl/networking/server/ServerConfigurationNetworkAddon.java:60-108`, `FN/impl/networking/client/ClientConfigurationNetworkAddon.java:57-91`, `FN/mixin/networking/ServerConfigurationNetworkHandlerMixin.java`, `FN/mixin/networking/ServerCommonNetworkHandlerMixin.java`, `FR/impl/registry/sync/FabricRegistryInit.java:34`; 26.3 the same classes
- Versions: 1.21.4 to 26.2 compared by script.
- Unsettled: read, not run.
- Asked by: batch-010 N2; Cited by: none yet

### PF-184 Can one payload class and one encoder serve all loaders and versions?
- Fact, 1.21.1 to 26.3: yes, for vanilla's `CustomPacketPayload` with a `Type<T>` and a `StreamCodec<? super RegistryFriendlyByteBuf, T>`. The three loaders take these same objects. `StreamCodec` only gains longer `composite` forms. The one name that changes is the id class (`Identifier` from 1.21.11). Registration differs:

| Loader | Call for a play payload to the client | Buffer |
| --- | --- | --- |
| Fabric | `PayloadTypeRegistry.playS2C().register(type, codec)` (from 26.1 `clientboundPlay()`), on both sides; receiver separately with `registerGlobalReceiver` | `RegistryFriendlyByteBuf` in play, `FriendlyByteBuf` in configuration |
| NeoForge | `PayloadRegistrar.playToClient(type, codec, handler)`; from 1.21.8 also without handler | the same |
| Forge, 1.21.1 to 1.21.11 | `ChannelBuilder.named(id)...payloadChannel().play().clientbound().add(type, codec, handler)`, or `simpleChannel()` with the class in place of the type | the same |

  - On Forge the payload still needs a channel, which holds the version. Fabric has no version; NeoForge has one per registrar.
- Fact, 1.20.1: `CustomPacketPayload`, `StreamCodec` and `RegistryFriendlyByteBuf` do not exist. Fabric: raw `FriendlyByteBuf` with a channel id, or `FabricPacket` with `write(FriendlyByteBuf)` and a `PacketType` holding the reading function. Forge: `SimpleChannel.registerMessage(index, class, encoder, decoder, consumer)`, with `BiConsumer<MSG, FriendlyByteBuf>` and `Function<FriendlyByteBuf, MSG>`. A pair of plain methods `write(FriendlyByteBuf)` and `read(FriendlyByteBuf)` fits all of these, and `StreamCodec.ofMember` later.
- Checked: 1.20.1 `FN/api/networking/v1/FabricPacket.java`, `F/network/simple/SimpleChannel.java:67-113`; 1.21.1 vanilla `MC/network/protocol/common/custom/CustomPacketPayload.java`, `MC/network/codec/StreamCodec.java`, Fabric `FN/impl/networking/PayloadTypeRegistryImpl.java`, Forge `F/network/PayloadChannel.java`, `F/network/SimpleChannel.java`, `F/network/NetworkProtocol.java`, NeoForge `N/network/registration/PayloadRegistrar.java`
- Versions: compared by script. `PayloadRegistrar` 1.21.11 and 26.3 read.
- Asked by: batch-010 N3; Cited by: none yet

### PF-185 When and where are payloads encoded and decoded, and what if that fails?
- Fact, encoding:
  - 1.20.1, Fabric and Forge: in the send call, on the calling thread, into a buffer.
  - From 1.21.1, all loaders: later, on the Netty thread, from the payload object itself. A payload that refers to changeable data is read there while the game thread goes on.
- Fact, decoding: on the Netty thread, in all versions and loaders. Forge decodes inside its dispatch, the others in vanilla's packet decoder.
- Fact, single-player: yes, a payload is encoded and decoded. 1.20.1: only the buffer is handed over, not the mod's object. From 1.21.1 the local connection has the full encoder and decoder (PF-115).
- Fact, decoding throws: the receiving side disconnects. The text is "Internal Exception: <exception>" (`disconnect.genericReason`). A server sends it to the client first. An encoding error ends the connection of the sending side in the same way.
- Fact, bytes left over: Fabric and NeoForge from 1.21.1: `IOException`, "Packet ... was larger than I expected, found N bytes extra", and the connection ends. Forge in all versions, and Fabric 1.20.1: ignored silently.
- Fact, size of one payload, checked by vanilla's packet class in 1.20.1 and by Forge later: 1,048,576 bytes to the client, 32,767 to the server. Fabric and NeoForge have no such check for registered payloads from 1.21.1; the packet limits in PF-186 hold.
- Checked: 1.20.1 vanilla `MC/network/Connection.java:137-180`, Fabric `FN/api/networking/v1/ServerPlayNetworking.java:434-442`, `FN/impl/networking/client/ClientPlayNetworkAddon.java:84-97`, `FN/impl/networking/AbstractChanneledNetworkAddon.java:95-105`, Forge `F/network/simple/IndexedMessageCodec.java:104-155`, `FP/network/protocol/game/ClientboundCustomPayloadPacket.java:32-58`; 1.21.1 vanilla `MC/network/PacketDecoder.java`, `MC/network/PacketEncoder.java`, `MC/network/Connection.java:138-198, 355-361`, Forge `F/network/ForgePayload.java`, `F/common/ForgeHooks.java:1096-1151`; 26.3 vanilla `MC/network/PacketDecoder.java`, `MC/network/Connection.java:104-141`
- Versions: 1.21.4 to 26.2 compared by search.
- Asked by: batch-010 N3; Cited by: none yet

### PF-186 What limits the size of block-entity data sent to a client?
- Fact, the NBT reader's count, per block entity, 2,097,152. It counts an estimate of memory, not bytes sent: 36 plus 2 per character for a string, 48 for a compound, and 28 plus 2 per character (plus 36) for each key. Over it, the client disconnects (PF-185).

| | Update packet | Chunk packet |
| --- | --- | --- |
| 1.20.1 | counted | counted |
| 1.21.1 to 26.3 | not counted | counted |

  - From 1.21.1 NBT may also be nested at most 512 deep, in both.
- Fact, the whole packet, over the network: at most 8,388,608 bytes before compression and 2,097,151 bytes after it (or without it). Over either, encoding fails on the server and that player is disconnected. A chunk packet holds the data of all block entities of the chunk, so they share this limit; its own 2,097,152-byte test covers only the block sections. A chunk packet that is too large fails again at each join near it, because its contents are unchanged.
- Fact, local connection: 1.20.1 none of these limits. From 1.21.1 only the NBT count.
- Fact, recipients: all players who have the chunk in view; from 1.21.1 not those for whom the chunk itself is still waiting to be sent.
- Fact, splitting: NeoForge splits packets that are too large for the protocol, when both sides have NeoForge. Forge 1.20.1 does so only for recipes, tags, advancements and login.
- Checked: vanilla `MC/network/protocol/game/ClientboundBlockEntityDataPacket.java` 1.20.1 `:36-40`, 1.21.1 `:16-25`; `MC/network/protocol/game/ClientboundLevelChunkPacketData.java` 1.20.1 `:45-62, 134`, 1.21.1 `:143`, 26.3 `:122`; `MC/nbt/NbtAccounter.java`; `MC/network/PacketEncoder.java:48` (1.20.1), `MC/network/CompressionEncoder.java:25` (1.21.1), `MC/network/Varint21LengthFieldPrepender.java`; `MC/server/level/ChunkMap.java:242, 1074` (1.21.1); Forge `F/network/filters/ForgeConnectionNetworkFilter.java:45-57` (1.20.1); NeoForge `N/network/filters/GenericPacketSplitter.java` (1.21.1)
- Versions: same limits in 1.21.4 to 26.3, by search.
- Unsettled: read, not run.
- Asked by: batch-010 N4; Cited by: none yet

### PF-187 A block is placed and its data set in the same tick: what does the client get, in which order?
- Fact: what is sent and when is in PF-28 and PF-29. At the broadcast, per chunk section: first the block state (one block: a block update; several: one section update), then one block-entity packet for each changed position whose state has a block entity. The data is read at that moment. So the client first has the block with a new, empty block entity, and then the load with the final data, from two packets sent one after the other. Nothing binds the two together, so a frame can be drawn between them.
- Fact: several `sendBlockUpdated` calls for one position before the broadcast give one pair of packets. Each call after a broadcast gives another pair in the next one.
- Fact: if the chunk is first sent to a player in that tick, the chunk packet already has the block and the data. The chunk packet's data is also read when that packet is made.
- Fact, thread: vanilla's client calls the load method only from the update packet and the chunk packet, both on the client main thread. In single-player the server's own block entity is loaded separately, on the server side.
- Checked: 1.20.1 vanilla `MC/server/level/ChunkHolder.java:172-274`, `MC/client/multiplayer/ClientPacketListener.java:1265-1278`, `MC/world/level/chunk/LevelChunk.java:455-476`; 26.3 vanilla `MC/server/level/ChunkHolder.java:123-238`, `MC/client/multiplayer/ClientPacketListener.java:1480-1497`
- Versions: `broadcastChanges` is the same in 1.20.1 and 26.3. From 1.21.11 only holders with changes are visited (`MC/server/level/ServerChunkCache.java:355`).
- Asked by: batch-010 N4; Cited by: none yet

### PF-188 When do item tags reach the client, and what tells a client mod?
- Fact, at join:
  - 1.20.1: in the play phase, inside `placeNewPlayer`, after the login packet. A payload sent in Fabric's server `JOIN` event, or in `OnDatapackSyncEvent` / `SYNC_DATA_PACK_CONTENTS`, arrives before the tags; one sent in Forge's `PlayerLoggedInEvent` arrives after them.
  - From 1.21.1: in the configuration phase, applied before the client's play listener exists. Every play payload arrives after them.
- Fact, after `/reload`: the server applies its tags, then posts `OnDatapackSyncEvent` (player null) or `SYNC_DATA_PACK_CONTENTS`, then sends the tags to every player in a play packet. So a payload sent from those events arrives before the new tags. Fabric's `END_DATA_PACK_RELOAD` comes after the tags are sent.
- Fact, single-player: item tags are shared inside the one program, so the client sees the server's new tags as soon as the server applies them. The packet is still sent, and the client events below still fire.
- Fact, client event, on the client main thread after the tags are applied:

| Loader | Event | At join | After `/reload` |
| --- | --- | --- | --- |
| Fabric, all | `CommonLifecycleEvents.TAGS_LOADED`, `client` true | yes | yes |
| Forge 1.20.1 | `TagsUpdatedEvent`, `CLIENT_PACKET_RECEIVED` | yes | yes |
| Forge 1.21.1 to 1.21.11 | the same | no: posted only for the play packet | yes |
| NeoForge, all | the same; from 26.1.2 the subclass `TagsUpdatedEvent.ClientPacketReceived` | yes | yes |

  - These events also fire on the server side when its tags load. Forge 1.21.4 to 1.21.11 posts no such server event.
- Checked: vanilla `MC/server/players/PlayerList.java` 1.20.1 `:188-219, 953-965`, 1.21.1 `:903-909`, 26.3 `:844-851`; `MC/server/network/config/SynchronizeRegistriesTask.java` (1.21.1); `MC/client/multiplayer/ClientConfigurationPacketListenerImpl.java:77-122` (1.21.1); Fabric `fabric-lifecycle-events-v1` mixins `PlayerManagerMixin`, `ClientTagLoaderMixin` (1.21.1), `ClientConfigurationPacketListenerImplMixin`, `ClientPacketListenerMixin` (26.3); Forge `FP/client/multiplayer/ClientPacketListener.java` 1.20.1 `:1572`, 1.21.1 `:1585`, 1.21.4 `:1702`, 1.21.8 `:1777`, 1.21.11 `:1810`; NeoForge `NP/client/multiplayer/TagCollector.java:48` (1.21.1), `ClientConfigurationPacketListenerImpl.java` 1.21.4 `:163`, 26.3 `:203`
- Versions: all event posts found by search in every version.
- Asked by: batch-010 N5; Cited by: none yet

### PF-199 Forge: when can a mod's own code first know whether the other side has the mod and which protocol number, and disconnect with its own text?
- Fact, 1.20.1, all in the login phase:
  - The channel's version tests run on the side that judges: the client's on the client with the server's string, the server's on the server with the client's string, or an "absent" or "vanilla" marker. They come before the registry comparison. They get no connection, and they also run for server-list pings and for the vanilla-server mark, so a recorded value may belong to another server.
  - Once the mod lists are exchanged, `NetworkHooks.getConnectionData(connection)` gives the other side's mods and its channels with version strings. `PlayerNegotiationEvent` (server) comes earlier, before any message, and knows nothing about the client's mods.
  - Login messages of different channels have no fixed order (PF-179).
- Fact, 1.21.1 to 1.21.11, in the configuration phase. Order of tasks: channel ids, mod versions, channel versions with Forge's test, registries, configs, then vanilla's tasks.
  - The earliest point is `ChannelRegistrationChangeEvent`. The server sends the ids of all its channels first. The client's event fires, the client answers with its own ids, and the server's event fires. Both come before Forge's version test and before the registry comparison. If the number is part of a channel or payload id, the ids tell presence and number.
  - The event gives the `Connection` and runs on the Netty thread. On the client, `connection.disconnect(text)` closes it; only the first disconnect counts, and the plain screen shows its text. On the server the text reaches the client only if the configuration listener's `disconnect(text)` is used, which sends a packet first.
  - Bus: 1.21.1 and 1.21.4 the Forge bus; 1.21.8 and 1.21.11 the event's own `BUS`.
  - The version tests run on the side that judges, with the number or a "missing" status, on the Netty thread, without the connection. They also run for list pings, for the vanilla-server mark and once when the channel is made.
  - `NetworkContext.get(connection).getModList()` gives the other side's mods with name and mod version after the mod versions task. `ConnectionStartEvent` gives only the connection.
  - A task from `GatherLoginConfigurationTasksEvent` goes before all Forge tasks or after all, by listener priority. After all means after the registry comparison.
  - A vanilla server sends no list, so the client gets no event.
- Checked: 1.20.1 `F/network/NetworkInstance.java:70-110`, `F/network/HandshakeHandler.java:180-242`, `F/network/NetworkRegistry.java:82-135`, `F/network/NetworkHooks.java:218-249`; 1.21.1 `F/event/network/ChannelRegistrationChangeEvent.java`, `F/network/ChannelListManager.java:165`, `F/network/tasks/ForgeNetworkConfigurationHandler.java`, `F/network/ForgePacketHandler.java:60-300`, `F/network/NetworkContext.java`, vanilla `MC/network/Connection.java:449-462`
- Versions: 1.21.4, 1.21.8 and 1.21.11 as 1.21.1, except the bus.
- Unsettled: read, not run. A development client and server would show whether the text of a disconnect from the event reaches the screen.
- Asked by: batch-011 P3; Cited by: none yet

### PF-200 NeoForge: when can a mod's own code first know whether the other side has the mod and which protocol number, and disconnect with its own text?
- Fact:
  - Server: in `RegisterConfigurationTasksEvent`. It is posted after the payload comparison and before any task starts, so before the registry comparison. `event.getListener()` has `hasChannel(type)`, already right for payloads registered for configuration (PF-210; a client of another loader can also give true, PF-209), and `disconnect(text)`. Corrected 2026-12-16: the limit to configuration payloads was missing. If the mod's payloads are not optional, NeoForge has refused before this point.
  - With an optional payload whose id contains the number, `hasChannel` false means "absent or another number". A second optional payload with a fixed id and version tells presence. The other side's number itself is not available there; it needs a message in a task, which runs after the registry comparison.
  - Client: no event before play. A client handler for a configuration payload runs only if the server has the mod. Otherwise the first point is `ClientPlayerNetworkEvent.LoggingIn`, where `hasChannel` answers for payloads registered for play (PF-210).
  - There is no version test that a mod can supply. The version is a string compared by equality.
- Checked: 1.21.1 `NP/server/network/ServerConfigurationPacketListenerImpl.java:92-116`, `N/network/ConfigurationInitialization.java`, `N/network/registration/NetworkRegistry.java:352-560`; same listener 1.21.4 `:93-118`, 1.21.11 `:101-143`, 26.3 `:101-148`
- Versions: 1.21.1 to 26.3 the same.
- Unsettled: read, not run.
- Asked by: batch-011 P3; Cited by: none yet

### PF-201 What can a mod that replaces the disconnect screen in `ScreenEvent.Opening` read for its own text?
- Fact:
  - The loaders' mismatch screens keep their data in private fields with no getters (Forge 1.20.1, NeoForge). NeoForge's fields hold finished text per payload id, not version numbers. The `failureReasons` in the client's configuration listener are private too.
  - Forge 1.20.1: `NetworkHooks.getModMismatchData(connection)` and `getConnectionData(connection)` are public and give the mismatched channels, mods, versions and side.
  - Forge 1.21.1 to 1.21.11: the screen is the plain one (PF-179). `NetworkContext.getModList()` is public, and `getMismatchs()` is public but marked internal.
  - The event gives no connection. The mod must have kept it, for example from `ConnectionStartEvent` (1.21.1 and later).
- Checked: 1.20.1 `F/client/gui/ModMismatchDisconnectedScreen.java`, `F/network/NetworkHooks.java:218-249`; 1.21.1 `F/network/NetworkContext.java`, `N/client/gui/ModMismatchDisconnectedScreen.java`, `NP/client/multiplayer/ClientConfigurationPacketListenerImpl.java:176-212`
- Versions: Forge 1.21.4 to 1.21.11 as 1.21.1; NeoForge 1.21.4 to 26.3 as 1.21.1.
- Asked by: batch-011 P3; Cited by: none yet

### PF-202 Does a loader notice that the two sides have different block state properties, and what does the client do with an unknown state number?
- Fact, comparison:
  - No loader and no vanilla code compares block states or properties, in any version. Registry sync carries the names and numbers of entries only. Each side rebuilds its list of state numbers from its own blocks in the synced order.
  - If a block has a different number of states, the numbers of all blocks after it shift. Numbers that still exist give another block or state, without any message.
  - Besides registered names: Forge refuses missing datapack registries; NeoForge compares extensible enums, feature flags and mandatory data maps; Fabric compares nothing else.
- Fact, number unknown to the client:
  - Single block update: 1.20.1 decodes it as null. From 1.21.1 decoding throws, and the client disconnects (PF-185).
  - Several blocks in one section: decoded as null in all versions, and an error follows on the main thread when it is applied.
  - Chunk: an unknown number throws while the chunk is read on the main thread (`IllegalArgumentException` from a palette list, `MissingPaletteEntryException` from the global palette).
- Fact, error in a packet handler on the main thread: 1.20.1 logs it, drops the packet, and the game goes on. 1.21.1 does the same, unless the server has set `strictErrorHandling`; then it disconnects. From 1.21.4 the client always disconnects with `disconnect.packetError`.
- Checked: 1.20.1 Forge `F/registries/GameData.java:417-448`, vanilla `MC/network/FriendlyByteBuf.java:172`, `MC/network/protocol/game/ClientboundSectionBlocksUpdatePacket.java:42`, `MC/util/thread/BlockableEventLoop.java:144`; 1.21.1 Forge `F/registries/GameData.java:397-455`, NeoForge `N/registries/NeoForgeRegistryCallbacks.java:33-63`, `N/network/configuration/CheckExtensibleEnums.java`, `CheckFeatureFlags.java`, vanilla `MC/world/level/chunk/HashMapPalette.java:62-69`, `LinearPalette.java`, `GlobalPalette.java`; Fabric `FR/impl/registry/sync/trackers/StateIdTracker.java`; 1.21.4 vanilla `MC/client/multiplayer/ClientCommonPacketListenerImpl.java:101`
- Versions: later versions compared where cited: NeoForge 26.3 `:38-72`; section update 26.1 `:49`; packet errors 1.21.8 `:112`, 1.21.11 `:116`, 26.3 `:118`.
- Unsettled: read, not run. Two development builds with different properties would show what is seen in the game.
- Asked by: batch-011 P4; Cited by: none yet

### PF-203 Is `level.registryAccess()` there and right when a block entity writes its update tag and when the client reads it?
- Fact:
  - Writing: yes. `getUpdateTag` is called for the update packet and for the chunk packet with the block entity in its level. From 1.21.1 both pass `level.registryAccess()` as the argument; 1.20.1 passes nothing.
  - Reading on the client: yes. The chunk message first creates the block entity and sets its level, then loads. The update message finds a block entity that is already in the level. The client level takes its registries from the connection, so it is the same object in both messages. From 1.21.8 it comes inside the `ValueInput`.
  - Exception: the same load method also runs when the server reads a chunk from disk, and then `level` is null (PF-27). The registries passed to the method are right there too.
- Checked: 1.20.1 vanilla `MC/network/protocol/game/ClientboundBlockEntityDataPacket.java:27`, `ClientboundLevelChunkPacketData.java:145`; 1.21.1 vanilla `ClientboundBlockEntityDataPacket.java:33-39`, `ClientboundLevelChunkPacketData.java:153`, `MC/world/level/chunk/LevelChunk.java:341-401, 480-500`, `MC/client/multiplayer/ClientPacketListener.java:1291`, `ClientLevel.java:183`
- Versions: same in 1.21.4 to 26.3 (26.3 `LevelChunk.java:380-441, 532-534`, `ClientPacketListener.java:1487`, `ClientLevel.java:253`).
- Asked by: batch-011 P5; Cited by: none yet

### PF-204 Does an item's message form need a real connection, and does it refuse or change anything?
- Fact, 1.20.1 (`writeItem`, `readItem`): no connection or registries needed.
  - The count is one byte. 128 and more become negative, and the item reads as empty.
  - The tag is sent only if the item can be damaged or `shouldOverrideMultiplayerNbt()` is true, which is the default.
  - Forge: `writeItem` sends the item's `getShareTag`, the whole tag by default. An item may override it to send less or something else. `writeItemStack(stack, false)` sends the whole tag. Reading always calls `readShareTag`.
- Fact, from 1.21.1 (`ItemStack.OPTIONAL_STREAM_CODEC`): needs a `RegistryFriendlyByteBuf` with registries, but no real connection.
  - Count as a variable-length integer with no upper limit. Zero or less reads as empty. `STREAM_CODEC` throws for an empty stack.
  - All components that differ from the item's defaults are sent. A component without a message form of its own, such as `custom_data`, `lock` or `container_loot`, is sent in its saved form, so nothing is hidden. Such a component over 2 MiB, as vanilla counts NBT, is refused when read.
  - Containers inside items: at most 256 slots.
  - NeoForge: the buffer also has a connection type, `OTHER` in the old constructor, which NeoForge deprecates. It changes only a few contents (custom holder sets, `MobEffectInstance`, 26.3 also `BlockParticleOption`). Writer and reader must use the same type.
  - Forge: no share tag and no connection data. The message form has no item capabilities.
- Fact, from 1.21.8 and 26.1: the form, the counts and the sent components are the same. No check was added to the plain form; `validatedStreamCodec` is a separate form. The saved form is stricter: count 1 to 99. In 26.1 and later, reading a stack needs the item's default components to be bound, else `NullPointerException` ("Components not bound yet"). The client binds them when the configuration phase ends, so they are there during play; in single-player the server has bound them.
- Checked: 1.20.1 vanilla `MC/network/FriendlyByteBuf.java:813-850`, Forge `FP/network/FriendlyByteBuf.java:815-852`, `F/common/extensions/IForgeItem.java:150-175`; 1.21.1 vanilla `MC/world/item/ItemStack.java:125-166`, `MC/core/component/DataComponentType.java:62-100`, `MC/network/codec/ByteBufCodecs.java:242-312`, NeoForge `NP/network/RegistryFriendlyByteBuf.java:8-40`, `NP/network/codec/ByteBufCodecs.java:558`, `N/network/codec/NeoForgeStreamCodecs.java:95-118`, Forge `FP/world/item/ItemStack.java:126-149`; 26.3 vanilla `MC/world/item/ItemStackTemplate.java:21-38`, `MC/core/Holder.java:268`, `MC/client/multiplayer/RegistryDataCollector.java:149-175`, `MC/client/multiplayer/ClientConfigurationPacketListenerImpl.java:150-154`
- Versions: `ItemStack` message form compared in 1.21.8, 26.1 and 26.3; the list of component types in 1.21.1, 1.21.8, 26.1 and 26.3.
- Asked by: batch-011 P5; Cited by: none yet

### PF-205 How does each loader tell whether a given player, or the server, can receive a given message?
- Fact:

| Loader | Question | Compares | Stand-in player with a connection that has no Netty channel | Sending anyway |
| --- | --- | --- | --- | --- |
| Fabric | `ServerPlayNetworking.canSend(player, id)`, `ClientPlayNetworking.canSend(id)` | ids the other side registered | false | sent; the receiver decides |
| Forge | `channel.isRemotePresent(connection)` | names; no version test | `NullPointerException` | sent; the receiver decides |
| NeoForge | `player.connection.hasChannel(id)`, the same on the client's listener | ids; negotiated ones have equal versions | `NullPointerException`; from 26.2 its own `FakePlayer` answers false | throws `UnsupportedOperationException` |

  - A connection on Netty's `EmbeddedChannel`, as vanilla's game tests make for a player they put in the player list (1.21.1 and later), gives false on all three. On NeoForge, sending a mod's payload to such a player throws.
  - The loaders' own `FakePlayer` (PF-50) is not in the player list by itself, and its `send` does nothing on Fabric and NeoForge. Other mods' stand-in players use connections of their own making; none was read.
  - Forge and Fabric do not tell the peer's version in this answer, unless it is part of the id. On Forge the two sides' versions were accepted before play.
- Fact, when a Forge client learns that the server lacks the channel:
  - 1.20.1: in the login phase from the server's mod list, if the server has Forge. A vanilla or Fabric server sends no such list, and the answer is false; a Fabric server's ids arrive at the start of play.
  - 1.21.1 to 1.21.11: from a Forge server's id list at the start of the configuration phase. A vanilla server sends none, so the answer stays false. A Fabric server's play ids arrive when play starts.
- Fact, before that: Fabric's client answer is false while there is no play connection, and right at `JOIN` (PF-81). On NeoForge it is right after the negotiation.
- Checked: 1.21.1 Fabric `FN/api/networking/v1/ServerPlayNetworking.java:197-240`, `FN/api/client/networking/v1/ClientPlayNetworking.java:186-204`, `FN/mixin/networking/ServerPlayNetworkHandlerMixin.java`; 1.20.1 Forge `F/network/NetworkInstance.java:100-110`, `F/network/HandshakeHandler.java:183-242`, `F/network/simple/SimpleChannel.java:90-113`; 1.21.1 Forge `F/network/NetworkInstance.java:101-104`, `F/network/NetworkContext.java:32-45`, `F/network/Channel.java:54-94`; 1.21.1 NeoForge `N/common/extensions/ICommonPacketListener.java:58-74`, `N/network/registration/NetworkRegistry.java:435-470, 585-615`, `N/network/registration/ChannelAttributes.java:50-95`, `NP/server/network/ServerCommonPacketListenerImpl.java:166`, `N/common/util/FakePlayer.java:195-299, 380`; 26.2 `FakePlayer.java:361`; vanilla `MC/gametest/framework/GameTestHelper.java:280-297`
- Versions: NeoForge compared in all versions; Fabric signatures in 1.20.1, 1.21.1, 1.21.11, 26.1 and 26.3; Forge 1.21.4 to 1.21.11 as 1.21.1.
- Unsettled: read, not run.
- Asked by: batch-011 P6; Cited by: none yet

### PF-206 Does client code call a block entity's save methods?
- Fact: yes, in every version, on the client's render thread and on the client's block entity.

| Where | Call | Versions |
| --- | --- | --- |
| Debug key F3+I with shift, on a block, player with operator permission | `saveWithoutMetadata` | all |
| Pick block with Ctrl in creative | `saveWithFullMetadata` (1.20.1); `saveCustomAndMetadata` and `collectComponents` (1.21.1) | 1.20.1, 1.21.1 |
| A block's `getCloneItemStack`, run on the client for pick block; vanilla's shulker box saves itself to the item | `saveToItem` | 1.20.1, 1.21.1 |

  - Each ends in the mod's `saveAdditional`. From 1.21.4 pick block runs on the server (`saveCustomOnly`, `collectComponents`).
  - F3+I without shift asks the server for the data.
  - Loaders add no call of their own in client code. Their `BlockSnapshot` saves a block entity, also from common code, and was not traced for client levels.
- Checked: 1.20.1 vanilla `MC/client/KeyboardHandler.java:248-273`, `MC/client/Minecraft.java:2281`, `MC/world/level/block/ShulkerBoxBlock.java:252-256`; 1.21.1 vanilla `MC/client/KeyboardHandler.java:275`, `MC/client/Minecraft.java:2351-2355`; 1.21.4 vanilla `MC/client/KeyboardHandler.java:295`, `MC/server/network/ServerGamePacketListenerImpl.java:633-661`; 26.3 vanilla `MC/client/KeyboardHandler.java:364-385`
- Versions: searched in all versions by method name, in the client package and the loaders' code.
- Asked by: batch-011 P7; Cited by: none yet

### PF-207 What happens when an item is written into a buffer with a fixed maximum and the buffer is full?
- Fact:
  - `FriendlyByteBuf` passes every write to the buffer it wraps, including its maximum. Netty throws `IndexOutOfBoundsException` from the write that does not fit.
  - It arrives unwrapped. `writeNbt` turns only `IOException` into `EncoderException`, and the item and component codecs catch nothing. Vanilla wraps such errors only around whole packets (`IdDispatchCodec`).
  - Other errors can come from the same call: `EncoderException` or `IllegalArgumentException` for content that cannot be written.
  - Nothing global is left half changed. Vanilla's item and component writing changes only the buffer. Its one shared object, the cache for saved component forms, stores finished results that do not depend on the buffer. The temporary buffer for a string is released in a `finally`.
  - The buffer keeps the bytes written before the error; `writerIndex` can be set back.
- Checked: 1.20.1 vanilla `MC/network/FriendlyByteBuf.java:737-747, 813-830, 1097-1105`; 1.21.1 vanilla `MC/network/FriendlyByteBuf.java:624-660, 865, 999-1007`, `MC/network/Utf8String.java`, `MC/util/EncoderCache.java`, `MC/network/codec/ByteBufCodecs.java:242-312`, `MC/network/codec/IdDispatchCodec.java:53`
- Versions: searched for `catch` and thread-local state in 1.21.1, 1.21.8 and 26.3: the same.
- Unsettled: the exception class is from Netty's documentation, not its source, which is not gathered. A small test that fills `Unpooled.buffer(16, 16)` would settle it. Code of other mods' components is not covered.
- Asked by: batch-011 P8; Cited by: none yet

### PF-208 Forge 1.21.1 to 1.21.11: if a channel's server-side test accepts "missing" and every version but not "vanilla", who is refused, when, and with which text?
- Fact, which test runs where: the server runs `clientAcceptedVersions`, the client runs `serverAcceptedVersions`. `optionalServer()` sets the first, `optionalClient()` the second, `optional()` both (PF-82); each adds vanilla and missing.
- Fact, builder calls for the case asked:
  - Server's test: `.clientAcceptedVersions((status, version) -> status != Channel.VersionTest.Status.VANILLA)`. With a fixed number instead of every number: `VersionTest.ACCEPT_MISSING.or(VersionTest.exact(n))`.
  - Client's test, so that the client may join servers without the mod: `.serverAcceptedVersions((status, version) -> true)`, or `.optionalClient()`, which accepts vanilla, missing and the channel's own number only.
- Fact, who gets how far:
  - Vanilla, Fabric and NeoForge clients are all "vanilla" to Forge: only a Forge client puts Forge's mark into the host name of the first packet. They are refused when that first packet arrives, before login, with the literal English text "This server has mods that require Forge to be installed on the client. Contact your server admin for more details." One such channel of any mod is enough. A synced datapack registry added by any mod has the same effect.
  - A Forge client without the mod passes the first packet. The server's `ChannelRegistrationChangeEvent` fires for it, because a Forge client always answers with at least Forge's own channel ids. Afterwards the version test gets "missing" and accepts.
  - A Forge client with another number also reaches the event, and then passes the test.
  - A Forge client whose Forge network version differs is refused at the first packet with another text.
  - After the version test comes the registry comparison. A client that lacks the mod's blocks disconnects there, if the mod has not disconnected it before.
- Fact, a second configuration phase on the same connection: the channel ids already sent are not sent again, so the event does not fire again. The lists stay readable on the connection.
- Checked: 1.21.1 `F/server/ServerLifecycleHooks.java:162-189`, `F/network/NetworkRegistry.java:46-122`, `F/network/NetworkContext.java` (`processIntention`), `F/network/ChannelBuilder.java`, `F/network/ChannelListManager.java`, `F/network/tasks/ForgeNetworkConfigurationHandler.java`; the same files in 1.21.4, 1.21.8 and 1.21.11
- Versions: the four are the same apart from names and the event bus (PF-199).
- Unsettled: read, not run. Joining a Forge server with a vanilla client, a Fabric client and a Forge client without the mod would confirm the moments and texts.
- Asked by: batch-012 Q1; Cited by: none yet

### PF-209 Forge and NeoForge: how far does a vanilla client or a client of another loader get when all of the mod's messages are optional?
- Fact, Forge server, 1.20.1 to 1.21.11 (every channel's test accepts "vanilla"): the client reaches play. Forge asks it for nothing and compares nothing, neither channels nor registries. From 1.21.1 `ChannelRegistrationChangeEvent` fires on the server only if the client itself sends `minecraft:register`. A vanilla client does not. A Fabric client does so when play starts, with its play ids.
- Fact, NeoForge server, all versions:
  - The payload comparison runs against an empty list. It refuses the client if one payload of any mod is not optional. If all are optional, it passes.
  - `RegisterConfigurationTasksEvent` then comes for this client as for every other.
  - `hasChannel` in the event is false for a vanilla client. For a Fabric client it is true for every id that the client registered as a configuration receiver, because Fabric answers the server's first `minecraft:register` with those ids. It is false for ids registered for play only. So a Fabric client whose copy of the mod uses the same configuration payload id is reported as having it.
  - `event.getListener().getConnectionType()` is `NEOFORGE` for a NeoForge client and `OTHER` for all others.
  - The registry comparison is skipped for the others, because they lack NeoForge's payloads. Nothing compares blocks.
  - Three later tasks can refuse them, if any mod has a clientbound extended enum, a custom feature flag or a mandatory data map. The texts start with "This server does not support vanilla clients as it has ...". Otherwise the client reaches play.
- Fact, NeoForge client on a server of another kind, all versions: the same comparison runs on the client against an empty list. With only optional payloads it passes. The client refuses by itself if a mod has a serverbound extended enum or a custom feature flag. On a Forge server PF-208 applies first.
- Checked: 1.20.1 `F/network/NetworkRegistry.java:160-200`, `F/server/ServerLifecycleHooks.java`; NeoForge 1.21.1 `N/network/registration/NetworkRegistry.java:393-425,585-620`, `N/network/ConfigurationInitialization.java:38-60`, `N/network/configuration/CheckExtensibleEnums.java`, `CheckFeatureFlags.java`, `RegistryDataMapNegotiation.java`, `NP/server/network/ServerConfigurationPacketListenerImpl.java:92-185`; Fabric 1.21.1 `FN/impl/networking/client/ClientConfigurationNetworkAddon.java`, `ClientPlayNetworkAddon.java` (`onServerReady`)
- Versions: compared in 1.21.4, 1.21.8, 1.21.11 and 26.1 to 26.3: the same.
- Unsettled: read, not run. Joining a NeoForge server with a Fabric client would confirm the order of Fabric's answer and the event. What such a client shows for blocks it lacks was not followed.
- Asked by: batch-012 Q2; Cited by: none yet

### PF-210 NeoForge: are configuration and play payloads negotiated separately, and where does `hasChannel` answer for a payload of one phase only?
- Fact: both phases are negotiated at one moment, at the start of configuration, but as two separate lists. A payload that is not optional and fails in either list ends the connection.
- Fact, `listener.hasChannel(type)` looks in the list of the phase that the listener is in:

| Payload registered for | in `RegisterConfigurationTasksEvent` | at `ClientPlayerNetworkEvent.LoggingIn` |
| --- | --- | --- |
| configuration only | right | false, also if the server has it |
| play only | false, also if the client has it | right |
| both (`common...` registration) | right | right |

- Fact: `NetworkRegistry.hasChannel(connection, ConnectionProtocol.PLAY, id)` reads the play list during configuration too, and `null` as protocol reads all. The class is marked internal.
- Fact: the other side's `minecraft:register` ids count in every phase until they are withdrawn (PF-209). NeoForge withdraws its own configuration ids before play.
- Checked: 1.21.1 `N/network/registration/NetworkRegistry.java:352-425,585-620`, `MC/client/multiplayer/ClientPacketListener.java:445` (patched copy); 1.21.11 `:544`; 26.3 `N/network/registration/NetworkRegistry.java:483-510`, listener `:550`
- Versions: 1.21.1 to 26.3 the same.
- Unsettled: read, not run.
- Asked by: batch-012 Q3; Cited by: none yet

### PF-211 On a local connection (single-player, or the owner of a world opened to the local network), do the channel checks run, what do the loaders' "does the other side know this" calls answer, and how does a client know that it is local?
- Fact, checks and events. The channel exchange runs locally on every loader. Only the registry comparison is left out, apart from NeoForge 1.21.4.

| Loader | Channel lists and events | Answer for the mod's own channel | Registry comparison |
| --- | --- | --- | --- |
| Fabric, all | run as on a network | `canSend` true, from the same moments as on a network | skipped for the owner |
| Forge 1.20.1 | mod lists and channel versions are exchanged at login, version tests run | `isRemotePresent` true | no registry messages |
| Forge 1.21.1 to 1.21.11 | all tasks, `ChannelRegistrationChangeEvent` on both sides, version tests | `isRemotePresent` true | task runs, sends no registries |
| NeoForge | payload comparison and `RegisterConfigurationTasksEvent` run | `hasChannel` true, by phase (PF-210) | skipped; 1.21.4 has no such exception and runs it |

- Fact, how to know, in every version:
  - On a connection, either side: `Connection.isMemoryConnection()`. The client gets its connection from `ClientPacketListener.getConnection()`.
  - On the client: `Minecraft.isLocalServer()` and `Minecraft.hasSingleplayerServer()`. Both stay true for the owner after the world is opened to the local network.
  - `Minecraft.isSingleplayer()` turns false when the world is opened, and does not exist in 26.2 and 26.3.
  - On the server: `MinecraftServer.isSingleplayerOwner(...)`, with a `GameProfile` to 1.21.8 and a `NameAndId` from 1.21.11.
- Fact: guests in a world opened to the local network have ordinary network connections.
- Checked: `MC/network/Connection.java` (1.20.1 `:328`, 1.21.1 `:467`, 26.3 `:400`); the methods named above looked up in all ten versions; Forge 1.20.1 `F/network/HandshakeHandler.java:118-133,180-242`, `F/network/NetworkInitialization.java:30-71`, `F/registries/RegistryManager.java:197-202`, `F/network/NetworkInstance.java:96-102`; Forge 1.21.1 `F/network/tasks/SyncRegistriesTask.java:55`, `FP/network/Connection.java:333`; NeoForge `N/network/ConfigurationInitialization.java:38-42` (1.21.4 `:38-41`); Fabric `FR/impl/registry/sync/RegistrySyncManager.java` (1.20.1 and 1.21.1 `:76`, 1.21.11 `:67`, 26.3 `:69`)
- Versions: all, as listed.
- Unsettled: read, not run.
- Asked by: batch-012 Q4; Cited by: none yet
