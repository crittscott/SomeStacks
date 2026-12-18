# ADR-2: Pile contents, operations and publishing

## 1. The question

Lost items, duplicated items and wrong displays come mostly from two causes (failure analysis, causes 1 and 2): contents changed by many separate pieces of code, and each piece having to remember every rule and every follow-up action.

This decision says:
- where a pile's contents are held, and what a slot number means;
- how contents are changed, and how a change is tried without being made;
- how that fits each loader's way of moving items;
- when blocks are placed and removed, and when comparators, light, clients and neighbors are told.

It must satisfy AR-1 to AR-5, AR-11, AR-13, AR-14, AR-17 and QA-5. Who may make a change (protection) is ADR-3. Clicks are ADR-4. The saved format is ADR-6.

## 2. Decision in brief

1. **Each block holds its own contents, as a value that is never modified.** To change a block's contents, the mod makes a new value and replaces the old one.
2. **A pile holds no contents of its own.** It is the ordered list of its blocks, and it reads and numbers their slots.
3. **Every change is made through a `Change`.** It works out the new contents without touching the blocks. Then it is either committed, which replaces the values, or discarded, which does nothing. A simulation is a change that is discarded.
4. **Every operation runs inside a change and applies every rule.** Players, hoppers, pipes, commands and the rest only call operations.
5. **The world is edited and informed at one time, in one place: the publish step.** It runs at the end of each level's tick, and also directly before and after a player's gesture. (A level is one dimension, such as the overworld.) It places and removes blocks, and updates light, clients and comparators.

**Example: a hopper puts an iron ingot into a full one-block Storage pile.**
1. The loader asks the pile to insert the ingot at slot 27, the first slot of the block the pile could add.
2. The insert operation opens a change and checks every rule: the item is allowed, the pile may grow, the space above is free, and the automation identity may build there.
3. If the hopper is only asking, the change is discarded. Nothing anywhere has been modified.
4. If the hopper means it, the change is committed. The pile now holds the ingot, in a block that is *pending*: it belongs to the pile but isn't in the world yet.
5. At the end of the tick, the publish step places that block, settles the pile, and updates light, clients and comparators once.

### Glossary

The architecture document's vocabulary list takes these over (VO-6). PRD words keep their PRD meaning.

- **Contents** — everything one stack block holds: the item in each slot, each Singles item's rotation, and whether the block is permanent. Never modified once made.
- **Change** — one operation's proposed new contents for one pile, not yet real. It ends committed or discarded.
- **Commit** — make a change real.
- **Discard** — drop a change. Everything is as it was.
- **Operation** — one of the PRD's actions on a pile, such as deposit, extract or rotate (VO-2).
- **Actor** — who an operation is done for: a player, the automation identity, an operator's command, or returning set-aside items (ADR-3 §5).
- **Pending block** — a block a committed change has added to a pile and the publish step has not yet placed in the world.
- **Gesture** — a player's click that the mod handles (PRD CT-7).
- **Headroom** — the slots of the next block a pile could add, offered to automation (PRD §2).
- **Publish step** — the one place that edits the world for the mod and tells the game what changed.
- **Removal callback** — the code Minecraft runs in a block when that block goes away.
- **Root transaction** — the outermost of several transactions inside one another. Only when it closes is the result final.
- **Transaction** — on Fabric, and on NeoForge from 1.21.11, the loader's own way to group several item movements so that all of them happen or none do.

## 3. Evidence

From the survey:

