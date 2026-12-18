# Protection: claim mods, their queries, and the permission checks of the game and loaders

Format and rules: `INDEX.md`. Paths are under `platform-<version>/`, shortened: `MC/`=minecraft/net/minecraft/; `F/`=forge/net/minecraftforge/; `FP/`=forge/minecraft-patched/net/minecraft/; `N/`=neoforge/net/neoforged/neoforge/; `NP/`=neoforge/minecraft-patched/net/minecraft/; `FA/`=fabric-api/fabric-events-interaction-v0/net/fabricmc/fabric/. Also: `FTB/`=integrations/ftb-chunks-full/dev/ftb/mods/ftbchunks/ (1.20.1) or integrations/ftb-chunks-neoforge/dev/ftb/mods/ftbchunks/ (1.21.1); `OPAC/`=integrations/open-parties-and-claims-fabric/xaero/pac/common/ (1.20.1).

Facts marked **[web]** come from a web page read on 2026-12-16, at these commits:

- FTB Chunks, https://github.com/FTBTeam/FTB-Chunks: `1.20.1/main` 6297c1b493 (2001.3.9), `1.21.1/main` 3d0c825cb9 (2101.1.25), `1.21.11/dev` 84cbc0e98d (2111.1.1), `main` 722cac8821 (26.1.2.11). FTB Library, https://github.com/FTBTeam/FTB-Library, branch `main`.
- Open Parties and Claims ("OPAC" below), https://github.com/thexaero/open-parties-and-claims: `1.20` bf6fe8d5e7, `1.21` 937cfb4083, `1.21.4` 055d96cd91 (0.32.7), `1.21.8` 4f51a6f79b, `1.21.11` f7f8209716, `26.1.2` 311bfa4720, `26.2` 2865908f68, `26.3` bd4d16f914 (0.34.1 except 1.21.4).
- Common Protection API, https://github.com/Patbox/common-protection-api, `master` f6443f6c91.

All other facts come from local source. Local claim-mod source is FTB Chunks 2001.3.8 (1.20.1 Fabric) and 2101.1.21 (1.21.1 NeoForge), both decompiled, and OPAC 0.29.2 (1.20.1 Fabric). Nothing in this file was run in a game.

### PF-149 For which of our versions and loaders do FTB Chunks and Open Parties and Claims have a build?
- Fact: **[web]**

  | Version | FTB Chunks | OPAC |
  |---|---|---|
  | 1.20.1 | Fabric, Forge (latest 2001.3.9) | Fabric, Forge |
  | 1.21.1 | Fabric, NeoForge (latest 2101.1.25); no Forge | Fabric, Forge, NeoForge |
  | 1.21.4 | none | Fabric, Forge, NeoForge (newest published 0.31.6) |
  | 1.21.8 | none | Fabric, Forge, NeoForge |
  | 1.21.11 | Fabric, NeoForge (2111.1.0, 2111.1.1); no Forge | Fabric, Forge, NeoForge |
  | 26.1 | Fabric; NeoForge tagged but see below | Fabric; no NeoForge |
  | 26.1.1 | Fabric; NeoForge tagged but see below | Fabric; no NeoForge |
  | 26.1.2 | Fabric, NeoForge (26.1.2.1 to 26.1.2.11) | Fabric, NeoForge |
  | 26.2 | none | Fabric, NeoForge |
  | 26.3 | none | Fabric, NeoForge |

  - OPAC's newest release is 0.34.1 in every version except 1.21.4. Its 26.1 and 26.1.1 Fabric builds are the 26.1.2 build, which declares Minecraft 26.1 up to but not including 26.2.
  - FTB Chunks 26.1.2.x is tagged for 26.1, 26.1.1 and 26.1.2. The NeoForge build declares NeoForge 26.1.2.71 up to but not including 26.2, so by that declaration it does not load on NeoForge 26.1.0.x or 26.1.1.x.
  - The FTB Chunks 26.1.2.x Fabric build declares Fabric API 0.149.1+26.1.2 or later. Our checkouts compile against 0.145.1 (26.1) and 0.145.4 (26.1.1), which are lower. It declares no upper Minecraft limit, so its declaration does not refuse 26.2 or 26.3.
- Checked: **[web]** https://api.modrinth.com/v2/project/open-parties-and-claims/version; https://maven.ftb.dev metadata for `dev.ftb.mods`; https://www.curseforge.com/minecraft/mc-mods/ftb-chunks-forge/files/all and the same page for `ftb-chunks-fabric`; the loader metadata files in the branches above. FTB Chunks is not on Modrinth.
- Versions: the table.
- Unsettled: whether FTB Chunks 26.1.2.x works on Fabric 26.2 or 26.3. Check: start the game with it.
- Asked by: batch-006 K1; Cited by: none yet

