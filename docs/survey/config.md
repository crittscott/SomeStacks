# Configuration and files: TOML library, folders, reloads, commands, operators, client resources, file writing

Format and rules: `INDEX.md`. Path abbreviations: `storage.md`. Everything here was read from source; nothing was run, except the night-config test in PF-245. FML = the loaders' mod loader library: Forge's `fmlcore` and `fmlloader`, NeoForge's FancyModLoader `loader`. The FML classes cited were decompiled or read from the jars in the Gradle module cache (`net.minecraftforge/fmlcore`, `net.neoforged.fancymodloader/loader`), not from `platform-<version>/`.

### PF-233 Which TOML library does each loader ship, and what does it keep when it writes a file back?
- Fact, library: night-config (`com.electronwill.night-config:core` and `:toml`), as libraries of the loader in its installer:
  - Forge: 3.6.4 in 1.20.1; 3.7.4 in 1.21.1 to 1.21.11.
  - NeoForge: 3.8.0 in early 1.21.1 builds, 3.8.3 in 21.1.209 and later; 3.8.1 in 1.21.4; 3.8.2, later 3.8.3, in 1.21.8; 3.8.3 in 1.21.11 to 26.1.2; 3.9.0 in 26.2 and 26.3.
  - Fabric Loader and Fabric API: no TOML library; a search of their sources finds none.
- Fact, use by mods on Forge and NeoForge: the library is on the game's class path, and the loaders' config classes (`ForgeConfigSpec`, `ModConfigSpec`) are built on it, so a mod can call it directly.
- Fact, writing back: night-config's TOML parser stores each comment that stands before a key as that key's comment, and the writer writes it back before the key. Key order is kept if the config uses an insertion-ordered map: NeoForge's FML reads with `LinkedHashMap` in all versions, Forge with `preserveInsertionOrder()`. Blank lines and other layout are not stored; the writer lays the file out itself.
- Fact, how the loaders write: NeoForge's FML writes with `WritingMode.REPLACE_ATOMIC`, Forge with `WritingMode.REPLACE`.
- Checked: installer `version.json` of each Forge and NeoForge build in the Gradle module cache (Forge 47.4.10, 52.1.2, 54.1.18, 58.1.0, 61.1.5; NeoForge 21.1.249, 21.4.158, 21.8.57, 21.11.48, 26.1.0.19, 26.1.1.15, 26.1.2.112, 26.2.0.57, 26.3.0.76); night-config `toml` 3.6.4 and 3.9.0 `TableParser`, `TableWriter` (decompiled); NeoForge FML 4.0.44 (source) and 12.0.12 (decompiled) `net/neoforged/fml/config/ConfigTracker.java`; Forge `fmlcore` 1.20.1-47.4.10, 1.21.11-61.1.5 `net/minecraftforge/fml/config/ConfigFileTypeHandler.java:27-32` and `:67-72` (decompiled)
- Unsettled: what happens when a mod bundles its own copy of night-config (jar-in-jar or shaded) next to the loader's was not read; the loaders' module and class-loader handling is not in the sources. A test build with a bundled copy on each loader would settle it.
- Asked by: batch-015 K1; Cited by: none yet

### PF-234 Which calls give the config folder, the game folder and the world folder?
- Fact, config folder: Forge and NeoForge `FMLPaths.CONFIGDIR.get()` (`<game dir>/config`); Fabric `FabricLoader.getInstance().getConfigDir()`. Game folder: `FMLPaths.GAMEDIR.get()`, `FabricLoader.getInstance().getGameDir()`, and on the client also `Minecraft.getInstance().gameDirectory` (a `File`).
- Fact, world folder: `server.getWorldPath(LevelResource.ROOT)`, all versions. It returns the world folder resolved with `"."`, so the path ends in `.`; `normalize()` removes it.
- Fact, single-player: the world folder is `<game dir>/saves/<level id>`. The integrated server object exists before its levels load, and the world folder is known then: the events of PF-224 run on it before `loadLevel`.
- Checked: 1.20.1 vanilla `MC/server/MinecraftServer.java:1747-1749`, `MC/world/level/storage/LevelStorageSource.java:420-422, 441-443`, `MC/world/level/storage/LevelResource.java:15`, `MC/client/Minecraft.java:291, 488`; 26.3 `MC/server/MinecraftServer.java:1949-1951`, `LevelResource.java:16`, `MC/client/Minecraft.java:309, 580`; 1.21.1 Fabric `fabric-loader/net/fabricmc/loader/api/FabricLoader.java:209, 219`; NeoForge FML 4.0.44 and 12.0.12 `net/neoforged/fml/loading/FMLPaths.java`; Forge `fmlloader` 1.21.11-61.1.0 `net/minecraftforge/fml/loading/FMLPaths.java` (source jar)
- Versions: `LevelResource.ROOT` is the same in all versions.
- Asked by: batch-015 K2; Cited by: none yet