| Fact | What it requires |
| --- | --- |
| Forge's hoppers ask first and then ignore the real answer. NeoForge's do too, up to 1.21.1 when inserting and up to 1.21.8 when extracting. If the two differ, an item is destroyed or created (PF-11, PF-12). | The trial and the real action must be the same code. |
| Fabric has no simulate call. A caller does the real thing and cancels it (PF-5). A cancelled transaction restores nothing by itself; the mod must (PF-1). | Undoing must be simple and complete. |
| On Fabric, the last callback of a transaction still runs *inside* it, and anything that opens another transaction there throws (PF-2, PF-3). NeoForge's runs after it (PF-7, PF-8). | On Fabric, blocks can't be placed or neighbors told when the change is committed. It must wait. |
| Forge and NeoForge tell every neighboring block, of any mod, when a comparator value changes (PF-21). | Telling neighbors can run any mod's code, including code that uses the pile again. |
| `setChanged()` always tells the neighbors; `Level.blockEntityChanged` is a separate method in every version that only marks the chunk (PF-131). | The chunk can be marked for saving without telling anyone. |
| `setBlock` runs the block's callbacks even when only a property changes: removal and placement up to 1.21.4, placement only from 1.21.8 (PF-23, PF-24). | Those callbacks must ignore a change that leaves the same block. |
| Changed blocks are sent to clients once per tick, before entities and block entities run (PF-29, PF-133). | Publishing once per tick costs no updates. |
| Nothing saves a level's chunks between its block-entity ticks and the end of its tick. Autosave comes before the end of the *server* tick (PF-136). | Publish at the end of the level's tick, not the server's. |
| Forge's and NeoForge's item-handler menus modify the stack a handler returns, although its contract forbids it (PF-138). | Never hand out the pile's own stacks. |
| Fabric and vanilla fix emitted light per block state, and light is worked out on another thread (PF-67, PF-109). | Light from contents must be a block-state property. |

A pile is vertical, so all its blocks are in one chunk column. They are loaded, saved and unloaded together.

## 4. Where contents are held

### The decision

Each block holds its contents, and the pile is a list of blocks. Vanilla already saves, copies, loads and sends each block's data, so structures, `/clone` and chunk saving work on single blocks without help. There is one copy of the contents, so no copy can be out of date. Finding the pile from a block costs a short search, done once and remembered.

- **Do not hold a pile's contents in one object in its bottom block.** Breaking the bottom block, copying the top half of a pile, or joining two piles would then move contents between blocks, and each move is a chance to lose or duplicate them. Every change would also resend the whole pile to clients.
- **Do not keep contents in a file of the world, with blocks holding only a reference.** Copying a block would copy the reference, so two stacks would share one set of items, and after a crash the chunk and the file could disagree (QA-5).

- `StackBlockEntity`, one class for all three types (AR-5), holds one `Contents` value.
- **A `Contents` value is never modified.** Replacing it is the only way a block's contents change. This has four effects:
  - going back to earlier contents means keeping the earlier value;
  - whether a block changed is a comparison of two references;
  - another thread may read the value it was given without a copy (AR-11);
  - a failure halfway through an operation leaves the old contents in place.
- **Minecraft's `ItemStack` objects can be modified by whoever holds one.** So `Contents` copies every stack it takes in, and gives out only copies. A caller that modifies what it was given changes nothing in the pile (AR-15).
- **`Pile` is the ordered list of blocks, bottom to top, then any pending blocks.** Each block entity remembers the pile it is in. The pile is found by looking up and down from a block when it is first needed.
- **When a pile is found again.** Every route into or out of a server level calls the block entity's `setLevel` and `clearRemoved`, or `setRemoved` (PF-128 to PF-130). Those methods look up nothing. They also run while a chunk is being loaded or unloaded, and a lookup then would make the server wait forever, or load the chunk again (PF-143, PF-144).
  - *Leaving:* the block entity marks the pile it belongs to as out of date. Each block checks that mark before using its pile.
  - *Entering:* the block entity adds its position to a list that the level holds. The next use of any pile in that level deals with that list first.
  - *Finding:* every lookup of a stack block goes through `getChunkNow`, which never loads a chunk or waits for one (PF-145, PF-146). If it finds no chunk, the position stays on the list. The end-of-tick step deals with the list even if nothing used a pile, and a block that leaves takes its own position off it.
  - Finding a pile again loses nothing, because the pile holds no contents.

### Temporary state, and which object holds it