### PF-150 FTB Chunks: what refuses using, placing and breaking a block, and what does it test?
- Fact, the routes:
  - Forge 1.20.1, NeoForge 1.21.1 and 1.21.11: loader events, received through Architectury at priority HIGH: `RightClickBlock`, `LeftClickBlock`, the break event, `EntityPlaceEvent`. A multi-place event reaches the same listener, and only its first snapshot's position is tested.
  - NeoForge 26.1.x: its own listeners at priority HIGHEST for the same four events **[web]**.
  - Fabric 1.20.1 to 1.21.11: `UseBlockCallback` and `AttackBlockCallback` through Architectury; breaking through `PlayerBlockBreakEvents.BEFORE` and also an Architectury mixin in `ServerPlayerGameMode.destroyBlock`; placing through an Architectury mixin in `BlockItem.place`, just before `placeBlock`. A refusal there returns FAIL before the world or the stack has changed. Any caller of `BlockItem.place` that reaches that point is tested; a direct `setBlock` is not.
  - Fabric 26.1.x: the same Fabric callbacks, and its own mixin at the same place in `BlockItem.place` **[web]**.
- Fact, the tests:
  - Use: the interact protection at the clicked position. If the held item is a `BlockItem`, also the place protection at the clicked position, not at the neighbour.
  - Place and break: the edit protection at the event's position. The placed state and the old state are ignored, so it makes no difference if the placed state is air or the same as the old state.
  - An actor that is null or is not a `ServerPlayer` is always allowed.
  - Unclaimed chunks are allowed unless the server has the no-wilderness setting. In a claimed chunk the team's setting for that protection decides (public, allies, private; default allies). Block tags for always-editable and always-usable blocks allow; they are tested against the state in the world at that moment. Spectators, and players with bypass on, are allowed.
  - The protections are separate for edit and interact on Forge and NeoForge, and one combined setting on Fabric.
- Fact, a fake player:
  - Recognised on Forge and NeoForge as `instanceof FakePlayer`; on Fabric as any subclass of `ServerPlayer`. In 26.1.x NeoForge recognises both **[web]**.
  - The server setting `fake_players` comes first: ALLOW or DENY decides alone; CHECK goes on to the team's settings (PF-154).
- Checked: 1.20.1 Fabric `FTB/FTBChunks.java:284-340`, `FTB/data/ClaimedChunkManagerImpl.java:182-212`, `FTB/data/ChunkTeamDataImpl.java:308-346`; 1.20.1 `integrations/architectury-forge/` `EventHandlerImplCommon.java:334-343, 365-393`, `integrations/architectury-fabric/` `MixinBlockItem.java`; 1.21.1 NeoForge `FTB/` same classes, `integrations/architectury-neoforge/` `EventHandlerImplCommon.java:321-370`
- Versions: 1.21.11 and 26.1.x compared on GitHub **[web]** for the handlers, the manager and the loader registrations; the rest of those versions was not read. In 1.21.1 and 26.1.x bypass is tested before anything else, for any actor; in 1.20.1 and 1.21.11 it does not apply to fake players.
- Asked by: batch-006 K2; Cited by: none yet

### PF-151 Open Parties and Claims: what refuses using, placing and breaking a block, and what does it test?
- Fact, the routes:
  - Forge and NeoForge, all versions: listeners at priority HIGHEST for `RightClickBlock`, `LeftClickBlock`, the break event, `EntityPlaceEvent` and `EntityMultiPlaceEvent`, among others **[web]**.
  - Fabric, all versions: `UseBlockCallback`, `AttackBlockCallback` and `PlayerBlockBreakEvents.BEFORE`, in a phase before the default. No version has a placement hook on Fabric (PF-48).
- Fact, the place event (Forge and NeoForge):
  - The handler receives the event's `getPlacedBlock()` and the snapshot's old state.
  - Single event: allowed without any claim check if the placed state is null or air, or if the old state is not air.
  - Multi event: takes the first snapshot in each chunk. If that position's present state is air, or its old state is not air and the position has a block entity, the whole event is allowed. Otherwise it is refused if any of those chunks refuses.
  - Null or a non-player entity, single event: always allowed. By PF-43 the event then reports the old state as the placed state. If the old state is air, the first rule allows; if it is not, the second does.
  - Null or a non-player entity, multi event: the handler uses each position's present state, so a multi event posted after `setBlock` is checked, and a null entity is refused in a protected claim (as in PF-153).
- Fact, use and break:
  - A use tests the clicked block's claim and, with an item in hand, the item's use at the clicked chunk and at the neighbour on the clicked face if that is in another chunk.
  - Use and break events always carry a player.
- Fact, a fake player:
  - Treated as an ordinary player by its UUID: the claim's owner, a member of a permitted group, or neither. An unknown one is refused in a protected claim.
  - One listed in `staticFakePlayers` is instead allowed if every block next to it or next to the target that could be its source is in a claim that permits it.
  - An actor given a "full pass" is not checked by the events.
- Checked: 1.20.1 Fabric `OPAC/event/CommonEvents.java:489-507` and the multi-place method after it, `OPAC/server/claims/protection/ChunkProtection.java:389-398, 502-505, 547-586, 761-873, 1378-1418`; **[web]** `xaero/pac/common/event/CommonEventsForge.java` and `CommonEventsNeoForge.java` in the branches named above
- Versions: the use, place and break handlers and the core checks were compared by script across all eight branch heads: same logic, with renames. Forge registrations were read at 1.20.1, 1.21.8, 1.21.11 and 26.3. From 0.30.0 a placement is also allowed if the claim permits using that block's item at the position and interacting there; local 0.29.2 lacks this. From 0.26.1 permissions are given to groups; earlier releases used party relations and were not read.
- Asked by: batch-006 K2; Cited by: none yet

