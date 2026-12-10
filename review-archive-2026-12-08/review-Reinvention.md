# Review: Reinvention

## Summary
The mod mostly uses vanilla and the loaders the expected way. Edits go through vanilla's own gates (`mayInteract`, `mayUseItemAt`, `blockActionRestricted`, `canBeReplaced`, `isUnobstructed`). Forge and NeoForge fire their native place and break events under snapshot capture, and Fabric fires its break callbacks and queries Common Protection API. Edits emit the vanilla `BLOCK_PLACE`, `BLOCK_CHANGE` and `BLOCK_DESTROY` game events and the `PLACED_BLOCK` criterion. Automation uses the native item-handler, capability and Transfer API (`SnapshotParticipant`) surfaces, and publication is batched through scheduled block ticks and `updateNeighbourForOutputSignal`. What evolution left behind is a few hand-built copies of vanilla facilities: the unexplained tail of `destroyBlock`, the Bar drop spawner, the Creative-consumption check and a restated comparator constant. All are low-risk cleanups. The Fabric fake player is covered by Loader-divergence finding 1, and the config-migration Mixins' missing rationale by Javadocs finding 1.

## Findings

### 1. Removing an emptied stack hand-assembles part of `Level.destroyBlock`, with no explanation
- **Severity:** Low
- **Confidence:** Likely
- **Where:** common/src/main/java/com/github/crittscott/somestacks/server/WorldEdits.java:235-239
- **In plain English:** When a stack block empties and disappears, the mod deletes the block with a bare "remove" call and then sends the vibration signal by hand, instead of using the game's normal "break this block" call. As a result, the block vanishes without the usual break puff and sound, and nothing in the code says whether that is intended.
- **Consequence:** Vanilla's destroy routine already does the removal plus the `BLOCK_DESTROY` game event with the actor, and adds the break particles and sound. The mod has a second copy of half of it. A maintainer reading `removeBlock` followed by a manual `gameEvent` cannot tell whether leaving out the break effects is deliberate or an accident, so they may "fix" it in one place and not the other. Players never see break effects when a stack empties, whether a player or automation emptied it.
- **Action:** Keep the current calls: the owner has decided that an emptied stack vanishes suddenly, without break effects. Add a comment at line 235 saying that `level.destroyBlock(pos, false, actor)` would also play the break particles and sound (level event 2001), which an emptied stack must not show, so the removal and the `BLOCK_DESTROY` game event are made separately on purpose.
- **Action in plain English:** Emptied stacks keep disappearing silently, as now. The code gets a note explaining why it doesn't use the game's normal "break this block" call, so nobody "fixes" it into one that plays break effects.
- **Technical detail:** `removeChecked` already does the permission work `destroyBlock` does not (protection, `blockActionRestricted`, the loader veto). Only the final mutation duplicates vanilla. Contents still drop through `StackBlock.onRemove` either way, because `dropResources` is not called with `drop = false` and the block has no loot table. That `destroyBlock(pos, false, entity)` emits `BLOCK_DESTROY` with `Context.of(entity, state)` and level event 2001 is recalled; the comment can name the break effects without depending on the exact event id.
- **Verdict:** Confirmed.
- **Fix:** Comment at `WorldEdits.removeChecked` explains why `destroyBlock` is not used (it would play break particles and sound).

### 2. Bar drops spawn item entities by hand while the other stacks use vanilla's container drop
- **Severity:** Low
- **Confidence:** Certain
- **Where:** common/src/main/java/com/github/crittscott/somestacks/block/BarStackBE.java:85-100; compare common/src/main/java/com/github/crittscott/somestacks/util/ItemOps.java:67-74
- **In plain English:** When a Storage or Singles stack is broken, its items pop out the vanilla way, scattered like a broken chest. When a Bar stack is broken, the mod builds the dropped items itself and places them motionless at the exact center of the block.
- **Consequence:** Players see two different drop behaviors from the mod's three stack blocks. Maintainers have two drop routines to keep in step: one built on `Containers.dropItemStack`, and one that sets position, pickup delay and spawning by hand. A change to drop handling (for example, a future need to respect a game rule) has to be found and made twice.
- **Action:** Keep `DropBatch`'s grouping and `StackKey.consolidate`, but spawn each consolidated piece with `Containers.dropItemStack(level, pos.getX(), pos.getY(), pos.getZ(), piece.toStack())`, the same call `ItemOps.dropAllItems` uses. Delete the hand-built `ItemEntity`/`setDefaultPickUpDelay`/`addFreshEntity` code. If the motionless centered placement is wanted, say why in a comment on `spawn` instead.
- **Action in plain English:** Broken Bar stacks would scatter their bars the same way broken Storage and Singles stacks and chests do. There would be one way the mod drops items instead of two.
- **Technical detail:** `DropBatch.spawn` constructs `new ItemEntity(level, x + 0.5, y + 0.5, z + 0.5, stack)` with the default zero velocity, calls `setDefaultPickUpDelay()`, then `addFreshEntity`. `ItemOps.dropAllItems` (Storage and Singles via `StackBlockEntity.dropContentsOnRemoval`) calls `Containers.dropItemStack`, which applies vanilla's random offset and velocity. Nothing in `BarStackBE` explains the difference. That vanilla's helper may also split a stack into random-sized portions is recalled. It does not affect correctness, only how many entities a consolidated piece becomes.
- **Verdict:** Confirmed; owner chose scattering.
- **Fix:** `BarStackBE.DropBatch.spawn` drops each consolidated piece with `Containers.dropItemStack`; `BarColumnChecks` now sums dropped counts per originating block. CHANGELOG notes the visible change. In-game: Bar drops spill in several stacks across each block.