| State | Held by | Saved? | When it ends |
| --- | --- | --- | --- |
| open change | the pile | no | committed or discarded |
| "can grow now", as last worked out | the pile | no | the pile changes, or the tick ends |
| a gesture has settled this pile since the last end-of-tick step | the pile | no | the end-of-tick step |
| pending blocks: contents, rotation and actor | the block entity that was the top block when they were added | yes | placed, or that block is removed |
| "not yet published", and for Bar "has lost its support" | each block entity | yes | the publish step |
| contents last sent to clients | each block entity | no | with the block entity; on loading, set to the loaded contents |
| "a look was written while not yet published" (ADR-5 §5) | each block entity | no | the publish step |
| comparator value last told | each block entity | no | with the block entity; set when the pile is first found after loading, before any change |
| positions that have entered | the level | no | dealt with, or the block leaves again |
| positions to publish, each with the actor of the last change | the level | no | the publish step |
| contents waiting to drop, with their dimension and position | the server's set-aside list (ADR-6 §7) | in its own file | dropped, once their chunk is loaded |
| unread entries | each block entity | yes | the set-aside file with them has been written (ADR-6 §7) |
| rotation from an old form, and "came from an old form" | each block entity | in the old form itself | ADR-6 §5, step 2 |
| the policy in use, and whether its file could be read (ADR-8 §7) | the server | in the settings files | the server has stopped |
| a block's drawing (ADR-7 §5) | the client's copy of the block | no | the copy is removed, or a rebuild replaces it |
| flat art, failure marks, tried stacks (ADR-7 §5) | the client | no | the next resource reload, or leaving the world |
| profiles, Bar sprites and tints (ADR-7 §5) | the client | profiles in `measured_cache.json` | the next resource reload |
| the rebuild queue (ADR-7 §4.4) | the client session | no | leaving the world |
| the set-aside list; moves waiting for the next write | the server | its own file; no | the server has stopped; the next write |
| "being added": the block gives and accepts nothing, and a search for a pile stops at it | the new block entity | no | the commit that fills it, or taking it back (ADR-3 §8) |
| "automation was refused here", with an end time | `Protection`, for each level | no | the time passes, or `/ss reload` (ADR-3 §7) |
| what the client last reported (`ClickState`), and the time of the player's last rotation sound | `gesture`, for each connection | no | the connection ends (ADR-4 §7, §8) |
| the collision and outline shape last worked out | each block entity, server and client copy | no | its contents or its block state change |

The block entity's `Contents` field and its kept shape are each one `volatile` reference, replaced whole, so another thread reads a complete value (ADR-9 §11.4).

Which object holds the state of the server, each level, each connection, the client session and the player's game: ADR-9 §6.

- **A commit marks its blocks "not yet published", and the publish step clears the mark.** If a chunk unloads or the server stops in between, the marked blocks are published after they load again. Nothing is forgotten.
- **Pending blocks are collected from every block of a pile,** not only from its top block, since the top can change. When one has been added, the others move to it in the commit that fills it. One that is no longer directly above its pile is treated as one whose space is taken (§7).

**While a change is open, its pile stays as it is.** Blocks that enter or leave are dealt with when the change has closed. A change is always closed when the call that opened it ends, even if that call fails with an error. A stack block placed beside the pile in that time is a pile of its own until then.

### Slot numbers (AR-17)

- Slot *n* is slot *n mod s* of block *n ÷ s*, counting blocks from the bottom, where *s* is the type's slots per block (27 or 64).
- Pending blocks are numbered like the rest. After them come the headroom slots, if the pile can grow now (PRD AU-3).
- Placing a pending block therefore moves no numbers. Numbers move only when a Storage pile settles and when a block is added to or removed from the pile in any other way, as AR-17 allows.

## 5. How contents change

A change works out new contents, and a commit replaces the old. Discarding needs no code, so it can't be wrong. Its cost is a new array of 27 or 64 references for each block changed.

- **Do not modify the contents and restore a saved copy to undo**, although that is the usual way on both transaction loaders. Between the two moments the real contents are wrong, and anything that reads them then, or an error that skips the restore, uses wrong contents.
- **Do not record each step and reverse the steps to undo.** Each operation would need a correct reverse, and settling and toppling have no simple one.

### The change

**A `Change` belongs to one pile.** When piles join, the result is one pile, so no operation needs two changes. A change holds, for the whole pile:
- each block's new contents, including pending blocks;
- each block's rotation, since turning a block decides which columns and supports line up;
- items to drop;
- sounds, statistics and triggers to produce;
- the actor, and which blocks this change added or emptied.

A saved point in a change covers all of these.

**Committing** replaces each changed block's `Contents`, marks those blocks "not yet published", marks the chunk for saving (PF-131), and puts the pile on the level's list to publish. None of this runs other mods' code, and none can be refused. Every check comes before the commit.