### PF-235 Which hooks run on `/reload`, and do the loaders watch config files by themselves?
- Fact, `/reload` (data packs), server side:
  - Forge (all versions) and NeoForge 1.21.1: `AddReloadListenerEvent`.
  - NeoForge 1.21.4 and later: `AddServerReloadListenersEvent`, with keys and an order between listeners.
  - Fabric, all versions: `ServerLifecycleEvents.START_DATA_PACK_RELOAD` and `END_DATA_PACK_RELOAD`; the end event runs on the server thread. `SYNC_DATA_PACK_CONTENTS` fires when data is sent to players.
  - The added listeners also run when the server first loads its data packs, not only on `/reload`. Their preparation runs on background threads and their apply step on the server thread.
  - `OnDatapackSyncEvent` (Forge, NeoForge) fires when data is sent to players.
- Fact, file watching: both loaders' FML watch each config file they have loaded, through night-config's `FileWatcher`, and reload it on change. The watch is registered per file path, so a file of another name in `config/` or in the world's config folder is not reloaded or rewritten by it. NeoForge can turn this off with `disableConfigWatcher` in `fml.toml`.
- Fact: when a loaded config file is not correct, FML backs it up, corrects it and writes it back; when it cannot be parsed, NeoForge backs it up, deletes it and writes the default. This touches only the files of configs registered with the loader.
- Checked: 1.20.1 Forge `F/event/ForgeEventFactory.java:807-809`, `forge/patches/net/minecraft/server/ReloadableServerResources.java.patch:33`; 26.3 NeoForge `N/event/EventHooks.java:837-838`, `neoforge/patches/net/minecraft/server/ReloadableServerResources.java.patch:62`; Fabric `fabric-lifecycle-events-v1` `MinecraftServerMixin.java` 1.21.1:91-98, 26.3:102-109; NeoForge FML 12.0.12 `ConfigTracker.java:120-170`, `ConfigWatcher.java`; Forge `fmlcore` 1.21.11-61.1.5 `ConfigFileTypeHandler.java:47-93, 155-170`
- Asked by: batch-015 K3; Cited by: none yet

### PF-236 How is the command tree sent again after a permission change, and is `requires` checked again?
- Fact: `server.getCommands().sendCommands(ServerPlayer)` in all versions. It builds the tree again for that player, keeping only the nodes whose `requires` predicate passes for the player's command source now, and sends it. So `requires` is checked again at each send. For all players, call it for each player in `server.getPlayerList().getPlayers()`.
- Fact: `PlayerList.sendPlayerPermissionLevel(player)` sends the player's operator level and then calls `sendCommands`. Vanilla `op` and `deop` call it.
- Fact: running a command checks `requires` again on the server whatever tree the client has.
- Checked: 1.20.1 vanilla `MC/commands/Commands.java:307-327`, `MC/server/players/PlayerList.java:568-570, 642-679`; `Commands.sendCommands` 1.21.1:354, 1.21.8:390, 1.21.11:407, 26.1:409, 26.3:415
- Asked by: batch-015 K4; Cited by: none yet