### PF-152 FTB Chunks: is there a query that fires no event and tells the player nothing?
- Fact:
  - The full check is `FTBChunksAPI.api().getManager().shouldPreventInteraction(@Nullable Entity actor, InteractionHand hand, BlockPos pos, Protection protection, @Nullable Entity targetEntity)`, in `dev.ftb.mods.ftbchunks.api`. True means refuse. `isManagerLoaded()` says whether the manager exists yet. It uses the actor's own level.
  - It fires no event and sends no block or slot packets. It is not silent:
    - 1.20.1: shows an action-bar message only for the no-wilderness refusal.
    - 1.21.1, 1.21.11, 26.1.x: shows an action-bar message on every refusal, at most once in 2 seconds per player.
    - A refused fake player is logged in the team's data, which is marked for saving.
  - It returns false (allowed) for null and for anything that is not a `ServerPlayer`, as its javadoc says. A fake player is accepted.
  - A silent route made of public calls: `getManager().getChunk(new ChunkDimPos(level, pos))` (null means unclaimed), then `getTeamData()`, then `canPlayerUse(ServerPlayer, PrivacyProperty)`. This covers the team's setting and its fake-player settings. It does not cover the server-wide `fake_players` setting, bypass, the block tags, the switch that turns protection off, or the no-wilderness setting.
  - For an actor with only a UUID: `ChunkTeamData.isTeamMember(UUID)`, `isAlly(UUID)`, and the manager's `getBypassProtection(UUID)`. Nothing answers "may this UUID use, place or break here" in one call.
  - The `Protection` constants and the team property keys (`FTBChunksProperties`) are in the API package. Edit and interact are separate constants on Forge and NeoForge; the Fabric build uses the combined one.
- Checked: 1.20.1 `FTB/api/ClaimedChunkManager.java`, `FTB/api/ChunkTeamData.java`, `FTB/api/Protection.java`, `FTB/data/ClaimedChunkManagerImpl.java:182-212`, `FTB/data/ChunkTeamDataImpl.java:308-346`; 1.21.1 NeoForge same classes
- Versions: same signature in 1.20.1, 1.21.1, 1.21.11 and 26.1.x; the last two read on GitHub **[web]**.
- Asked by: batch-006 K3; Cited by: none yet

### PF-153 Open Parties and Claims: is there a query that fires no event and tells the player nothing?
- Fact: yes. `OpenPACServerAPI.get(MinecraftServer).getChunkProtection()` (`xaero.pac.common.server.api`) gives an `IChunkProtectionAPI`. In both methods true means refuse, and the entity may be null.
  - Place: `onEntityPlaceBlock(@Nullable Entity, ServerLevel, BlockPos)`. It never sends a message. Newer releases add `onEntityPlaceBlock(@Nullable BlockState, @Nullable Entity, ServerLevel, BlockPos)`, which also applies the item-use permission of PF-151; the three-argument form equals it with a null state. Neither applies the event's rules about air and an old state that is not air.
  - Use and break: `onBlockInteraction(@Nullable Entity, @Nullable InteractionHand, @Nullable ItemStack heldItem, ServerLevel, BlockPos, Direction, boolean breaking, boolean messages, boolean targetExceptions)`. With `messages` false it sends no message. The form without `targetExceptions` is deprecated and equals true.
  - Null entity: a protected claim refuses unless the matching option allows everyone.
  - No event, no block or slot packets. Two side effects when the entity is a `ServerPlayer`: if the player has OPAC's admin mode on but has lost the permission for it, the mode is switched off and a packet tells the client; and a stored group member whose name has changed has the stored name updated, which marks the config for saving and sends the change to clients.
  - Full passes are ignored by these queries.
  - For an actor with only a UUID: `hasChunkAccess(IPlayerConfigAPI, UUID)`, for the claim's full-access option, and `checkPlayerGroupExceptionOption`, for a single option. The newest release also has `hasChunkAccess(UUID, dimension id, chunkX, chunkZ)`.
- Checked: 1.20.1 Fabric `OPAC/server/claims/protection/api/IChunkProtectionAPI.java`, `OPAC/server/api/OpenPACServerAPI.java`, `OPAC/server/claims/protection/ChunkProtection.java:547-586`, `OPAC/server/player/config/group/custom/CustomPlayerConfigGroup.java` (`isDirectlyInGroup`)
- Versions: the same signatures in all eight branch heads **[web]**, apart from the renamed dimension id type. The four-argument place query is absent in 0.29.2 and present in 0.32.7 and 0.34.1; the changelog gives the behaviour under 0.30.0. Whether the published 1.21.4 build (0.31.6) has the method was not read.
- Unsettled: from which release the three-argument place query and the nine-argument interaction query exist. Check: the tags of the older releases.
- Asked by: batch-006 K3; Cited by: none yet