**One open change per pile.** Code that runs in the middle of a change, such as a claim mod's event listener, may use the same pile again. That inner call moves nothing. Calls within one loader transaction share the pile's change, as the loader requires.

### The operations

| Operation | Called by | Choices the caller makes |
| --- | --- | --- |
| deposit | gestures, automation, return of set-aside items (CF-13) | one named slot, or wherever there is room (DP-5, AU-5) |
| extract | gestures, automation | what becomes of the bars above: topple (EX-5) or fill the hole (AU-7) |
| place | gestures, galleries | type, position; for galleries, the sandstone block below (CO-15) |
| rotate, toggle permanence | gestures | |
| clear | commands, through `clearContent` (§8) | |
| remove | the removal callback (§8) | |
| arrange | the publish step | |

- "Grow" is part of deposit, and "overflow" is part of place.
- **Arrange** does what is needed after blocks have appeared, gone or turned: join, split, settle, compact and topple.
- **An operation returns** how much moved and, if not all, the reason (PRD DP-14).
- **The type definition answers** what differs between types: slots, what it admits, what supports a slot, and how Storage settles, Singles compact and Bars topple. These are calculations on `Contents` values. They touch nothing in the world.
- **A change can't be committed** with a gap in a visible column or an unsupported bar (AR-4). Only Storage's settling waits for the publish step.
- **Clear is the one exception.** It may commit a gap or an unsupported bar, because a command caused it. It topples and compacts nothing. If the cleared block stays, the publish step arranges the pile.
- **The actor states which checks apply.** An operator's command is exempt where the PRD says so, such as galleries from protection and maximum height (CO-15). The operations hold no test for who is calling.
- **Checks run from the cheapest to the most expensive.** An insert into a slot that is full or holds another item is refused without working anything out. The slot is read from the pile's open change, if there is one. Protection is asked last.
- **A Bar block is never placed or grown into a gap of one block under a Bar pile,** for players and automation alike. The reason given is "no room" (GR-1, GR-2). A new Bar block there would hold one bar, so nearly every bar in the pile above would lose its support and fall, and a hopper could cause that with nobody nearby. So two Bar piles can't be joined by filling the last gap between them.

**Every gesture begins and ends with the publish step for its pile.**
- At the start, if the pile is on the list to publish. The gesture then always works on a pile that obeys the rules and has nothing pending.
- At the end, so the player sees the result at once. Rotated blocks are turned and toppled bars are dropped directly after the commit.
- So a gesture is refused if a transaction is open, if the publish step is running, if a block is being added, or if any change in the level is open. Normal play never meets this. It can happen when another mod imitates a click in reaction to something else.

**A block that a player's gesture adds** is not a pending block, whether it is a new stack, overflow, or growth caused by a deposit. It is added by ADR-3 §8's routine: the block is placed empty, other mods are asked, and only then is the change worked out and committed. A refusal leaves the world and the hand unchanged (DP-1).

**Asking other mods about a new block** (ADR-3 §8) meets three requirements: no world edit happens while a transaction is open; a trial and the real call get the same answer; no open change is disturbed.

**Galleries** place an empty block, check that it is there, commit its contents, and tell the neighbors. They do this from the end-of-tick hook, after the publish step.

### What the compiler enforces (AR-1)

Java can limit a method to its own package. Everything that changes contents is therefore in one package:

| Package | Classes | May use |
| --- | --- | --- |
| `contents` | `Contents`, slot positions | |
| `actor` | `Actor` | |
| `platform` | `Platform`, `Message`, `SafeFile`, `Texts` (the English texts) (ADR-5 §9, ADR-8 §7, ADR-9 §4.2) | `actor` |
| `stacktype` | the type definition, and one for each of Storage, Singles, Bar | `contents` |
| `policy`, `protection` | ADR-8, ADR-3 | `actor`, `platform` |
| `pile` | `StackBlockEntity`, `Pile`, `Change`, the operations, their result, the publish step, the level's lists, the automation view | all of the above, `saving` and `setaside` |
| `gesture` | ADR-4 | all of the above, except `protection`, `saving` and `setaside` |
| `block` | the block class (ADR-4 §9) | `pile`, `gesture` and what they may use, except `protection` |
| `saving` | `Saving`, `SavedStack`, `SavedItem`, `OldForms` (ADR-6 §9) | `contents`, `actor`, `stacktype`, `platform` |
| `setaside` | `SetAside` (ADR-9 §4) | `saving` and what it may use |
| `network` | `Network`, `ProtocolCheck`, the protocol version, `ClientSide` (ADR-5 §9) | `platform`, `policy`, `gesture` |
| `command` | `StackCommand`, `Help`, `Gallery`, `Samples` (ADR-9 §10) | every package above except `block` and `gesture` |

