# Clicks

Format and rules: `INDEX.md`. Paths are under `platform-<version>/`, shortened as in `placement.md`: `MC/` = `minecraft/net/minecraft/`; `F/` = `forge/net/minecraftforge/`; `FP/` = `forge/minecraft-patched/net/minecraft/`; `N/` = `neoforge/net/neoforged/neoforge/`; `NP/` = `neoforge/minecraft-patched/net/minecraft/`; `FA/` = `fabric-api/fabric-events-interaction-v0/net/fabricmc/fabric/`; `FB/` = `fabric-api/fabric-api-base/net/fabricmc/fabric/`. "All versions" means every release version in `sources.md`, at the loader builds there. Everything here was read in source; nothing was run in the game.

Words used here:
- Block click: the client call `MultiPlayerGameMode.useItemOn` and its packet `ServerboundUseItemOnPacket`.
- Item click: the client call `MultiPlayerGameMode.useItem` and its packet `ServerboundUseItemPacket`.
- Predict: the client runs the same block and item code as the server, before the server has answered.
- Consuming result: one for which `consumesAction()` is true (the success and consume forms in PF-162).

### PF-161 Client: what runs, and what is sent, from the use key to the last packet?
- Fact, when a click starts:
  - Once per tick the client updates the hit target, sends a changed held slot, then, only with no screen and no overlay open, handles keys. Entities tick after that. 26.2 and 26.3 send the held slot before updating the hit target.
  - While the player is using an item, waiting use clicks are discarded and no click starts; the item is released once the key is up.
  - Otherwise each waiting press calls `startUseItem`. Then, if the key is down, `rightClickDelay` is 0 and no item is in use, it is called again. Each call sets the delay to 4 ticks, so a held key repeats every 4 ticks.
  - `startUseItem` does nothing while a block is being broken or while `isHandsBusy` (rowing a boat).
- Fact, per hand, main hand first, then off hand:
  1. A disabled item ends the whole click.
  2. Target:
     - Entity: interact packets. A consuming result ends the click; otherwise step 3 follows for the same hand.
     - Block: the block click. A consuming result or FAIL ends the click: no item click, no other hand. PASS goes on to step 3.
     - None: step 3 at once.
  3. Item click, only if this hand holds something. A consuming result ends the click. PASS and FAIL go on to the other hand.
- Fact, packets:
  - A block click runs the prediction first and sends its packet afterwards, whatever the result. So a packet sent from inside a block's or item's use method leaves before the click's packet. Outside the world border the result is FAIL and nothing is sent.
  - An item click sends its packet whatever the result, also on cooldown. In 1.20.1 a movement packet with the view direction goes first; from 1.21.1 the direction is in the packet.
  - Both send a changed held slot first.
  - A click on a block that everything passes, with both hands full, sends four packets: block and item for the main hand, then block and item for the off hand.
  - For no target and empty hands nothing is sent.
- Fact, block-click prediction: a spectator stops here (PF-175). Then the block's use, unless skipped for sneaking (PF-168). Then, if the block did not return a consuming result, `ItemStack.useOn`, unless the hand is empty or the item is on cooldown. A FAIL from the block's use does not stop `useOn`. The stack changes on the client at once; in creative the count is put back. Block changes are recorded under the packet's sequence number (PF-166).
- Checked: 1.20.1 vanilla `MC/client/Minecraft.java:1657-1728, 1740-1860, 1866-1972`, `MC/client/multiplayer/MultiPlayerGameMode.java:270-276, 302-389, 414-428`
- Versions: same order in all versions except as stated. An entity target needs `isWithinEntityInteractionRange` from 1.21.11. Up to 1.21.11 an entity click is two calls and packets (`interactAt`, then `interact`); from 26.1 one. 26.3 also puts a transformed held item in the hand.
- Asked by: batch-008 L1; Cited by: none yet

### PF-162 Which click results exist, and what does each do on the client?
- Fact:

| Result | Versions | Block click: item click and other hand still run? | Client swings? |
| --- | --- | --- | --- |
| `SUCCESS` | all | no | yes |
| `SUCCESS_NO_ITEM_USED` | 1.21.1 | no | yes |
| `SUCCESS_SERVER` | 1.21.4 and later | no | no; the server swings the arm |
| `CONSUME` | all | no | no |
| `CONSUME_PARTIAL` | 1.20.1, 1.21.1 | no | no |
| `PASS` | all | yes | no |
| `FAIL` | all | no | no |

  - After an item click, `FAIL` acts like `PASS`: the other hand is still tried.
  - From 1.21.1 block use is two methods. `useItemOn` runs first. `useWithoutItem` runs only if `useItemOn` answered "try with empty hand", and only for the main hand. That answer is the default. It is `ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION` in 1.21.1 and `InteractionResult.TRY_WITH_EMPTY_HAND` from 1.21.4. The default `useWithoutItem` returns `PASS`.