### PF-154 How does an administrator give a non-player actor permission in the two mods?
- Fact, FTB Chunks:
  - Server setting `fake_players`: ALLOW or DENY for every fake player, or CHECK.
  - Team settings: `allow_fake_players` (all fake players count as allies; default off), `allow_named_fake_players` (a list of names or UUIDs counted as allies; default empty), `allow_fake_players_by_id` (a fake player with a real player's UUID gets that player's standing; default on). The server config holds the defaults for new teams.
  - The first two help only while the protection is set to allies. Public allows every actor anyway. With private, only a fake player whose UUID is a team member's is allowed, and only with `allow_fake_players_by_id` on and `allow_fake_players` off (the code returns before the UUID test when `allow_fake_players` is on).
  - All of these apply to a fake `ServerPlayer`. An actor that is not a `ServerPlayer` is never refused, so there is nothing to give it.
- Fact, OPAC:
  - Groups in a player's or the server's config: a member can be added by name, and the claim's access options name the group. A fake player passes if its UUID is in the group. Adding an unknown name needs operator permission, and the mod then looks up the name's UUID.
  - The fake player's UUID may be the claim owner's or a party member's.
  - Server config `staticFakePlayers`: names or UUIDs, with the rule in PF-151; needs a restart. `staticFakePlayerClassExceptions` lists classes it does not apply to.
  - A null actor can be allowed only by an option that allows everyone.
  - Code can call `giveFullPass(UUID)`; it affects the events, not the queries.
- Checked: 1.20.1 `FTB/data/ChunkTeamDataImpl.java:308-346`, `FTB/FTBChunksWorldConfig.java`, `FTB/api/FTBChunksProperties.java`; 1.21.1 NeoForge `integrations/ftb-chunks-neoforge/assets/ftbchunks/lang/en_us.json:146-151, 173-177, 257-259`; 1.20.1 Fabric `OPAC/server/config/ServerConfig.java`, `OPAC/server/player/config/group/custom/CustomPlayerConfigGroup.java`, `ConfigGroupIncludePlayerCommand`
- Versions: FTB settings the same in the versions compared in PF-150; OPAC groups from 0.26.1.
- Unsettled: whether OPAC's name lookup finds a UUID for a name that is not a real account, such as "[Minecraft]". Check: add such a name to a group in a game.
- Asked by: batch-006 K3; Cited by: none yet

### PF-155 Which claim mods register a provider with Common Protection API, and is there a Forge or NeoForge build?
- Fact: **[web]** except where marked
  - Published versions are 1.0.0 and 2.0.0 only, as one Fabric artifact. No Forge or NeoForge artifact or source was found.
  - FTB Chunks: registers none (1.20.1 local source; the `main` file tree).
  - OPAC: registers none (1.20.1 local source; the 1.20 and 26.3 file trees).
  - Common Bridge (a separate mod, Fabric and Quilt, Minecraft 1.20, 1.20.1 and 1.20.2 only) registers a provider that asks OPAC's query with messages off. It answers "allowed" when it cannot find a player. No bridge for FTB Chunks was found.
  - Flan: registers one in its Fabric builds for 1.20.1, 1.21.1, 1.21.4, 1.21.8, 1.21.11, 26.1.x, 26.2 and 26.3. Its Forge and NeoForge builds do not.
  - Get Off My Lawn ReServed: registers one in every tag checked from 1.20.1 to 26.3 and on its main branch; on the main branch it works from a UUID without a player. Fabric builds exist for all ten of our versions.
  - Spawn Protection Integration: registers providers for spawn protection and the End portal. Builds listed for 1.21.1, 1.21.4 and 1.21.8 among our versions; its older listings were not read.
  - Leukocyte and Yet Another World Protector: none found on their default branches.
- Checked: **[web]** https://maven.nucleoid.xyz metadata for the API; https://github.com/BasiqueEvangelist/CommonBridge; https://github.com/Flemmli97/Flan; the Get Off My Lawn ReServed repository (Patbox); Modrinth version lists
- Versions: as listed.
- Corrected 2026-12-16: Get Off My Lawn ReServed's older builds, formerly open, do register the provider (tags listed in PF-160). `adr/ADR-3-protection-and-actors.md` cites this entry for FTB Chunks and Open Parties and Claims only, which is unchanged.
- Asked by: batch-006 K4; Cited by: none yet