- Only `pile` can replace a block's `Contents` or write into a change. Making a `Contents` value elsewhere is harmless, since it isn't in any block.
- Loader code can open, commit and discard a change, and can ask for a saved point and return to it. It can't look inside a saved point or make one.
- `pile` will have more than the 8 classes of DS-5. The reason to record: splitting it would make the changing methods public.
- The one other way in is loading saved data, which Minecraft calls on the block entity (AR-4, ADR-6).

## 6. Fitting each loader's item storage

The core gives automation one view of a pile: the number of slots, what is in a slot, its limit, insert and extract. Each loader has one adapter that translates its calls (AR-5, AR-8).

| | Forge (all), NeoForge to 1.21.8 | NeoForge from 1.21.11 | Fabric (all) |
| --- | --- | --- | --- |
| Interface | `IItemHandler` | `ResourceHandler` | `Storage` |
| A call | opens a change, runs the operation, then commits, or discards if simulating | runs the operation in the pile's change | the same |
| An inner transaction is cancelled | does not arise | back to its saved point | back to its saved point |
| The root transaction succeeds | does not arise | commit, in `onRootCommit` | commit, in `onFinalCommit` |

- **Fabric's `onFinalCommit` runs while the transaction still counts as open** (PF-4). Committing there is allowed, since a commit neither edits the world nor tells anyone.
- **On NeoForge, another mod's code can run after the root transaction has succeeded and before our `onRootCommit`,** and can open a new transaction on the same pile (PF-8). So:
  - a new transaction continues from the result of the one that succeeded;
  - a cancelled transaction goes back to its own starting point and no further. The change is dropped only if nothing from an earlier transaction remains in it.
- **Who sees a change during transactions.** Calls through the adapter always see it. Other readers, such as a comparator, see it only if no transaction is open at that moment. Otherwise they see the committed contents, and the publish step corrects what they showed. No item depends on this.
- **An adapter belongs to a block entity** and looks up the pile at each call. An adapter that another mod has kept still works after the pile gains or loses blocks. Once its own block is gone, it reports no slots and moves nothing. No loader prevents such a late call (PF-140 to PF-142).
- **Simulation is exact for a single call** (AR-2). A caller that simulates several calls in a row on `IItemHandler` gets an answer for each alone, because nothing joins them (PF-14). For extraction from Singles and Bar the real total can be less, since items move down after each one. The caller receives exactly what was removed. PRD AU-9 allows this.

**Cost.** A Forge hopper asks about every slot in turn: up to 216 for an 8-block Storage pile, against 27 for a chest.
- A refusal for a full or different slot costs one comparison (§5).
- "Can grow now" is remembered until the pile changes or the tick ends. The insert itself still checks in full, so a remembered answer can't let a wrong insert through.
- Code inside the mod asks "how many" and "is it the same item" without a copy being made. Only callers outside the mod get copies.
- An insert that names no slot is handled as one operation, where the loader offers that.

## 7. The publish step

One step serves every loader, at the end of the tick. The order of events is the same everywhere, and several changes in a tick are published once. Fabric must wait in any case.

- **Do not edit the world as soon as each loader allows** (Forge during the call, NeoForge at `onRootCommit`, Fabric only later). That gives three different orders of events, and code for each.

### When it runs

- **At the end of every level's tick**, for each position on that level's list. All three loaders have a hook there (PF-133), and nothing saves the level's chunks between its block entities' ticks and that hook (PF-136).
- **Directly before and after a gesture**, for that pile (§5). Clicks are handled outside the levels' ticks (PF-134).
- **When the server is stopping**, before the levels are saved (PF-137). After a crash that hook may not run; what was committed is still in the saved data.
- **Never while a loader transaction is open** (AR-3).