- Checked: 1.20.1, 1.21.1, 1.21.4, 26.3 vanilla `MC/world/InteractionResult.java`; 1.21.1 `MC/world/ItemInteractionResult.java`; callers as in PF-161; defaults 1.21.1, 1.21.4, 26.3 `MC/world/level/block/state/BlockBehaviour.java` (`useItemOn`, `useWithoutItem`)
- Versions: an enum in 1.20.1 and 1.21.1, a sealed interface from 1.21.4. 26.3 renames the swing sources.
- Asked by: batch-008 L1; Cited by: none yet

### PF-163 Forge and NeoForge, client: which events can stop a right click, and what still happens?
- Fact, in order, for each hand:

| Hook | When | If it stops the click | Packet | Item click, other hand | Swing |
| --- | --- | --- | --- | --- | --- |
| `InputEvent.InteractionKeyMappingTriggered` | before the target is looked at; also for a click on air | cancelled | none | neither: the whole `startUseItem` call ends | only if `shouldSwingHand()`, true by default |
| `RightClickBlock` | first step of the block-click prediction | cancelled: returns `getCancellationResult()`, PASS by default | sent | as that result says (PF-162); with the default PASS both run | as that result says |
| NeoForge `UseItemOnBlockEvent`, then `Item.onItemUseFirst` | after `RightClickBlock` | any result but PASS | sent | as that result says | as that result says |
| `RightClickItem` | in the item-click prediction, after the cooldown check | cancelled: returns its result, PASS by default | sent | other hand runs after PASS or FAIL | as that result says |
| `RightClickEmpty` | no target and empty hand | cannot be cancelled | none | go on | none |

  - `InteractionKeyMappingTriggered` is posted at each repeat while the key is held, and once per hand unless the first hand ended the click. It is not posted while a block is being broken or `isHandsBusy`. `setSwingHand(false)` without cancelling stops the swing after a block or entity click.
  - `RightClickBlock` can also be left uncancelled with use-block or use-item set to deny. If the item use is denied and the block does not take the click, the result is PASS, so the item click still follows.
  - The server is not told that a client listener cancelled `RightClickBlock`: it gets the same packet and posts its own event.
  - An entity target has `EntityInteractSpecific` (up to 1.21.11) and `EntityInteract`.
- Checked: 1.20.1 Forge `FP/client/Minecraft.java:1737-1821`, `FP/client/multiplayer/MultiPlayerGameMode.java:339-441`, `F/event/entity/player/PlayerInteractEvent.java`, `F/common/ForgeHooks.java:771-811`; 1.21.11 Forge `FP/client/multiplayer/MultiPlayerGameMode.java:376-409`; 1.21.1 NeoForge `NP/client/multiplayer/MultiPlayerGameMode.java:331-400`, `N/event/entity/player/PlayerInteractEvent.java`
- Versions: all these exist in every version of the two loaders, with the exceptions stated. On Forge 1.21.8 and 1.21.11 each event has its own bus. NeoForge 26.1 and later apply `setSwingHand(false)` to item clicks too. NeoForge 26.3 posts `InteractionKeyMappingTriggered` after the disabled-item check.
- Asked by: batch-008 L2; Cited by: none yet

### PF-164 Fabric, client: which callbacks can stop a right click, and what still happens?
- Fact:
  - Fabric API has no event before the target is looked at and none for a click on air with an empty hand. `ClientPreAttackCallback` covers the attack key only.
  - `UseBlockCallback` runs in `useItemOn` after the held slot is sent and the world border checked, and before the prediction. It is not called for a spectator. PASS goes on. Any other result is returned without prediction, and then acts as in PF-162.

| Result from a client `UseBlockCallback` listener | Packet sent, 1.20.1 to 1.21.4 | Packet sent, 1.21.8 and later | Item click, other hand |
| --- | --- | --- | --- |
| `SUCCESS` | yes | yes | neither |
| `CONSUME` and other consuming results | no | yes | neither |
| `FAIL` | no | no | neither |

  - `UseItemCallback` runs at the start of `useItem`, not for a spectator. Any result but PASS is returned without prediction; the packet is sent only for `SUCCESS`, in all versions. From 1.21.1 it runs before the held slot is sent.
  - `UseEntityCallback` runs before the interact call. Any result but PASS ends the whole click.
  - From 1.21.11, `BlockEvents.USE_ITEM_ON`, `BlockEvents.USE_WITHOUT_ITEM`, `ItemEvents.USE_ON` and `ItemEvents.USE` run inside the prediction and again on the server. The packet is sent whatever they return. They replace the result of their own step only, and null means no answer. A skipped step (PF-168) does not call its event.