### PF-156 Forge and NeoForge: what do the claim mods do when a mod posts the place event itself?
- Fact, the helpers: Forge `ForgeEventFactory.onBlockPlace(@Nullable Entity, BlockSnapshot, Direction)` and `onMultiBlockPlace(@Nullable Entity, List<BlockSnapshot>, Direction)`; NeoForge `EventHooks`, same names and parameters. They build the event, post it and return true if it was cancelled. They send nothing and revert nothing; the claim mods revert nothing either.
- Fact, by case, for a single event whose snapshot was taken before any change:

  | Case | FTB Chunks | OPAC |
  |---|---|---|
  | After `setBlock`, player or fake player, old state air | checks | checks |
  | After `setBlock`, player or fake player, old state not air | checks | allows without a check |
  | Before `setBlock`, player or fake player | checks | allows without a check |
  | Either time, null or non-player entity | allows | allows without a check |

  - "Before" is allowed by OPAC because the event reports the world's present state as the placed state: air over an empty position, and otherwise the old state is not air.
  - On refusal FTB Chunks also sends the player one packet for the held slot, and from 1.21.1 its action-bar message. OPAC's place handler sends nothing.
  - Multi event: FTB Chunks tests the first snapshot's position only; OPAC tests one position per chunk, also with a null entity (PF-151).
- Checked: Forge `F/event/ForgeEventFactory.java` 1.20.1:157-171, 1.21.1:248-255, 1.21.4:239-246, 1.21.8:218-224, 1.21.11:213-222; NeoForge `N/event/EventHooks.java` 1.21.1:187-199, 26.3:204-211; claim mods as in PF-150 and PF-151
- Versions: signatures are the same in every version.
- Unsettled: read, not run. Check: post each case in a claimed chunk.
- Asked by: batch-006 K5; Cited by: none yet

### PF-157 Forge and NeoForge: what else does the helper that posts the break event do?
- Fact, signatures:
  - Forge, all: `ForgeHooks.onBlockBreakEvent(Level, GameType, ServerPlayer, BlockPos)`, returning the experience, or -1 for refused.
  - NeoForge 1.21.1 to 26.1.1: `CommonHooks.fireBlockBreak(Level, GameType, ServerPlayer, BlockPos, BlockState)`, returning `BlockEvent.BreakEvent`. From 26.1.2 the third parameter is `Player` and the result is `BreakBlockEvent`.
  - All need a non-null player.
- Fact, before posting: the event starts as refused if the player's main-hand item may not break the block, or if the player's game mode restricts the position; on NeoForge also for operator blocks without permission.
- Fact, packets:
  - Forge 1.20.1: if the position has no block entity, the player is first sent a packet showing the block already gone.
  - Forge 1.21.1 to 1.21.11: if the position has no block entity, it calls `sendBlockUpdated` with the unchanged state and flags 3.
  - Forge, refused: the player is sent the block and, if any, the block entity's update packet.
  - NeoForge 1.21.1 to 26.1.1, refused: the player is sent the block. From 26.1.2 this happens only if a listener called `setNotifyClient(true)`; the default is off and OPAC's listener does not call it **[web]**.
- Fact, messages: the loaders send none. OPAC's listener sends chat messages on refusal; FTB Chunks shows its action-bar message (from 1.21.1).
- Fact, Forge 1.21.8 and 1.21.11, reading the result: the helper uses `BUS.fire(event).getResult().isDenied()`. `fire` discards whether a listener cancelled, and `isDenied` looks only at the event's `Result`. OPAC's listener there cancels by returning true and does not set the `Result` **[web]**. By reading, the helper therefore returns "allowed" when OPAC has refused. When a player mines, OPAC also refuses at `LeftClickBlock`, which comes earlier. FTB Chunks has no build for these.
- Fact: constructing and posting the event object directly, without the helper, skips the checks and packets above. On Forge the event's constructor computes experience from the player's main-hand item.
- Checked: Forge `F/common/ForgeHooks.java` 1.20.1:514, 1.21.1:410, 1.21.4:407, 1.21.8:419-456, 1.21.11:422-459; 1.21.8 `F/event/level/BlockEvent.java` (`BreakEvent`); 1.21.11 `forge-eventbus/net/minecraftforge/eventbus/internal/CancellableEventBusImpl.java` (`post`, `fire`), `InvokerFactory.java:297-325`; NeoForge `N/common/CommonHooks.java` 1.21.1:565, 1.21.4:566, 1.21.8:575, 1.21.11:581, 26.1:575, 26.1.1:578, 26.1.2:601, 26.2:600, 26.3:606; 26.1.2 `N/event/level/block/BreakBlockEvent.java:31-74`
- Versions: as listed.
- Unsettled: the Forge 1.21.8 and 1.21.11 result. Check: in a claim on Forge with OPAC, call the helper for a player without access and look at the returned value.
- Asked by: batch-006 K5; Cited by: none yet