A pile nobody touched is not on the list and costs nothing. A position whose chunk is no longer loaded is skipped, without loading it.

**Commits made too late for this tick's step** are published by the end of that level's next tick. This happens when another mod reacts during the step, or acts after it in the same tick. It also means that two mods reacting to each other can't make the step run forever. AR-3 allows this.

### What it does, in order, for each pile

Before step 1, each block that an old form saved turned is turned, under the same checks as every other edit (ADR-6 §5).

Steps 1 to 3 are done for every listed pile of the level, upper piles before lower ones, and then the rest. In a gesture, they are done for the gesture's pile and for every pile of the same type that it or a new block would touch. (A gesture that turns a block has already turned it, directly after its commit, so the rotation in the world is the right one here.)

**First, the blocks:**
1. Find the pile and its pending blocks.
2. In a change that is discarded, arrange the pile as step 4 will, leaving out any pile above. This shows which pending blocks are needed. One that isn't needed isn't added, but its contents stay in its record.
3. Add each needed pending block by ADR-3 §8's routine, bottom first. Before each one, check again that the space can be replaced and that the block may join what is above it (GR-2, height included). Its contents stay in its record. If it can't be added, one commit moves its contents and those of all pending blocks above it to free slots of this pile, and the rest to the "waiting to drop" list, and clears those records.

**Then the contents, in one change:**

4. Find the pile again from the blocks that stand, including any pile above. Arrange it, with the contents of the records as part of it: join or split, set permanence (SB-13), compact or topple, and settle a Storage pile that has changed. The end-of-tick step always settles. Of several gestures between two ticks, only the first does. Items move only among standing blocks. Items that arranging puts out, such as toppled bars, go onto the "waiting to drop" list, kept with the server's set-aside list (ADR-6 §7, §9) in the same commit. That commit also clears each record whose contents were placed. Contents that don't fit stay in their record for the next tick.

**Then the world:**

5. If an added block is no longer part of the pile and is still empty, take it back. Tell the neighbors of the others (PF-147, PF-148).
6. Remove empty blocks from the top down, unless the pile is permanent, sending the loader's event as ADR-3 §9 says. Stop at the first block that isn't empty, so a pile is never split.
7. Drop everything on the "waiting to drop" list whose chunk is loaded, each in an open place ("Where items drop", below).
8. Set the light property of each block whose light changed.
9. Send each block whose look differs from the one last sent (ADR-5 §5). If its type has a shape from contents and its occupied slots differ from those last sent, tell its neighbours with the calls of step 5 (PF-148; ADR-9 §11.4).
10. Tell comparators, if the pile's value is not the one last told. Send the vibration events PR-5 asks for.

- **Other mods' code can run in step 3 and in steps 5 to 10** and can change the same blocks. So before each edit, the step checks that the position still holds the same block entity, and before each removal that it is still empty. If not, it leaves that position alone and puts it on the list for the next tick.
- **The block's callbacks ignore exactly the edit being made:** one position and one expected state. That includes the list of positions that have entered. Any other block removed at that moment is handled as in §8.
- **Each added or removed block is credited to the actor who caused it** (SB-10, DP-2). A block emptied by arranging, as when a Storage pile settles, is credited to the actor of the last change to the pile. After a reload, where the actor is unknown, it is the automation identity.
- The step doesn't call `setChanged()`, which would tell the neighbors every time.
- Arranging keeps the old `Contents` object for a block where nothing changed, so that block isn't sent again.

### Pending blocks

- **Only automation makes pending blocks.**
- **A record is cleared only by the commit that puts its contents into a standing block, a free slot or the "waiting to drop" list.**
- **When the server stops,** pending blocks aren't added. They are saved, and added after the next start.
- A pending block's contents, rotation and actor are stored, and saved, with the block that was the pile's top when it was added. If the chunk is saved or unloaded first, nothing is lost, and the block is placed after the chunk loads again.
- The operation checks growth (height, replaceable space, obstruction, protection) before it commits. The step checks again only what step 3 above names.
- A comparator counts pending blocks as part of the pile.
- **If the block can no longer go there** when the step runs, because the space is taken, because it would now join a pile it may not join (GR-2), or because another mod refuses it (ADR-3 §8), the pending items go into free slots of the pile where the type allows it. The rest drop in an open place (next section). If water has flowed in, the block is placed waterlogged (SB-2).
- **If a player or mob has moved into the space**, the block is placed anyway. This is a small exception to DP-1: the space was free when the item was accepted.
- **A pending block that is no longer needed is not added** (step 2). So a permanent pile that gains a block and loses that block's contents within one tick never shows the block.