### PF-237 Which event says a player has joined, and how is a player's operator level read?
- Fact, joined: Forge and NeoForge `PlayerEvent.PlayerLoggedInEvent`, at the end of `PlayerList.placeNewPlayer`. Fabric `ServerPlayConnectionEvents.JOIN`, from inside `placeNewPlayer`. All on the server thread.
- Fact, level, 1.20.1 to 1.21.8: `player.hasPermissions(int level)` or `server.getProfilePermissions(GameProfile)` (0 to 4), and `PlayerList.isOp(GameProfile)`.
- Fact, level, 1.21.11 and later: `player.permissions()` gives a `PermissionSet`; `hasPermission(Permissions.COMMANDS_MODERATOR / _GAMEMASTER / _ADMIN / _OWNER)` tests levels 1 to 4. `server.getProfilePermissions(NameAndId)` gives a `LevelBasedPermissionSet` with `level()`, and `PlayerList.isOp(NameAndId)` remains.
- Fact, single-player: the owner counts as an operator if commands are allowed in the world. Up to 1.21.11 there is also an "allow commands for all players" switch for opening to LAN. In 26.3 `IntegratedServer.getProfilePermissions` treats the owner separately.
- Checked: Forge `forge/patches/net/minecraft/server/players/PlayerList.java.patch` 1.20.1:39, 1.21.11:23; NeoForge same patch 1.21.1:34, 26.3:50; Fabric `fabric-networking-api-v1` `PlayerManagerMixin.java:32` (1.20.1), `PlayerListMixin.java:33-35` (26.3); 1.20.1 vanilla `MC/server/MinecraftServer.java:1573-1588`, `MC/server/players/PlayerList.java:679-683`, `MC/world/entity/Entity.java:3284`; 1.21.8 `MC/world/entity/player/Player.java:1990`; 1.21.11 `MC/server/permissions/LevelBasedPermissionSet.java`, `Permissions.java:4-8`, `MC/server/players/PlayerList.java:587`, `MC/server/MinecraftServer.java:1860`; 26.3 `MC/server/MinecraftServer.java:1795-1800`, `PlayerList.java:585-591`, `MC/client/server/IntegratedServer.java:317-329`
- Asked by: batch-015 K5; Cited by: none yet

### PF-238 Which client hook runs on each resource reload, and when relative to model baking?
- Fact, hooks, registered once at game start:
  - Forge, all versions: `RegisterClientReloadListenersEvent`.
  - NeoForge 1.21.1: `RegisterClientReloadListenersEvent`. 1.21.4 and later: `AddClientReloadListenersEvent`, which puts a mod's listener after all vanilla listeners unless `addDependency` says otherwise.
  - Fabric: `ResourceManagerHelper.get(PackType.CLIENT_RESOURCES).registerReloadListener` (`fabric-resource-loader-v0`, all versions), whose listeners are put after vanilla's in the order of their declared dependencies. From 1.21.11 also `ResourceLoader` in `fabric-resource-loader-v1`.
- Fact, order inside one reload: all listeners prepare at once on background threads. After every one has prepared, the apply steps run on the client thread one listener after another, in list order, each after the previous one finished. Models are baked in the model manager's preparation and applied in its apply step. So a listener placed after it applies after the new models are in place.
- Checked: 1.20.1 vanilla `MC/server/packs/resources/SimpleReloadInstance.java` (constructor); 26.3 same file `:57-110`; 1.20.1 Forge `F/client/ForgeHooksClient.java:1260-1269`, `forge/patches/net/minecraft/client/Minecraft.java.patch:69`; 26.3 NeoForge `N/client/ClientHooks.java:797-807`, `N/event/SortedReloadListenerEvent.java:30-90`, `N/client/event/AddClientReloadListenersEvent.java`; 1.20.1 Fabric `fabric-resource-loader-v0/net/fabricmc/fabric/impl/resource/loader/ResourceManagerHelperImpl.java:126-175`
- Unsettled: the order of the model manager among vanilla listeners was not read per version. Settled 2026-12-17 for Forge and NeoForge: PF-244.
- Asked by: batch-015 K6; Cited by: none yet

### PF-239 How does a client mod learn the selected resource packs, whether a server or world pack is active, and another mod's version?
- Fact, packs: `Minecraft.getInstance().getResourcePackRepository().getSelectedIds()` or `getSelectedPacks()`, all versions.
- Fact, server and world packs:
  - 1.20.1: one pack with id `server`; its pack source is `PackSource.SERVER` for a server's pack and `PackSource.WORLD` for the single-player world's `resources.zip`.
  - 1.21.1 and later: one pack per download, with an id starting `server/`, and source `SERVER` or `WORLD` in the same way.
  - The world's file is `resources.zip` in the world folder to 26.2, and `resourcepacks/resources.zip` in 26.3.
- Fact, another mod's version: Fabric `FabricLoader.getInstance().getModContainer(id)`, then `getMetadata().getVersion().getFriendlyString()`. Forge and NeoForge `ModList.get().getModContainerById(id)`, then `getModInfo().getVersion()`; `ModList` is in FML.
- Checked: 1.20.1 vanilla `MC/client/resources/DownloadedPackSource.java:50, 116, 223-235`, `MC/server/packs/repository/PackRepository.java:100-111`; 1.21.1 `MC/client/resources/server/DownloadedPackSource.java:73, 237-239, 360, 375`; 26.3 same file `:73, 236-238, 358, 373`, `MC/world/level/storage/LevelResource.java:14`; 1.21.1 Fabric `fabric-loader/net/fabricmc/loader/api/FabricLoader.java:154`, `api/Version.java:31`
- Unsettled: the `ModList` method names were not read, only the class's presence in the FML jars (Forge `fmlcore` 1.20.1, NeoForge FML 12.0.12).
- Asked by: batch-015 K6; Cited by: none yet