- Checked: 1.20.1 Fabric `FA/mixin/event/interaction/client/ClientPlayerInteractionManagerMixin.java`, `FA/mixin/event/interaction/client/MinecraftClientMixin.java`; every version's copy compared (from 1.21.11 `MultiPlayerGameModeMixin`, `MinecraftMixin`)
- Versions: the three `Use...Callback` events exist in all versions; differences as stated.
- Asked by: batch-008 L2; Cited by: none yet

### PF-165 What does the server do when its answer to a click differs from the client's?
- Fact:
  - The server handles each packet by itself. It does not know the client's result, does not go through the hands, and does not start an item click after a block click.
  - Client PASS, server takes or refuses the click: the client has already sent its item click, and those for the other hand. The server handles them too. So after a server listener returns success or fail for a block click, the same item can still be used by the item-click packet, and the off hand can still use the block or its own item.
  - Client success, consume or fail, server PASS: no further packet comes, so nothing more happens.
  - A cancelled `RightClickBlock` or a `UseBlockCallback` result other than PASS stops the block's use and `ItemStack.useOn` for that one packet only. `RightClickItem` and `UseItemCallback` are the hooks for the item-click packet.
  - The server posts `RightClickBlock` and calls `UseBlockCallback` before its spectator check, so spectators are included. On Fabric the client call leaves them out (PF-164).
  - Swing: the server swings for `SUCCESS` in 1.20.1 and 1.21.1, and from 1.21.4 only for `SUCCESS_SERVER`. In 26.3 it acts on both kinds.
- Checked: 1.20.1 vanilla `MC/server/network/ServerGamePacketListenerImpl.java:1050-1108`, `MC/server/level/ServerPlayerGameMode.java:266-356`; 1.20.1 Forge `FP/server/level/ServerPlayerGameMode.java:347-412`; 1.21.11 Forge the same file `:376-420`; 1.20.1 Fabric `FA/mixin/event/interaction/ServerPlayerInteractionManagerMixin.java`
- Versions: same in all versions, swing apart. Order of checks: PF-35, PF-44.
- Asked by: batch-008 L3; Cited by: none yet

### PF-166 Which corrections does a client get after a click?
- Fact, blocks:
  - The vanilla packet handler acknowledges the sequence number at the start of `handleUseItemOn`; the acknowledgement goes out with the next connection tick. On it the client puts every position it predicted under that number, or an earlier one, back to the last state the server sent. Server updates for such positions are held until then.
  - The handler also sends the clicked block and the block on the clicked face, whatever the result, also after a spawn-protection refusal. It does not if the item is disabled, the block is out of reach or the hit location is invalid.
  - From 1.21.4 nothing is done, not even the acknowledgement, until the server counts the client as loaded.
- Fact, held stack:
  - A block click sends no slot packet of its own. The menu sends a slot when the server's stack differs from the one it last sent, not when it differs from what the client shows. So if the client predicted one item fewer and the server changed nothing, vanilla sends nothing for it until that slot changes or the whole inventory is resent.
  - An item click resends the whole inventory if the stack changed or has a use duration and the player is not left using an item.
  - Loader or mod additions: NeoForge 1.21.11 and later resend the slot after a cancelled place event (PF-41); FTB Chunks sends a held-slot packet itself (PF-159).
- Checked: 1.20.1 vanilla `MC/server/network/ServerGamePacketListenerImpl.java:253-257, 1050-1092`, `MC/server/level/ServerPlayerGameMode.java:266-307`, `MC/world/inventory/AbstractContainerMenu.java:180-246`, `MC/server/level/ServerPlayer.java:459`, `MC/client/multiplayer/ClientLevel.java:128-166`, `MC/client/multiplayer/prediction/BlockStatePredictionHandler.java`
- Versions: same in all versions except as stated. 26.3 `AbstractContainerMenu.java:252-262` compares through `RemoteSlot`, with the same effect here.
- Unsettled: that a wrongly predicted count stays visible was read, not run.
- Asked by: batch-008 L3; Cited by: none yet

### PF-167 How can a listener for a block click be the last one, and on which sides is it called?
- Fact:

| Loader | Way to be late | Limit |
| --- | --- | --- |
| Forge 1.20.1 to 1.21.4, NeoForge | priority `LOWEST` | runs in registration order among `LOWEST` listeners; skipped after a cancel unless registered to receive cancelled events |
| Forge 1.21.8, 1.21.11 | `Priority.LOWEST` (-127), on `RightClickBlock.BUS` | same order rule; after a cancel only monitoring listeners (-128) run, and they cannot cancel |
| Fabric | own phase, with `addPhaseOrdering(Event.DEFAULT_PHASE, ownPhase)`, then `register(ownPhase, listener)` | not called once an earlier listener returned anything but PASS |

  - Fabric: inside one phase, registration order. Two phases that are both only ordered after the default one run by identifier, lowest first. Another mod can order its phase after this one.
  - No loader has a way to be last whatever other mods do.
  - Sides: both events are called on the client (render thread) and on the server (server thread), once for each block click. On Fabric the client call leaves out spectators. If a Fabric client listener stops the click without a packet (PF-164), the server call does not happen. On Forge and NeoForge the server call happens even if the client's was cancelled.
- Checked: 1.20.1 `forge-eventbus/net/minecraftforge/eventbus/api/EventPriority.java`; 1.21.11 `forge-eventbus/net/minecraftforge/eventbus/api/listener/Priority.java`, `.../api/bus/CancellableEventBus.java`; 1.21.1 `neoforge-bus/net/neoforged/bus/api/EventPriority.java`; 1.20.1 Fabric `FB/api/event/Event.java`, `FB/impl/base/event/ArrayBackedEvent.java`, `FB/impl/base/toposort/NodeSorting.java`. Order within a priority and after a cancel: PF-49.
- Versions: the Fabric phase code is the same in all versions (compared; only imports and one constructor call differ). Event bus builds read: as in PF-49.
- Asked by: batch-008 L4; Cited by: none yet

### PF-168 When does sneaking skip the block's own use, and what does a sneak-click with a torch reach first?
- Fact:

| Loader | The block's use is skipped when |
| --- | --- |
| Vanilla, Fabric | `isSecondaryUseActive()` (the sneak state) and the main hand or the off hand holds something |
| Forge, NeoForge | the same, and for at least one hand `ItemStack.doesSneakBypassUse` is false. It is true for an empty hand, else it asks `Item.doesSneakBypassUse`, false by default |

  - The test is the same on client and server and looks at both hands, whichever hand is clicking. So a torch in the off hand also makes the empty main hand's click skip the block.
  - A skipped use calls none of the block's methods: not `use`, `useItemOn` or `useWithoutItem`.
  - On Forge and NeoForge, `RightClickBlock` use-block set to allow (TRUE on NeoForge) runs the block's use even when sneaking; deny skips it always.
  - Sneak-click with a torch on a block that has its own use, in order:
    - Forge: `InteractionKeyMappingTriggered` (client), `RightClickBlock`, `Item.onItemUseFirst`, `ItemStack.useOn`.
    - NeoForge: the same, with `UseItemOnBlockEvent` before `onItemUseFirst` and again at the start of `ItemStack.useOn`. Its block phase is not reached.
    - Fabric: `UseBlockCallback`, then `ItemStack.useOn` (from 1.21.11 `ItemEvents.USE_ON` there).
  - The first block method reached is `canBeReplaced`, asked by the placement (PF-37).
- Checked: 1.20.1 vanilla `MC/client/multiplayer/MultiPlayerGameMode.java:324-360`, `MC/server/level/ServerPlayerGameMode.java:309-356`; 1.20.1 Forge `FP/client/multiplayer/MultiPlayerGameMode.java:373-374`, `FP/server/level/ServerPlayerGameMode.java:379`, `F/common/extensions/IForgeItemStack.java:410-413`, `F/common/extensions/IForgeItem.java:325-328`; 1.21.1 and 26.3 NeoForge `N/common/extensions/IItemStackExtension.java`, `N/common/extensions/IItemExtension.java`
- Versions: same in all versions. No item in Minecraft, Forge or NeoForge overrides `doesSneakBypassUse` (searched in every version).
- Asked by: batch-008 L5; Cited by: none yet

### PF-169 If a client sends a payload and then a block click, does the server handle them in that order?
- Fact: the client has one connection, and packets arrive in the order sent. What differs is the queue each handler goes through to reach the server thread.