### Where items drop

An item dropped inside a solid block isn't lost, but nobody sees it, and it disappears after five minutes. So the publish step looks for an open place first. An open place is one where an item fits without touching any block, and where there is no lava or fire.

It tries these in order and uses the first that is open:
1. the place the item would naturally drop, such as where a toppled bar was, or the space a pending block was to fill;
2. the four spaces beside that place;
3. the space directly above the pile;
4. the four spaces beside each block of the pile, from the top block down.

- Places in chunks that aren't loaded are skipped, without loading them.
- If none is open, the item drops at the first place anyway, and the server log records the item and the position.
- This covers everything on the "waiting to drop" list, including toppled bars. A block that is itself broken drops its contents where it stood, as a chest does (§8).

## 8. When something else removes or changes a stack block

### Removal

Up to 1.21.4 the removal callback is in the block; from 1.21.8 it is in the block entity (PF-23, PF-24). A version shim hides the difference. It calls **remove**, which:
1. takes the block's contents, and any pending contents it holds, out of the block;
2. drops them at once, as a chest does and with the same vanilla helper, which ignores the block-drops rule as SB-1 requires (PF-132);
3. if the block held bars, marks the block above "has lost its support".

The bars above topple in the publish step, when the whole explosion or command has finished. Editing other blocks inside the callback could disturb the code that is removing this one.

**If a change is open on the pile**, the change keeps the removed block's contents. When the change closes, what the block finally held goes onto the "waiting to drop" list, kept with the server's set-aside list (ADR-6 §7, §9), never into the removed block entity. Otherwise an item could be both extracted and dropped, or neither.

| What removed it | The block's contents | Bars above |
| --- | --- | --- |
| player, explosion, lava, wither, dragon, another mod | drop | topple |
| `/setblock`, `/fill`, `/clone` | vanish, as a chest's do | stay, as a pile of their own: a command that asks for no drops causes none |
| those commands in `destroy` mode | drop | topple |
| structure, where its block has saved data | vanish | stay |
| structure, where its block has none | drop, as a chest's do (PF-33, PF-34) | topple |

- The commands differ by version. Up to 1.21.4 they first call `clearContent`, so the block is empty when the callback runs. From 1.21.8 they skip the callback (PF-32, PF-34). One rule covers both: **bars above topple only if the removed block's contents were dropped.** In play, an empty block never has bars above it.
- Clear also empties any pending contents the block holds. If a change is open, clear empties the block in that change, so nothing drops.
- During world generation the block entity has no level (PF-130). Clear then only sets empty contents.
- So `/clone ... move` copies nothing twice, and `/fill` with air over a whole pile drops nothing.

### Every other route

| Route | What the mod does |
| --- | --- |
| removal that skips the callback | `setRemoved` puts the neighbors' positions on the list |
| `clearContent` on a block that stays | the clear operation, which commits empty contents |
| saved data loaded into a block already in the level, or a chunk load of a block that was read from an old form, holds unread entries, or has a set-aside entry waiting for its position | reads it at the load boundary (ADR-6 §5) and lists the position |
| rotation changed by a structure, command or another mod | the block entity is told of every property change (PF-128); it lists the position, and arranging compacts or topples |
| chunk load | reads the data. The pile is listed if a block is marked "not yet published" or has pending contents, or if one check of the pile finds a broken rule or an empty block. AR-14 allows that check. |

Between such an outside change and the publish step, a pile's automation slots can be read, but nothing moves in or out, for simulated and real calls alike.

## 9. The client

- The client has the same `Contents`, `StackBlockEntity` and `Pile` classes. It receives contents one block at a time and never opens a change.
- The client's objects are its own, made from received data, also in single-player (AR-11, PF-115).
- Each stack in the client's contents has a count of one, and some item data that isn't drawn is missing. The client's copy of a block saves nothing (ADR-5 §5).
- Because a `Contents` value is never modified, chunk building on another thread can use the one it was given.