### PF-158 What do the game's own permission checks cover, and does a fake player pass them?
- Fact:

  | Method | Signature by version | Covers | Fake player |
  |---|---|---|---|
  | `ServerLevel.mayInteract` | 1.20.1 to 1.21.4 `(Player, BlockPos)`; from 1.21.8 `(Entity, BlockPos)` | spawn protection and the world border; from 1.21.8 an entity that is not a `Player` is always allowed | treated like any player |
  | `MinecraftServer.isUnderSpawnProtection` | `(ServerLevel, BlockPos, Player)` in all | true (refuse) only on a dedicated server, in the spawn dimension, inside the radius, when at least one operator exists and the player is not one | refused, unless its profile is an operator's |
  | `Player.mayUseItemAt` | `(BlockPos, Direction, ItemStack)` in all | true if the player may build; otherwise the stack's can-place-on list against the block behind that face | passes by default |
  | `Player.mayBuild` | `()` in all | the `mayBuild` ability | passes by default |
  | `Player.blockActionRestricted` | `(Level, BlockPos, GameType)` in all | adventure and spectator only: spectator is restricted; in adventure the `mayBuild` ability or the main-hand item's can-break list allows | not restricted by default |
  | `ItemStack` can-place-on | 1.20.1 `hasAdventureModePlaceTagForBlock(Registry<Block>, BlockInWorld)`; from 1.21.1 `canPlaceOnBlockInAdventureMode(BlockInWorld)` | the stack's list only | does not involve the player |

  - The spawn protection test needs a non-null player once an operator exists: it reads the player's profile.
  - None of these asks a claim mod. None sends a message.
  - "By default" for a fake player: `mayBuild` starts true. Its game mode starts as survival up to 1.21.8. From 1.21.11 `ServerPlayer`'s constructor sets the server's default game mode, so an adventure or spectator default restricts a fake player too.
  - The spawn dimension is the overworld up to 1.21.8 and the dimension of the world's respawn data from 1.21.11.
- Checked: 1.20.1 `MC/server/level/ServerLevel.java:755`, `MC/server/dedicated/DedicatedServer.java:365`, `MC/world/entity/player/Player.java:193, 1772, 1786`, `MC/world/item/ItemStack.java:1011-1019`; 1.21.8 `MC/server/level/ServerLevel.java:805`; 1.21.11 `MC/server/dedicated/DedicatedServer.java:518`, `MC/server/level/ServerPlayer.java:375-376`; fake player classes as in PF-50
- Versions: the methods were extracted and compared in all ten vanilla versions. Loader-patched copies were the same where checked: Forge 1.20.1 and 1.21.11, NeoForge 26.3.
- Asked by: batch-006 K6; Cited by: none yet

### PF-159 What happens beyond an answer when a mod posts a second use-block event for another position in the same click?
- Fact, the loader: only builds the event, runs the listeners and returns the result. No message, packet or item use. Every other mod's listener runs again as well.
  - Forge 1.20.1 `ForgeHooks.onRightClickBlock(Player, InteractionHand, BlockPos, BlockHitResult)`; Forge 1.21.1 and 1.21.4 the same method on `ForgeEventFactory`; Forge 1.21.8 and 1.21.11 have no helper, and the event is posted on `PlayerInteractEvent.RightClickBlock.BUS`.
  - NeoForge, all: `CommonHooks.onRightClickBlock`, same parameters.
  - Fabric, all: `UseBlockCallback.EVENT.invoker().interact(player, level, hand, hitResult)`; the first result that is not PASS ends it.
- Fact, the claim mods use no item, and when they allow, they do nothing else. They test the item the player holds at that moment. When they refuse:
  - FTB Chunks sends one packet for the held slot; from 1.21.1 it shows its action-bar message, at most once in 2 seconds per player; a refused fake player is logged.
  - OPAC sends its chat message or messages on every refused call, with no time limit between them. It sends no packet to correct the client.
- Checked: Forge 1.20.1 `F/common/ForgeHooks.java:801`; `F/event/ForgeEventFactory.java` 1.21.1:972, 1.21.4:964; 1.21.8 `F/event/entity/player/PlayerInteractEvent.java`; NeoForge `N/common/CommonHooks.java` 1.21.1:822, 26.3:876; Fabric `FA/api/event/player/UseBlockCallback.java`; claim mods as in PF-150 and PF-151
- Versions: as listed.
- Asked by: batch-006 K7; Cited by: none yet

### PF-160 Where do Flan and Get Off My Lawn ReServed refuse a player's click on a block?
- Fact, the point in the click (Fabric): both listen to `UseBlockCallback`, each in its own phase ordered before the default one (`flan:events`, `goml:protection`). Fabric API calls it at the start of `ServerPlayerGameMode.useItemOn`, before the block's use and the item's use. **[web]** for the two mods
- Fact, Get Off My Lawn ReServed (Fabric only): the listener returns FAIL and shows an action-bar message. It tests the clicked position and then the neighbour on the clicked face. There is no later use mixin. On its main branch a mixin in `BlockItem.place` also refuses placement when a player is given; the 1.20.1 and 1.21 tags have no such mixin.
- Fact, Flan on Fabric, two steps:
  - The listener decides "block use refused" and "item use refused" separately. It returns FAIL only if both are refused. Otherwise it returns PASS and stores the two answers as flags on the player's `ServerPlayerGameMode`.
  - Its `ServerPlayerGameModeMixin` applies the flags later in `useItemOn`. 1.20.1: just before the block's use it makes the code take the path that skips the block's use, and before the item's use it returns PASS. 1.21.4 does the same as 1.20.1. 1.21.1 and 1.21.8 to 26.4: it wraps the calls to `BlockState.useItemOn` and `ItemStack.useOn` and does not make the refused one.
  - So with block use refused and item use not refused (as in every refused click with an empty hand), the callback's result is PASS although the block's use is refused. A listener in a later phase still runs.
  - The flags are public through `ItemUseBlockFlags.fromPlayer(player)`: `allowUseBlocks()` and `allowUseItems()` in 1.20.1, with a `flan$` prefix from 1.21.1. They hold the answer of the last callback call that got past Flan's tools, so calling the callback again for another position replaces them, also for the rest of the real click.