### PF-240 Does Minecraft have a helper for writing a file through a temporary copy, and what does it do when the target is open elsewhere?
- Fact: `Util.safeReplaceFile(Path target, Path newFile, Path backup)`, in all versions (`net.minecraft.Util` to 1.21.11, `net.minecraft.util.Util` from 26.1). The caller first writes `newFile`. The helper then:
  1. deletes `backup` and renames `target` to `backup`;
  2. deletes `target`;
  3. renames `newFile` to `target`;
  4. if that fails, renames `backup` back to `target`.
- Fact: it uses plain `Files.move` and `Files.deleteIfExists`, without an atomic move. Between steps 2 and 3 the target does not exist.
- Fact, failures: each step is retried up to 10 times at once, with no wait. Each failure is logged ("Failed to ..., retrying"). After 10 the helper gives up and logs "progress might be lost". On Windows a target held open by another program without delete sharing makes the rename or delete fail with an `IOException`, which is then logged; this is the general Java behaviour on Windows and was not run.
- Fact: vanilla uses it for `level.dat`, player data and the server list. `FileUtil` has no writing helper. 26.3 also has `Util.safeMoveFile`. For NeoForge's own temporary-file writer see PF-218.
- Checked: 1.20.1 vanilla `MC/Util.java:568-600` and the renamer and deleter below them; 1.21.1 `MC/Util.java:666-690`; 1.21.8 `:787-811`; 26.3 `MC/util/Util.java:878-907`; 26.3 callers `MC/client/multiplayer/ServerList.java:78`, `MC/world/level/storage/LevelStorageSource.java:595`, `PlayerDataStorage.java:43`
- Asked by: batch-015 K7; Cited by: none yet

### PF-241 Does any loader send server configs to clients by itself?
- Fact: Forge (all versions) and NeoForge (all versions) send every config registered with the loader under the server type to each joining client, as the whole file: type `SERVER`, in NeoForge 26.3 type `SYNCED`. On the client these replace the local values for that session.
- Fact: only configs registered through the loader's config system (`registerConfig`) are sent. A file the mod reads and writes itself is not. Fabric sends nothing.
- Fact: NeoForge 26.3 renamed the types to `LOCAL`, `CLIENT`, `SYNCED` and `STARTUP`.
- Checked: 1.20.1 Forge `F/network/ConfigSync.java:21-37`, `F/network/HandshakeHandler.java:324-326`; 1.21.11 Forge `F/network/tasks/SyncConfigTask.java:37`, `F/network/ForgePacketHandler.java:251`; NeoForge `N/network/ConfigSync.java` 1.21.1:26, 1.21.11:55, 26.3:55-78; NeoForge FML 12.0.12 `ModConfig.java:55-74`, `ConfigTracker.java:180-200`
- Asked by: batch-015 K8; Cited by: none yet

### PF-242 NeoForge 26.3: does FML's `ConfigTracker` read or move an existing `<world>/serverconfig/<name>.toml`?
- Fact: no. No class or other file in NeoForge FML 12.0.12 (the FML of 26.3) contains the text `serverconfig`. For each synced config, `loadConfigs(SYNCED, <instance>/config, <world>/syncedconfig)` reads `<world>/syncedconfig/<file>` if that file exists, and otherwise `<instance>/config/<file>`, creating it there if it is missing (PF-243). No other place in the world folder is looked at, so a file left in `<world>/serverconfig` is neither read nor moved.
- Fact: NeoForge 1.21.1 to 26.2 use the same rule with type `SERVER` and `<world>/serverconfig` in place of `<world>/syncedconfig`. Forge, all versions, reads server configs from `<world>/serverconfig/<file>` only: `loadConfigs(SERVER, <world>/serverconfig)`, with no fallback to `<instance>/config`.
- Checked: NeoForge FML 12.0.12 jar (text search of every entry), `net/neoforged/fml/config/ConfigTracker.java:107-146` (decompiled); NeoForge `N/server/ServerLifecycleHooks.java` 1.21.1:62-96, 26.2:93, 26.3:66-99; 1.20.1 Forge `F/server/ServerLifecycleHooks.java:74-96`
- Asked by: batch-016 Q1; Cited by: none yet