| Loader and version | Payload handler that runs on the server thread | Order kept? |
| --- | --- | --- |
| Fabric, all | same queue as the click (1.20.1 raw handlers run on the network thread, earlier) | yes |
| NeoForge, all | same queue as the click | yes |
| Forge 1.20.1 to 1.21.8 | `enqueueWork` uses the same queue as the click | yes |
| Forge 1.21.11 | `enqueueWork` and `consumerMainThread` use the server's task queue; the click uses `PacketProcessor` | not always |

  - Forge 1.21.11: the server empties `PacketProcessor` just before each tick and runs tasks in the wait after a tick. If both packets arrive after the last task has run, or the server has no spare time in that wait, the click is handled first. Without spare time a task can wait several ticks.
  - A Forge 1.21.11 handler registered for the network thread runs on arrival, before the click is handled.
- Checked: 1.20.1 vanilla `MC/network/Connection.java:194-251`, `MC/util/thread/BlockableEventLoop.java:81-120`; 1.21.11 vanilla `MC/server/MinecraftServer.java:1048-1058`; 1.21.11 Forge `F/event/network/CustomPayloadEvent.java:84-95`, `FP/server/MinecraftServer.java:1074-1082`. Payload threads: PF-77 to PF-80.
- Versions: vanilla packets use the server's task queue up to 1.21.8 and `PacketProcessor` from 1.21.11.
- Unsettled: how often the order is reversed on Forge 1.21.11. Settled by logging both handlers on a busy server. A way to keep the order: PF-176.
- Asked by: batch-008 L6; Cited by: none yet

### PF-170 Which packet carries the sneak state, and is it handled before the click?
- Fact:

| Versions | Packet |
| --- | --- |
| 1.20.1 to 1.21.4 | `ServerboundPlayerCommandPacket`, press or release, sent on change. In 1.20.1 a passenger sends `ServerboundPlayerInputPacket` each tick instead |
| 1.21.8 and later | `ServerboundPlayerInputPacket`, sent on change; its sneak state is ignored until the server counts the client as loaded |
| all | entity-interact packets also carry the state and set it |

  - Keys are handled before the player ticks, and the player's tick reads the sneak key and sends the change. So a click uses the state read in an earlier tick, whose packet was already sent. Both are vanilla packets in one queue, so the server handles the state first and tests the same value as the client did.
  - 26.3 sends it from `LocalPlayer.sendChanges`, after entities and block entities tick; the order towards the next click is the same.
  - Exceptions, where the server's value changes without the client's: up to 26.1.2 the server clears it when a passenger dismounts by sneaking, and a respawn makes a new `ServerPlayer`. The client sends it again only on a change.
- Checked: 1.20.1 vanilla `MC/client/player/LocalPlayer.java:255-264`, `MC/world/entity/player/Player.java:486`, `MC/server/players/PlayerList.java:487`; 1.21.4 `LocalPlayer.java:303-312`; 1.21.8 `MC/server/network/ServerGamePacketListenerImpl.java:394-400`; 26.3 `MC/client/Minecraft.java:1802-1807`
- Versions: as stated.
- Unsettled: the two exceptions were read, not run. Settled by holding the sneak key through a dismount and a respawn and logging both sides.
- Asked by: batch-008 L6; Cited by: none yet

### PF-171 What is in the hit result sent to the server, and what does the server check?
- Fact:
  - Contents: block position, face, hit location as three 32-bit floats relative to the block position, and the "inside" flag. From 1.21.4 also the world-border flag. The packet adds the hand and the sequence number. The server rebuilds the location as doubles.
  - Checks: the block is in reach, and the location is less than 1.0000001 from the block's centre on each axis. So the location may lie up to half a block outside the block's own cube.
  - Reach: in vanilla 1.20.1, distance from the eye to the block's centre at most 6, and from the player's position below 8. Forge 1.20.1 uses its block reach plus 1.5. From 1.21.1, distance from the eye to the block's cube below the player's block interaction range plus 1.
  - The server does not check the face, compute a ray, or look at the block's shape or at blocks in between. It passes the client's hit result to the events, the block and the item as it is. Nothing in the packet says which shape was hit, so the server cannot tell from it whether the outline was hit. It could only compare with a ray of its own.
- Checked: 1.20.1 vanilla `MC/network/FriendlyByteBuf.java:989-1013`, `MC/server/network/ServerGamePacketListenerImpl.java:1050-1092`; 1.20.1 Forge `FP/server/network/ServerGamePacketListenerImpl.java:1061-1090`; 1.21.1 `MC/world/entity/player/Player.java:2205-2208`; 26.3 `MC/world/phys/BlockHitResult.java` (`STREAM_CODEC`)
- Versions: read in 1.20.1, 1.21.1, 1.21.4, 1.21.8, 1.21.11, 26.1 and 26.3; differences as stated.
- Asked by: batch-008 L7; Cited by: none yet