- Fact, Flan on Forge 1.20.1 and NeoForge: `RightClickBlock` at priority HIGHEST. A refusal does not cancel the event. It sets `useBlock` to DENY (NeoForge: FALSE) and, separately, `useItem` to DENY (FALSE). It cancels, with SUCCESS, only for Flan's own claiming and inspection tools.
- Checked: **[web]** 2026-12-16, https://github.com/Flemmli97/Flan branches `1.20.1` ccef47bec0, `1.21` 58b67a42bc, `26.4` fa50e94c7d: `FlanFabric.java` (`useBlocks`, `applyPriorityListener`), `fabric/mixin/ServerPlayerGameModeMixin.java`, `api/fabric/ItemUseBlockFlags.java`, `BlockInteractEventsForge.java`, `BlockInteractEventsNeoForge.java`; https://github.com/Patbox/get-off-my-lawn-reserved tags `1.9.4+1.20.1`, `1.13.1+1.21` and `main` 8471a34e07: `EventHandlers.java`, `mixin/BlockItemMixin.java`. Local: 1.20.1 and 1.21.1 `fabric-api/fabric-events-interaction-v0/net/fabricmc/fabric/mixin/event/interaction/ServerPlayerInteractionManagerMixin.java` (`interactBlock`), 1.21.11 `ServerPlayerGameModeMixin.java:82-84`
- Versions: Flan's branches 1.21.4, 1.21.8, 1.21.11, 26.1, 26.2 and 26.3 have the same callback registration, the flags and the mixin, and on NeoForge the same event and priority (read in full for 1.21.4, found by search in the others). Get Off My Lawn ReServed's listener and phase were found by search in its tags for 1.21.3, 1.21.4-rc3, 1.21.7, 1.21.11, 26.1.1, 26.1.2, 26.2 and 26.3.
- Unsettled: read, not run.
- Asked by: batch-007; Cited by: none yet

### PF-262 Forge 1.20.1 to 1.21.11: how does a mod build and post `BlockEvent.BreakEvent` itself?
- Fact:
  - 1.20.1 to 1.21.4: `public BreakEvent(Level level, BlockPos pos, BlockState state, Player player)`, a static nested class of `BlockEvent`. Forge posts it as `event.setCanceled(...); MinecraftForge.EVENT_BUS.post(event);` and then reads `event.isCanceled()`. `post` returns a boolean, true when cancelled.
  - 1.21.8 and 1.21.11 (event bus 7, PF-49): `public BreakEvent(Level level, BlockPos pos, BlockState state, Player player, Result result)`; the last argument is the starting result (Forge passes `Result.DENY` if an earlier check refused, otherwise `Result.DEFAULT`). The event has its own bus, `BlockEvent.BreakEvent.BUS` (a `CancellableEventBus`). Forge posts it as `BlockEvent.BreakEvent.BUS.fire(event).getResult().isDenied()`. `fire(T)` returns the event; `post(T)` returns a boolean, true when cancelled. In 1.21.8 `BreakEvent` is `public static final class ... extends BlockEvent implements Cancellable, HasResult`; in 1.21.11 `BlockEvent` is an interface and `BreakEvent` is `final class BreakEvent extends MutableEvent implements Cancellable, BlockEvent, HasResult`, still reached as `BlockEvent.BreakEvent`.
  - The constructor works out the experience to drop from the player's held tool in every version, so the player must not be null.
- Checked: 1.20.1 Forge `F/event/level/BlockEvent.java:72-95`, `F/common/ForgeHooks.java:540-552`; 1.21.8 Forge `F/event/level/BlockEvent.java:74-100`, `F/common/ForgeHooks.java:435-445`; 1.21.11 Forge `F/event/level/BlockEvent.java:56-83`, `F/common/ForgeHooks.java:438-448`, `forge-eventbus/net/minecraftforge/eventbus/api/bus/CancellableEventBus.java`, `EventBus.java:19-21`
- Versions: 1.21.1 (`BlockEvent.java:68`, `ForgeHooks.java:430`) and 1.21.4 (`:69`, `:427`) as 1.20.1. No Forge source for 26.1 and later.
- Asked by: batch-019 L1; Cited by: none yet

### PF-263 NeoForge 1.21.1 to 26.3: how does a mod build and post the break event itself?
- Fact:
  - 1.21.1 to 26.1.1: `public BreakEvent(Level level, BlockPos pos, BlockState state, Player player)`, class `BlockEvent.BreakEvent extends BlockEvent implements ICancellableEvent` in `net.neoforged.neoforge.event.level`.
  - 26.1.2 to 26.3: `public BreakBlockEvent(Level level, BlockPos pos, BlockState state, Player player)`, class `BreakBlockEvent extends BlockEvent implements ICancellableEvent` in the new package `net.neoforged.neoforge.event.level.block`. `BlockEvent.BreakEvent` is gone.
  - Posting is the same in all versions: `event.setCanceled(...); NeoForge.EVENT_BUS.post(event);` then `event.isCanceled()`. `IEventBus.post(T)` returns the event.