### 3. "Don't use up items in Creative" is hand-rolled and decided twice
- **Severity:** Low
- **Confidence:** Certain
- **Where:** common/src/main/java/com/github/crittscott/somestacks/server/StackInteractions.java:150-152, 160, 407-409, 442, 464-468
- **In plain English:** In Creative mode, depositing an item should not take it out of your hand. The mod decides this separately in two places by checking a raw ability flag and juggling a copy of the held item, rather than asking the game the one question it has for this.
- **Consequence:** The creative-supply rule lives in two methods (`deposit` and `placeAndDeposit`) plus a helper that each must agree with. A future change, such as a ported version where vanilla's rule differs from the raw flag, has to be repeated in each place. Missing one would make Creative deposits use up items on one path only.
- **Action:** Decide once: read `player.hasInfiniteMaterials()` (vanilla's predicate for "this player's items are not consumed") instead of `player.getAbilities().instabuild`. Put the copy-or-use-the-real-stack choice and `returnToHand` into one small private helper that both `deposit` and `placeAndDeposit` call.
- **Action in plain English:** Creative players would see no change. The rule "Creative players keep their items" would be written once, in the game's own terms, so it cannot drift between placing a new stack and adding to an existing one.
- **Technical detail:** Both methods do `boolean creative = player.getAbilities().instabuild; ItemStack handStack = creative ? held.copy() : held;`. They then pass `handStack` to code that shrinks it and call `returnToHand(player, creative, handStack)`. In the survival case that call re-sets the same object that is already in the hand. That `Player.hasInfiniteMaterials()` exists on 1.21.1 and returns `abilities.instabuild` is recalled. The compiler confirms the first part, and if it is absent, keep the flag but still make the decision in one place.
- **Verdict:** Confirmed.
- **Fix:** `StackInteractions.depositFromHeld` decides once, with `player.hasInfiniteMaterials()`, whether to deposit from a copy; `returnToHand` is gone. In-game: Creative deposit and placement leave the hand full.

### 4. The comparator maximum is a literal 15 rather than vanilla's constant
- **Severity:** Low
- **Confidence:** Likely
- **Where:** common/src/main/java/com/github/crittscott/somestacks/block/StackRun.java:529-539
- **In plain English:** The strongest redstone signal a comparator can read is a fixed game value. The mod writes its own copy of that number instead of using the game's.
- **Consequence:** This is minor. It breaks the project rule to derive shared values from vanilla's constant, and it is the only place in the mod that restates a redstone limit. Light levels in the same codebase already use `LightEngine.MAX_LEVEL`.
- **Action:** Delete `MAX_COMPARATOR_SIGNAL` and use `Redstone.SIGNAL_MAX` (`net.minecraft.world.level.redstone.Redstone`) in `comparatorSignal()`.
- **Action in plain English:** No visible change. The mod would use the game's own definition of "full redstone signal".
- **Technical detail:** `private static final int MAX_COMPARATOR_SIGNAL = 15;` feeds `Mth.floor(fill * (MAX_COMPARATOR_SIGNAL - 1)) + 1`. That the `Redstone.SIGNAL_MAX` field exists on 1.21.1 is recalled. Compilation confirms it.
- **Verdict:** Confirmed.
- **Fix:** `MAX_COMPARATOR_SIGNAL` deleted; `comparatorSignal()` uses `Redstone.SIGNAL_MAX`. The expected duplicate in Magic-numbers does not exist in this review set.

## Drift from the expected way
There is not much drift, and it is concentrated in leftovers rather than in core design. The edit pipeline, protection events, game events, advancement criterion, automation views and batching all use the vanilla or loader facility. The departures are copies of a facility the platform already provides: the tail of `destroyBlock`, kept on purpose but unexplained (1), the Bar drop spawner (2), and the Creative-consumption check (3), plus a restated vanilla constant (4). No path was found where the mod edits the world for a player without passing the vanilla gates and the loader's native place or break events.