### PF-172 How does the client pick the target block, and what if the nearer outline has a hole?
- Fact:
  - The client follows a ray from the eye through the blocks in order and tests each block's outline shape (`getShape`). The first block whose shape the ray hits is the target. An empty shape, or a ray that passes between the shape's boxes, gives no hit and the search goes on to the next block. So the block seen through a hole is the one clicked.
  - If the ray starts inside the shape, the hit is at the start, with the "inside" flag set.
  - A block's shape is tested only when the ray enters that block's own position. A part of a shape that reaches into a neighbouring position is missed if the ray never enters the block's own position, or hits another block first.
  - `getInteractionShape` can change the face of a hit, not the block or the location, and only when the outline was hit too.
  - An entity is the target if it is nearer than the block hit. Entities behind the hit block are not found.
  - An entity that is nearer but out of entity reach makes the result "no target". The block behind it is not used instead.
- Checked: 1.20.1 vanilla `MC/client/renderer/GameRenderer.java:853-903`, `MC/world/level/BlockGetter.java:75-180`, `MC/world/phys/shapes/VoxelShape.java:136-155`, `MC/world/phys/AABB.java:386-403`, `MC/world/entity/Entity.java` (`pick`)
- Versions: the ray and shape tests are the same in all versions (later differences are names and how a face direction is rounded). What differs is reach:

| Versions | Reach |
| --- | --- |
| 1.20.1 | block 4.5, creative 5; entity 3, creative 6. Forge uses its own block-reach and entity-reach attributes |
| 1.21.1 and later | attributes for block and entity interaction range; block and entity hits are each tested against their own range |
| 1.21.11 and later | also: a held item with the `ATTACK_RANGE` component is tested first with its own range (`LocalPlayer.raycastHitResult`) |

- Asked by: batch-008 L7; Cited by: none yet

### PF-173 Client: what happens to a held key mapping when a screen opens, the window loses focus, or two mappings share a key?
- Fact, screens:
  - Opening a screen calls `KeyMapping.releaseAll()`: every mapping is up and has no waiting clicks. While a screen is open, key presses do not reach mappings.
  - Closing it polls the keyboard (not on macOS): a keyboard-bound mapping whose key is still held is down again, without a new click. A mapping bound to a mouse button stays up until pressed again.
- Fact, focus: the game only marks the window as inactive. With "pause on lost focus" on, the pause screen opens after 500 ms, which releases everything. The game has no other release on focus loss.
- Fact, two mappings on one key:

| Loader and version | Which mapping gets the key |
| --- | --- |
| Vanilla, Fabric 1.20.1 to 1.21.8 | one only, the last one put in the map |
| Vanilla, Fabric 1.21.11 and later | all |
| Forge, NeoForge, all versions | all whose conflict context is active; but if one with an active modifier (Shift, Ctrl, Alt) matches, only such ones |

  - On Fabric up to 1.21.8 the poll after closing a screen covers every mapping. So the mapping that normally gets nothing can become down, and then stays down until the next `releaseAll` or poll.
  - On Forge and NeoForge `isDown()` is also false while the mapping's context or modifier is not active. NeoForge passes a release on to the mappings without a modifier as well. Forge does not, so a mapping can miss its release if a modifier combination on the same key matches at that moment.
- Checked: 1.20.1 vanilla `MC/client/KeyMapping.java:43-130`, `MC/client/Minecraft.java:1005-1012, 2653`, `MC/client/KeyboardHandler.java:402`, `MC/client/renderer/GameRenderer.java:1069-1078`; 1.20.1 Forge `F/client/settings/KeyMappingLookup.java`, `FP/client/KeyMapping.java`; 1.21.1 NeoForge `N/client/settings/KeyMappingLookup.java`, `NP/client/KeyMapping.java:59-65`
- Versions: screens and focus same in all versions apart from where the code is. From 1.21.11 toggled mappings are restored when a screen closes.
- Unsettled: whether the window library sends key releases when focus is lost. That is native code (GLFW up to 26.2, SDL in 26.3). Settled by holding a key, switching window with "pause on lost focus" off, and logging `isDown()`.
- Asked by: batch-008 L8; Cited by: none yet

### PF-174 What tells a client mod that it joined or left a server?
- Fact:

| Moment | Fabric `ClientPlayConnectionEvents` | Forge, NeoForge `ClientPlayerNetworkEvent` |
| --- | --- | --- |
| Joined; the player exists | `JOIN`, at the end of `handleLogin`; payloads can be sent | `LoggingIn`, in `handleLogin` |
| Left | `DISCONNECT` (thread: PF-113) | `LoggingOut`, when the client drops the connection; also fired, with no player, when a world or server is being opened |
| Respawn or dimension change, same connection | none in that class | `Clone` |

  - After a death the server has a new `ServerPlayer` object on the same connection.
  - From 1.21.1 a server can send a joined client back to the configuration phase. The client then drops its level and later handles a login again: `JOIN` and `LoggingIn` fire again, without `DISCONNECT` or `LoggingOut` before.