- Checked: 1.21.1 NeoForge `N/event/level/BlockEvent.java:69-80`, `N/common/CommonHooks.java:580-592`, `neoforge-bus/net/neoforged/bus/api/IEventBus.java:26`; 26.3 NeoForge `N/event/level/block/BreakBlockEvent.java:31-56`, `N/common/CommonHooks.java:620-632`
- Versions: constructor line 72 in 1.21.4 to 26.1.1, 35 in 26.1.2 to 26.3. `CommonHooks` call at 583 (1.21.4), 592 (1.21.8), 598 (1.21.11), 592 (26.1), 595 (26.1.1), 617 (26.1.2), 616 (26.2), 622 (26.3).
- Asked by: batch-019 L2; Cited by: none yet

### PF-264 Fabric: how does a mod fire `PlayerBlockBreakEvents.AFTER` itself?
- Fact: `PlayerBlockBreakEvents.AFTER.invoker().afterBlockBreak(level, player, pos, state, blockEntity)`, with types `(Level, Player, BlockPos, BlockState, @Nullable BlockEntity)` in every version; only the first parameter's name changes (`world` to 1.21.11, `level` from 26.1). Fabric API fires it from a mixin into the server's player break code, just before `Block.destroy`, on the server only (clients have `ClientPlayerBlockBreakEvents.AFTER`). The state it passes is the state before the break: to 1.21.11 the captured state; from 26.1 the state returned by `playerWillDestroy`.
- Checked: 1.20.1 Fabric API `FA/api/event/player/PlayerBlockBreakEvents.java:58-108`, `FA/mixin/event/interaction/ServerPlayerInteractionManagerMixin.java:116-119`; 26.3 Fabric API `FA/api/event/player/PlayerBlockBreakEvents.java:64-114`, `FA/mixin/event/interaction/ServerPlayerGameModeMixin.java:118-121`
- Versions: interface the same in all versions (line 111 from 1.21.1 to 1.21.11, 113 from 26.1). The mixin class is `ServerPlayerGameModeMixin` from 1.21.11.
- Asked by: batch-019 L3; Cited by: none yet

### PF-281 Players: do respawning and leaving the End make a new `ServerPlayer`, and what stays the same?
- Fact:
  - Respawning after death makes a new `ServerPlayer`: `PlayerList.respawn` removes the old one, builds a new one with the same `GameProfile` object (and client information from 1.20.2), sets `newPlayer.connection = oldPlayer.connection`, copies data with `restoreFrom`, gives it the old entity id (`setId`), and puts it in the player lists. The game packet listener reassigns its own `player` field to the new object.
  - Leaving the End through the exit portal also goes through `respawn` (with all data kept), so it also makes a new object: 1.20.1 always, through `changeDimension` from the End to the overworld; from 1.21.1 only when the player has not seen the credits (`EndPortalBlock` calls `showEndCredits`); otherwise the player is teleported as the same object.
  - From join to leave the same objects are: the `ServerGamePacketListenerImpl` (`player.connection`), its `Connection`, the `GameProfile` and so the UUID, and the entity id. The `ServerPlayer` object changes at each respawn. Hooks at this point: Forge and NeoForge post the clone event from `ServerPlayer.restoreFrom` (`ForgeEventFactory.onPlayerClone`, `EventHooks.onPlayerClone`, with old and new player) and the respawn event at the end of `respawn` (`firePlayerRespawnEvent`); Fabric API fires `ServerPlayerEvents.COPY_FROM` from `restoreFrom` and `AFTER_RESPAWN` (old and new player) after `respawn`.
- Checked: 1.20.1 vanilla `MC/server/players/PlayerList.java:472-545`, `MC/server/network/ServerGamePacketListenerImpl.java:1525-1540`, `MC/server/level/ServerPlayer.java:740-752`; 1.21.1 vanilla `PlayerList.java:442-478`, `ServerGamePacketListenerImpl.java:1552-1568`, `ServerPlayer.java:839-846`, `MC/world/level/block/EndPortalBlock.java:53-57`; 26.3 vanilla `PlayerList.java:387-428`, `ServerGamePacketListenerImpl.java:1930-1941`, `EndPortalBlock.java:65`; 1.20.1 Forge `FP/server/level/ServerPlayer.java:1250`, `FP/server/players/PlayerList.java:555`; 26.3 NeoForge `NP/server/level/ServerPlayer.java:1756`, `NP/server/players/PlayerList.java:450`; 1.20.1 and 26.3 Fabric API `fabric-entity-events-v1` `PlayerManagerMixin`/`PlayerListMixin`, `ServerPlayerEntityMixin`/`ServerPlayerMixin`
- Versions: same from 1.21.1 to 26.3 (1.21.11 `PlayerList.java:391-428`).
- Asked by: batch-021 question 3; Cited by: none yet