### PF-243 Forge and NeoForge: what does `defaultconfigs/<name>.toml` do, and does anything use it for a file the config system does not know?
- Fact, folder: `<game folder>/<defaultConfigPath>`, where `defaultConfigPath` is a setting in `config/fml.toml` whose default is `defaultconfigs`. Same in every Forge and NeoForge version.
- Fact, Forge (all versions): when a registered config file (types `CLIENT`, `COMMON`, `SERVER`) is opened and does not exist, the loader creates its folder and copies `defaultconfigs/<file name>` to it if that file exists; otherwise it creates an empty file. The spec then corrects the loaded config to its defaults and saves it (`ForgeConfigSpec.setConfig`). `CLIENT` and `COMMON` files are in `<instance>/config`, `SERVER` files in `<world>/serverconfig`, so the copy goes there. A file that exists but cannot be parsed is not replaced from `defaultconfigs`; loading throws `ConfigLoadingException`.
- Fact, NeoForge (all versions): the copy is made when a registered config file of any type (`COMMON`, `CLIENT`, `SERVER`, `STARTUP`; in 26.3 `LOCAL`, `CLIENT`, `SYNCED`, `STARTUP`) is missing, and also when it exists but cannot be read or parsed: the loader then backs it up as `<name>-N.toml.bak`, deletes it, and copies `defaultconfigs/<file name>` (or writes the spec's defaults if there is none). Server and synced configs are created in `<instance>/config`, because the world folder is used only when the file already exists there (PF-242).
- Fact, other uses: none found. In every Forge `fmlcore` and `fmlloader` jar (1.20.1 to 26.3) and every NeoForge FML jar (4.0.24 to 12.0.12) in the Gradle cache, only the config classes (`FMLConfig`, Forge's `ConfigFileTypeHandler`, NeoForge's `ConfigTracker`) contain the setting or the folder name, and the Forge, NeoForge and Fabric sources contain neither. The copy is made only for a file name the loader has registered; other files in `defaultconfigs` are ignored.
- Checked: Forge `fmlcore` 1.20.1-47.4.10 and 1.21.11-61.1.5 `net/minecraftforge/fml/config/ConfigFileTypeHandler.java:20-80` and `:97-117` (decompiled), 26.3-66.1.5 same class (bytecode, same calls); 1.20.1 Forge `F/common/ForgeConfigSpec.java:78-95`; `fmlloader` `META-INF/defaultfmlconfig.toml`; NeoForge FML 4.0.44, 9.0.16, 10.0.36 `ConfigTracker.java` (source), 6.0.18, 11.0.5, 11.0.16, 12.0.12 (decompiled; 12.0.12 `:150-246`); text search of the jars listed above; search of `platform-*/forge`, `neoforge`, `fabric-api`, `fabric-loader` for `defaultconfig`
- Asked by: batch-016 Q2; Cited by: none yet

### PF-244 Forge and NeoForge 1.21.1: where does a mod's client reload listener run relative to the model manager?
- Fact: after it. In the patched `Minecraft` constructor the model manager is added to the client resource manager's listener list together with the other vanilla listeners (Forge l.528, NeoForge l.535). After the last vanilla listener (l.581, l.588), `initClientHooks` (l.608, l.615) posts `RegisterClientReloadListenersEvent`, whose `registerReloadListener` calls the resource manager's `registerReloadListener`, which appends to the end of the list. So in every reload a mod's apply step runs after the model manager's apply step (PF-238).
- Fact: the same order (model manager, then the last vanilla listener, then the hook) holds in the patched `Minecraft.java` of Forge 1.20.1, 1.21.4, 1.21.8, 1.21.11 and of NeoForge 1.21.4 to 26.3. Forge's event appends the same way in 1.20.1 to 1.21.11.
- Checked: 1.21.1 Forge and NeoForge `minecraft-patched/net/minecraft/client/Minecraft.java` (lines above), `client/event/RegisterClientReloadListenersEvent.java` (Forge :45-47, NeoForge :41-42), `F/client/ForgeHooksClient.java:997`, `N/client/ClientHooks.java:1026`; 1.21.1 vanilla `MC/server/packs/resources/ReloadableResourceManager.java:36-38`; other versions by line comparison
- Asked by: batch-016 Q3; Cited by: none yet

### PF-245 night-config `TomlParser` and `TomlWriter`, versions 3.6.4 to 3.9.0: methods, comments, order, lists, strings, duplicate and dotted keys, and differences in written text
- Fact, methods present in all these versions: `new TomlParser().parse(Reader)` and `parse(String)` return a new `CommentedConfig`; `parse(Reader or String, Config destination, ParsingMode)` fills a given config; `parse(Path, FileNotFoundAction)` and `parse(Path, Config, ParsingMode, FileNotFoundAction)` read a file. `new TomlWriter().write(UnmodifiableConfig, Writer)`, `write(config, Path, WritingMode)` and `writeToString(config)`. The interfaces `ConfigParser` and `ConfigWriter` in `core` have the same methods in 3.6.4 and 3.9.0. An insertion-ordered config to parse into: `CommentedConfig.of(LinkedHashMap::new, TomlFormat.instance())`, present in both.
- Fact, comments: every comment line before a key, and a comment at the end of that key's line, become that key's comment; a comment before a table header becomes the table's comment. The writer writes each stored comment line as `#<text>` before the key. A comment at the start of the file is joined to the first key's comment; a comment after the last key of the file is lost. Blank lines are not kept; the writer puts one blank line before each table.
- Fact, order: kept when the destination config keeps insertion order (as above, and as FML and Forge configure it, PF-233).
- Fact, lists: a list may span several lines, with comments between elements and a comma after the last element; the comments inside the list are dropped. The writer writes every list on one line unless `setIndentArrayElementsPredicate` is set.
- Fact, strings: `'text'` is read as is, with no escapes; `'''text'''` may span lines, and a newline right after the opening quotes is dropped. A newline inside `'...'` is accepted by 3.6.4 and is an error from 3.7.4. The writer writes every string in double quotes with escapes unless `setWriteStringLiteralPredicate` is set; Forge's and NeoForge's FML do not set it.
- Fact, duplicate key: with `ParsingMode.REPLACE`, or `parse(Reader)` / `parse(String)`, a key given twice in one table, or a table header given twice, throws `ParsingException`. With `MERGE` or `ADD` into a given config there is no error: `MERGE` keeps the last value, `ADD` the first. Forge and NeoForge FML read with `REPLACE`, so the error makes the whole file unreadable (Forge throws; NeoForge backs it up and recreates it, PF-243).
- Fact, dotted key: `a.b = 1` creates table `a` with key `b`; it is written back as a `[a]` table section. `"a.b" = 1` is one key named `a.b`. `a.b = 1` followed by `a = 2`, or `a.b` followed by a `[a]` header, throws `ParsingException`; `a = 2` followed by `a.b = 1` throws `IllegalArgumentException` in 3.6.4 and `ParsingException` from 3.7.4.
- Fact, line ends: the writer ends lines with the system line separator (CRLF on Windows) unless `setNewline` is set; `\r\n` and `\n` in input are both read.
- Fact, differences in written text: 3.6.4 to 3.7.4 changes it: a string with line breaks is written as `"""`...`"""` over several lines instead of with `\n` escapes; a table that holds only other tables gets no header of its own (`[other]` and `[other.deep]` are left out before `[other.deep.x]`, which keeps the indentation of its depth); the extra blank line that 3.6.4 writes at the end of the file is gone. 3.6.4 also accepts a comma after the last entry of an inline table, which 3.7.4 rejects. 3.7.4, 3.8.0 to 3.8.3 and 3.9.0 write the same text for the same config; their `toml` classes differ only in parsing (3.9.0 adds `setTomlVersion`, default TOML 1.0, where 1.1 accepts more) and in the closing quotes of the multi-line literal string writer, which writes four quotes before 3.9.0 and is used only when `setWriteStringLiteralPredicate` is set.
- Checked: night-config `toml` 3.6.4, 3.7.4, 3.8.0, 3.8.1, 3.8.2, 3.8.3, 3.9.0, all classes decompiled and compared (3.8.0 to 3.8.3 identical; 3.7.4 to 3.8.0 one changed line); `TomlParser.java`, `TableParser.java` (3.6.4 `:40-73`, 3.9.0 `:119-180`), `StringParser.java`, `ArrayParser.java`, `TomlWriter.java`, `TableWriter.java`, `StringWriter.java`; `core` 3.6.4 and 3.9.0 `ConfigParser`, `ConfigWriter`, `GenericBuilder` (default `ParsingMode.REPLACE`) by `javap`. Run: a small Java program parsing and writing sample text with the cached `core` and `toml` jars of 3.6.4, 3.7.4, 3.8.0, 3.8.3 and 3.9.0, outputs compared.
- Asked by: batch-016 Q4; Cited by: none yet