## 10. Consequences

**Better**
- A rule is applied in one place and holds for every route.
- A trial and the real action can't differ, because they are the same code.
- Discarding a change can't leave anything behind, and no second copy of contents exists that could be out of date.
- The order of events is the same on every loader.

**Worse, or needing care**
- **A block added by automation appears at the end of the tick**, not within the call. A mod that inserts and then looks for the new block in the same tick won't see it.
- **Two effects come up to a twentieth of a second late.** Bars above a block that a player breaks fall at the end of the tick. After an outside change, such as a command, automation can't use the pile for the rest of that tick.
- **More small objects are made** than by modifying contents in place. QA-4's automation scene measures this.
- **The pending block is one extra kind of state,** which saving, numbering and removal must each handle.
- **`pile` is a large package.**
- **The publish step is the most delicate code in the mod,** because other mods' code can run in the middle of it. It deserves its own review when written.

## 11. What writers may add under tier (b)

Each is recorded in the architecture document in the same change (GV-5):
- a value that the publish step works out from contents and sends, in steps 8 to 10;
- a new caller of an existing operation;
- a reason for refusal;
- a sound, statistic or trigger that an operation produces.

Not included, and needing an amendment: a new operation, another way to replace `Contents`, another time at which the world is edited, and any temporary state beyond §4's table.

## 12. How it is checked

- **Compiler:** `Contents` can be replaced, and a change written, only inside `pile`.
- **Script:** no class outside `core/` declares a core package, since that would give it package-private access (ADR-1 §8).
- **Script:** for stacks, only the publish step calls `setBlock`, `removeBlock`, `sendBlockUpdated`, `updateNeighbourForOutputSignal` or `setChanged` (RV-4). ADR-3 and ADR-4 may add named exceptions. ADR-3 §8's routine for adding a block, in package `pile`, is one.
- **Script:** `Contents` has only final fields, and no method returns its array or a stored stack.
- **Review:** each PRD id below is decided where the table says.

| PRD | Decided in |
| --- | --- |
| DP-1, DP-5 to DP-8, DP-10 to DP-12, GR-1 to GR-4 | deposit and place |
| EX-2 to EX-6, AU-7 | extract, with the type definitions |
| SG-3, SN-2, BR-4 | type definitions, called by arrange |
| AU-1 to AU-6, AU-8, AU-9 | the automation view and the operations |
| SB-12, SB-13 | rotate, toggle permanence, arrange |
| SB-1, SB-11, SB-14 | remove, clear, arrange |
| CM-1 to CM-3, SB-3, SB-10, EX-7, PR-5 | publish step |

## Appendix. History

- **Accepted** by the owner, 2026-12-16 (draft 4). Drafts 2 and 3 applied `ADR-2-review-round-1.md` and `ADR-2-review-round-2.md`; all findings were accepted. Draft 4 added where items drop (§7).
- **The owner's answers, 2026-12-16:** refuse a Bar block in a one-block gap under a Bar pile (§5); bars above a block removed by a command such as `/fill` stay (§8); pending items whose space is taken go into free slots, and the rest drop in an open place, never inside a block if that can be avoided (§7); a pending block is placed even if a player or mob has moved into its space (§7); a permanent pile's block that gains and loses its contents within one tick never appears (§7); AR-3 allows a commit made during or after a tick's publish step to be published by the end of the next tick, and AR-14 allows one check of each pile when a chunk loads.
- **2026-12-16, ADR-3:** the order for adding a block (§5, §7), two rows in §4's table, §12's named exception, and ADR-3's requirements on protection (now in §5).
- **2026-12-18, ADR-9:** §2 (actor), §4 (a state row and the scopes), §5 (packages and the place row) and §7 step 9.
- **2026-12-18, wording** corrected from `architecture-review-round-1.md`; no decision changed.
- **2026-12-18, structure amendments** (recorded in ADR-1's history appendix): §4 (`volatile` fields) and §12 (the package script).
- **2026-12-18:** made ahistorical. The options narratives became "Do not" rules, the evidence from 0.8.x's defects was left to the failure analysis, and the owner's answers were written into the sections they govern.