- Checked: 1.20.1 Forge `FP/client/multiplayer/ClientPacketListener.java:456, 1174`, `FP/client/Minecraft.java:2191`; 1.21.1 NeoForge `NP/client/Minecraft.java:2208`; 26.3 NeoForge `NP/client/multiplayer/ClientPacketListener.java:550, 1342`, `NP/client/Minecraft.java:2221`; 1.21.11 vanilla `MC/client/multiplayer/ClientPacketListener.java:940-972`; Fabric module `fabric-networking-api-v1`
- Versions: all these events exist in every version of their loader.
- Unsettled: the return to the configuration phase was read, not run.
- Asked by: batch-008 L8; Cited by: none yet

### PF-175 Where do game mode, cooldown and an item in use stop a right click on a block?
- Fact:

| State | Client | Server |
| --- | --- | --- |
| Spectator | block click: SUCCESS (from 1.21.4 CONSUME), packet sent, no block or item use. Item click: PASS, nothing sent | opens the block's menu if it has one, else PASS. Item click: PASS |
| Adventure | block's use not stopped. `ItemStack.useOn` gives PASS unless the item may be placed on the clicked block, so the item click follows | same test, for that packet |
| Item cooldown | block's use not stopped. `useOn` not called, result PASS; the item click is sent and gives PASS | same test, for that packet |
| Item in use (eating, drawing a bow) | no click starts; waiting clicks are discarded (PF-161) | no check in the block-click handler |

  - Loader hooks come before these: `RightClickBlock` before the spectator check on both sides, `UseBlockCallback` as in PF-165. On Forge and NeoForge, `RightClickBlock` use-item set to allow calls `useOn` even on cooldown.
  - On Forge and NeoForge `onItemUseFirst` has the same adventure check and runs before the cooldown check.
  - Eating and drawing a bow start in `Item.use`, which only the item click calls. With a block as target that happens only after the block click gave PASS on the client.
  - A use started in one hand stops the repeat for both hands until it ends.
- Checked: 1.20.1 vanilla `MC/client/multiplayer/MultiPlayerGameMode.java:324-389`, `MC/server/level/ServerPlayerGameMode.java:266-356`, `MC/world/item/ItemStack.java:241-258`, `MC/client/Minecraft.java:1942-1972`; 1.20.1 Forge `F/common/extensions/IForgeItemStack.java:85-101`; 1.21.1 NeoForge `NP/world/item/ItemStack.java:365-383`, `N/common/CommonHooks.java:594-604`
- Versions: same in all versions except as stated. Cooldown is per item up to 1.21.1, and from 1.21.4 per cooldown group, by default the item. In 26.3 a spectator's click on a portal block also teleports.
- Asked by: batch-008 L9; Cited by: none yet

### PF-176 Forge 1.21.11: can a payload handler put its work in the same queue as the click packets?
- Fact: yes, with public calls only, from a handler registered with `consumerNetworkThread`:
  - `server.packetProcessor().scheduleIfPossible(listener, packet)`. `MinecraftServer.packetProcessor()` is public, and so is `<T extends PacketListener> void PacketProcessor.scheduleIfPossible(T listener, Packet<T> packet)`. The sender comes from `Context.getSender()`, the server from `sender.level().getServer()`, the listener is the public field `sender.connection`.
  - The queue takes a `Packet`, not a `Runnable`. `Packet` is a public interface with two methods to write, `type()` and `handle(T)`. A mod's own object that does its work in `handle` is accepted; nothing checks that the type is registered or that it came over the network. Neither Minecraft nor Forge has a ready-made method that takes a `Runnable`.
  - The queue is first in, first out, and click packets enter it from the same network thread. So work queued while the payload is handled runs before a click that arrived after it.
- Fact, `PacketUtils.ensureRunningOnSameThread(packet, listener, processor)` (public static): on another thread it calls `scheduleIfPossible` and then throws `RunningOnDifferentThreadException`, which `Connection.channelRead0` catches. `scheduleIfPossible` does not throw that.
- Fact, when the work runs: only if `listener.shouldHandleMessage(packet)` is true, that is, still connected and not switching to the configuration phase. Otherwise it is dropped with a debug log line.
- Fact, errors:
  - An exception thrown by the work goes to `listener.onPacketError`. On the server that logs it, records `packet.type()`, and goes on; the player stays connected. An out-of-memory error wrapped in a `ReportedException` is thrown on.
  - After the server has closed the queue, `scheduleIfPossible` throws `RejectedExecutionException`. `Connection.channelRead0` answers that by disconnecting the player.
- Checked: 1.21.11 vanilla `MC/network/PacketProcessor.java`, `MC/network/protocol/PacketUtils.java`, `MC/network/protocol/Packet.java`, `MC/network/PacketListener.java`, `MC/network/protocol/game/ServerPacketListener.java` (Forge patches none of them); 1.21.11 Forge `FP/server/MinecraftServer.java:1074-1082, 2245, 2301`, `FP/server/network/ServerCommonPacketListenerImpl.java:75-78`, `FP/server/network/ServerGamePacketListenerImpl.java:379-388`, `FP/network/Connection.java` (`channelRead0`), `F/network/SimpleChannel.java:262-264`, `F/event/network/CustomPayloadEvent.java:84-95`
- Versions: Forge 1.21.11 only. Earlier Forge versions have no such difference (PF-169).
- Unsettled: read, not run. Settled by queueing a test packet object and logging it against a click.
- Asked by: batch-009 M1; Cited by: none yet

### PF-177 `Minecraft.startUseItem`: is there one injection point before the target is looked at, valid in all versions?
- Fact:
  - The method is `private void startUseItem()`, descriptor `()V`, with no overload, in all ten versions.
  - For each hand, the first call in the loop is `LocalPlayer.getItemInHand(hand)`. It is the only call of that method in `startUseItem`, and its target is the same in all ten: `Lnet/minecraft/client/player/LocalPlayer;getItemInHand(Lnet/minecraft/world/InteractionHand;)Lnet/minecraft/world/item/ItemStack;`. The compiled instructions from the loop test to that call are the same in all ten.
  - So "before the call of that method in `startUseItem`" describes one point in all ten versions, reached once per hand. It comes before the disabled-item check and before the switch on the hit target. NeoForge up to 26.2 and Forge post `InteractionKeyMappingTriggered` there; NeoForge 26.3 after the disabled-item check.
  - At that point the hand is in local variable 4, the only local variable of type `InteractionHand`. Its name is `hand` from 26.1; earlier names come from the mappings.
  - Already done at that point: the check that no block is being broken, `rightClickDelay = 4`, the `isHandsBusy` check, and a log line if the hit target is null. `hitResult` has been compared with null but not used.
  - Returning from the method there skips this hand and the other one, and sends nothing.
- Checked: source of all ten, for example 1.20.1 `MC/client/Minecraft.java:1657-1728`, 26.3 `:1693-1758`; compiled `Minecraft.class` of all ten (Fabric checkout jars, Mojang names, `javap`)
- Versions: as stated. Class files in a running Fabric game have intermediary names up to 1.21.11; Loom translates the target when the mod is built.
- Unsettled: no mixin was built or run.
- Asked by: batch-009 M2; Cited by: none yet

### PF-178 What does a direct caller of `MultiPlayerGameMode.useItemOn` skip that `startUseItem` does?
- Fact:
  - `public InteractionResult useItemOn(LocalPlayer, InteractionHand, BlockHitResult)` has the same signature in all ten versions.
  - It does by itself: send a changed held slot, check the world border, call the loader's events (PF-163, PF-164), predict, and send the packet (PF-161).
  - `startUseItem` does these things around the call:

| Step in `startUseItem` | If a direct caller leaves it out |
| --- | --- |
| no block being broken; `isHandsBusy` false | the click is sent anyway. The server's click handler does not test either |
| `rightClickDelay = 4` | the held use key is not delayed by this click |
| held item enabled | the client predicts and sends; the server then only acknowledges (PF-166) |
| target is a block: cast of `hitResult` | the caller supplies the hit result |
| result handling: stop after a consuming result or FAIL, else item click, then other hand | nothing else runs unless the caller does it |
| swing and the item-used animation | no arm movement, except where the server swings (PF-162). 1.20.1 and 1.21.1: the server's swing for `SUCCESS` is sent to the player too |

  - The check that no item is in use is in `handleKeybinds`, before `startUseItem` (PF-161).
  - Nothing else stands between the cast and the call but reading the stack's count, for the animation.
  - A caller at the point in PF-177 has passed the first two rows but not the held-item check.
- Checked: as PF-177; `MC/client/multiplayer/MultiPlayerGameMode.java` `useItemOn` in all ten (lines 304 to 337)
- Versions: same in all ten. In 26.3 the swing animation is read from the stack before the call.
- Asked by: batch-009 M2; Cited by: none yet
