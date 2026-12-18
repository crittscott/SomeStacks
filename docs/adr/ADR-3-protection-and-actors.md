# ADR-3: Protection and actors

## 1. The question

Servers protect land: with Minecraft's own spawn protection, and with claim mods, which let players claim land and decide who may use or build there. Some Stacks must respect all of it, for players and for hoppers and pipes, with one set of rules on every loader and version (failure analysis, cause 1).

This decision says:
- who an action is done for;
- how the mod finds out whether an action is allowed, without changing anything;
- which loader events the mod sends, and when;
- which claim mods it asks directly, and where that code lives.

It must satisfy PRD PR-1 to PR-5, SB-9, SB-10, AU-4, AU-10 and CO-15, the principles AR-2, AR-3, AR-8, AR-15 and AR-21, and ADR-2 §5's three requirements for asking about a new block.

## 2. Decision in brief

1. **Using a stack is settled by the click.** Minecraft and the loaders already tell every claim mod about a click, and each can refuse it. The mod acts only after they have answered. So it needs no question of its own for putting items into a stack or taking them out, with one addition on Fabric (§6).
2. **Adding or turning a block is asked directly.** Before that, the mod asks the game's own rules and each installed claim mod: may this actor *build* here? The question changes nothing, so the answer is the same for a trial and for the real action.
3. **Then the loader is told, when a block is really added.** On Forge and NeoForge the mod sends the place event for each block it adds. Logging mods see it, and a claim mod we don't know can still refuse.
4. **A new block is placed empty and asked about before any items are moved for it.** A refusal then only means taking an empty block away.
5. **Automation acts as one named stand-in player**, `[SomeStacks]`, with the same name and UUID as in 0.8.x, so permissions that administrators have already given it still work.

**Example: a hopper on NeoForge fills a pile at the edge of a claim.** The next block would be inside someone else's claim.
1. The insert operation asks: may `[SomeStacks]` build at that position?
2. Open Parties and Claims answers no. No event has been sent, and nothing has been placed.
3. The insert is refused, and the hopper keeps its item. A trial insert gives the same answer, because it asks the same question.

### Glossary

ADR-2's terms keep their meaning.

- **Claim mod** — a mod that lets players protect land. FTB Chunks, and Open Parties and Claims ("OPAC" below), are two.
- **Common Protection API** — a small Fabric library. A claim mod can register with it, and other mods can then ask all registered claim mods one question.
- **Use** — put items into a stack or take them out. The PRD calls this container access.
- **Build** — place or grow a stack, turn it, or change its permanence.
- **Loader event** — a message that Forge, NeoForge or Fabric API sends to every mod that asked for it. A mod that receives it is a **listener**. Some events let a listener refuse what is about to happen.
- **Place event, break event, click event** — the loader events for a block being placed, a block being broken, and a right-click on a block.
- **Stand-in player** — a player object with no person behind it. Loaders call it a fake player.

## 3. Evidence

| Fact | What it requires |
| --- | --- |
| On Forge and NeoForge both claim mods listen to the click, break and place events (PF-150, PF-151). | Sending the right event is enough for them, if it is sent in the right way. |
| OPAC doesn't check a place event sent *before* the block is placed, or one whose replaced block wasn't air. Both mods allow a place event that has no player (PF-156). | The place event can't serve as the question. It is sent after the block is placed, with a player. |
| Both claim mods have a method that answers directly and sends no event, with the same signature in every version compared (PF-152, PF-153). | Ask them directly, on every loader. |
| Neither claim mod sees a block placed by another mod's code on Fabric, and neither registers with Common Protection API (PF-47, PF-48, PF-155). | On Fabric, asking directly is the only way. |
| FTB Chunks allows anything that isn't a player object. OPAC identifies an actor by its id (PF-150, PF-151). | Automation needs a stand-in player with a fixed id. |
| Forge has no stand-in player class from 1.21.1 on (PF-50). | The mod supplies its own there. |
| When FTB Chunks refuses a stand-in player, it writes that to the claim's log and marks it for saving (PF-152). | Don't ask again on every tick for a hopper that keeps trying. |
| Sending a second click event makes every mod's listener run again. It uses no item and sends nothing unless a mod refuses (PF-159). | It can be sent for a stack that the player didn't click, but not twice for the same block. |
| On Fabric, the first listener that answers a click ends it, and later ones aren't asked (PF-45). | The mod's own listener must come last. |
| On Fabric, Flan can refuse use of a block after the click event has passed, and it answers through Common Protection API (PF-155, PF-160). | On Fabric, that API is asked about use as well. |
| The game's own checks cover spawn protection, the world border and adventure mode, and ask no claim mod (PF-158). | They are asked as well. |

## 4. What not to do

The mod asks directly first, and sends the event when the block is really added. The known claim mods are then respected for trials as well, and the event covers the others. One rare case remains, described in §8.

- **Do not place a block, send the event, and undo it if refused, to ask a question.** The loaders do this for a player's own placement. As a question it edits the world, which ADR-2 forbids while a transaction is open, and other mods see placements that never happen.
- **Do not only ask claim mods directly and send no events.** Logging mods would miss blocks, and a claim mod the mod doesn't know would be ignored on Forge and NeoForge (PR-2).
- **Do not only send events and ask nobody directly.** Fabric has no place event, and on the other loaders the event can't answer a trial.

## 5. Who acts

An `Actor` (ADR-2) is one of four:

| Actor | Build question | Events carry |
| --- | --- | --- |
| a player | asked in full | that player |
| the automation identity | asked in full | the stand-in player `[SomeStacks]` |
| an operator's command (galleries) | only build height and world border (CO-15) | no events, as for the game's own `/fill` |
| returning set-aside items (CF-13) | never adds a block; what doesn't fit stays set aside | none |

**The stand-in player**
- It has the same name and UUID as in 0.8.x, so an administrator doesn't have to give permission again.
- Each level has one, made when first needed and dropped when the level closes (AR-13). An event for a block uses the one of that block's level.
- Where the loader has a stand-in player class, it is that class. FTB Chunks on Forge and NeoForge recognizes only that (PF-150).
- Forge has none from 1.21.1, so the mod supplies one, `StandInPlayer`. It must behave as NeoForge's does: its connection throws away everything sent to it; it has no messages, statistics, advancements or menus; it isn't ticked; and it can't be hurt.
- It is always in survival mode, even if the server's default is adventure (PF-158). SB-9 is about people.
- It isn't an operator, so automation can't add blocks inside spawn protection. It can still fill and empty stacks there. That is how spawn protection treats everyone who isn't an operator.

## 6. May this actor use this stack?

**Automation** isn't asked, as for a chest: the loaders send no event when a hopper uses one.

**A player who clicks a stack** has been judged by every claim mod that listens to the click event, provided the mod acts last. That is a requirement on ADR-4:
- The mod changes a stack only in answer to the game's own click on a block, never because of a message of its own.
- On Forge and NeoForge, the mod's listener has the lowest priority. On Fabric, it is in a phase after the default one.
- Nothing changes in the world or in the hand before that.
- A click counts as refused if it was cancelled, or if use of the block was denied. For a `V` gesture or a rotation, which use the held item, denied use of the item also counts. A plain click that takes items out is like opening a chest, so there it doesn't. On Fabric, any answer except PASS ends the click, and the mod isn't called.

**On Fabric, the mod also asks Common Protection API** (`canInteractBlock`) before a player uses a stack. Flan, one of the claim mods that register with it, can let the click event pass and refuse the use of the block later, after our listener has acted (PF-160). The question changes nothing and sends nothing (PF-46). An error counts as a refusal. `Protection` asks it, for the stack that will be used.

**A deposit through a neighbor (DP-13)** goes into a stack that the player didn't click. So the mod asks in the same way: it checks spawn protection and the border there, asks Common Protection API on Fabric, and then sends one click event for that stack. The event carries the main hand and the face that points back to the block that was clicked.
- The same rule says what counts as refused.
- The mod's own listener ignores this event.
- It is sent before the hand is read and before a change is opened, because a listener may alter either.
- `Protection` makes this check too (`mayUseNeighbor`), and the deposit operation calls it.

On Forge and NeoForge, another mod that also chose the lowest priority may still be asked after ours (PF-49). That limit is accepted.

## 7. May this actor build here?

`Protection` answers this too. Only operations ask it, and an operation asks for every position it builds at, whatever route called it.

| Operation | Position asked about |
| --- | --- |
| place, overflow, and a deposit that adds a block | the new block |
| rotate, toggle permanence | the block clicked |
| everything else | not asked: the cause was already allowed (SB-10) |

**What is asked, in this order, stopping at the first refusal:**
1. Build height and the world border.
2. Spawn protection. For a player, also adventure mode, where the held item's can-place-on list must name the block that was clicked (SB-9). The same holds for turning a block and for permanence.
3. For automation, a remembered refusal (below).
4. Each claim mod that is installed:

| Claim mod | Method |
| --- | --- |
| Common Protection API (Fabric) | `canPlaceBlock` |
| FTB Chunks | `shouldPreventInteraction` for the main hand and no target entity. Edit protection on NeoForge and Forge; on Fabric, its combined edit-and-interact protection |
| OPAC | `onEntityPlaceBlock` with entity, level and position |

- None of these changes the world, so they can be asked while a transaction is open.
- From 1.21.1, FTB Chunks itself shows the player a short message when it refuses here (PF-152). That is accurate, since the action is refused.

**Remembered refusals.** When automation is refused at a position, the refusal is remembered for 5 seconds. Trials and real inserts are both refused during that time without asking. A hopper that keeps trying then costs almost nothing and doesn't fill FTB Chunks' log. `Protection` holds one table of positions and end times for each level. It isn't saved, and it is dropped with the level. `/ss reload` empties it.

**If a claim mod on the list is installed and can't be asked,** the answer is no. This covers a version that is too old or too new, a Minecraft version for which we have no class for it, and any error thrown by its code, including a missing method (`LinkageError`).
- Stacks stay usable, since use is settled by the click. Only adding and turning blocks is refused.
- The server log names the claim mod once. Operators are told in chat, both those online and those who join later. The player's reason names the claim mod.
- **Do not carry on and only warn operators** when a claim mod can't be asked: hoppers could then build in other people's claims.

## 8. Adding a block

Every block the mod adds for a player or for automation is added by one routine:
1. Note the state and any saved data at the position. Place the stack block empty, waterlogged if it replaces a water source, with flags 2 and 16, so that no neighbor is told and none changes shape (PF-147).
2. Mark the new block "being added". While it is marked, it accepts and gives nothing, and a search for a pile stops at it from both sides. So no pile joins across it yet.
3. On Forge and NeoForge, send the place event with the actor's player object and the noted state. The direction is the clicked face when placing, and up for overflow and growth. Fabric has no place event (PF-45).
4. Look again. If our empty block is no longer there, the answer is "refused", and the position is left as it is.
5. If a listener refused or threw an error, put back the noted state and data, with the same flags. The answer is "refused".
6. Otherwise the answer is "added". The caller gives the block its contents in a commit, which ends the mark, and then tells the neighbors.

- **No change is open while this runs,** and nothing has been worked out yet that a listener could make wrong.
- A gesture is refused while it runs, as ADR-2 §5 already does during the publish step. That state always ends when the routine ends, also after an error.
- It never runs while the loader itself is capturing a placement, since the loader would then send a second event.
- **Taking back an added block** means: if the block is still ours and still empty, put back the noted state and data before any neighbor is told. On Forge and NeoForge a break event is sent first, because logging mods have already recorded the block.

### For a player

It runs before anything is committed. It covers placing, overflow, and growth caused by a deposit. One click adds at most one block.
1. Try the operation in a change that is discarded. This shows whether a block is needed and makes every check, including §7's.
2. If a block is needed, add it.
3. Read the hand again. If it no longer holds the same item with the same data, take back the block and refuse.
4. Work out the whole change from what is there now, including any join, and apply every rule again. Commit it. Take from the hand exactly what was deposited.
5. If the new block ended up with nothing in it, take it back.

If the block was refused, step 4 is done without it: what fits in the pile goes in, and the rest stays in the hand with the reason "protected" (DP-5). For placing and overflow, nothing fits, so nothing changes.

Statistics, the advancement trigger, the sound and the vibration come after the commit, and only if the block stays. Automation gets the sound and the vibration only.

**Galleries** place an empty block, check that it is there, commit its contents, and tell the neighbors. They have no hand and send no events.

### For automation

It runs in the publish step, because only there is no transaction open. ADR-2 §7 gives the order of that step: pending blocks are placed and asked about first, and only then is the pile arranged and joined.

**When a block is refused here,** the items have already been accepted. This needs a protection mod that refuses the event although §7's question was allowed:
- a mod we don't know, on Forge or NeoForge; or
- FTB Chunks, if an administrator has marked the *replaced* block, such as short grass, as always editable. Its event looks at the new block and not at the grass (PF-150).

Then:
- The items go into free slots of the pile they were added to, or else drop in an open place (ADR-2 §7).
- The refusal is remembered as in §7, but for 10 minutes. The log records the position each time, and says that `/ss reload` ends the wait.
- It is usually one item, but a fast pipe can put in many stacks within one tick, and it can happen again every 10 minutes. With OPAC it doesn't happen, nor with FTB Chunks except in the setup above.
- **Do not place a real block each time a hopper asks** to see whether any mod objects (§4).

## 9. Removing and breaking

**An emptied block** is removed whatever protection says (SB-10). The mod tells the loader only so that logging mods see it.
- On Fabric it sends the "after a block was broken" event, which can't refuse.
- On Forge and NeoForge the only event is the break event, sent before the removal. The mod ignores a refusal or an error. It makes the event itself and doesn't use the loader's helper, which would send packets and judge the player's tool (PF-157).
- The order is: check that the block is empty, send the event, check again that it is the same block and still empty, remove it. If the second check fails, the position waits for the next tick.
- The event names the player whose action emptied the block, or `[SomeStacks]`.
- **If that actor may not build there, two things go wrong on Forge and NeoForge.** The claim mod refuses the event, and most logging mods then don't see it, because a refused event skips the listeners that come later (PF-49). The claim mod may also tell the player that they can't break blocks there, although the block goes. No way to avoid either is known, and both are accepted (SB-10). The same gap in the log occurs when a hopper empties a block in a claim where `[SomeStacks]` has no permission.

**A player breaking a stack** is handled by the game and the loader, with their own events. The mod adds nothing.

## 10. Where the code lives

| Part | Where |
| --- | --- |
| `Actor` | core, package `actor` (ADR-2) |
| `Protection`: the build question, the neighbor check and the remembered refusals | core, package `protection` |
| `ClaimMod`: an interface with a name and the one question | core, package `protection` |
| a class for each claim mod, implementing `ClaimMod` | each loader's own shims, `loader/<loader>/shim/protection/<claim mod>/<version>/` |
| sending the events; the stand-in player | loader code, behind `Platform` |

- **The classes are in the loader's shims because claim mods differ by loader.** OPAC has a build for Fabric 26.1 and none for NeoForge 26.1, for example. The loader gives its list of `ClaimMod` objects to the core when the game starts. Each class is a few lines long, so having it once for each loader costs little.
- **Where a claim mod has no build** (PF-149), that loader's shim has a variant that only says "no class". OPAC is missing only on NeoForge 26.1 and 26.1.1. FTB Chunks exists for 1.20.1, for 1.21.1 and 1.21.11 (not Forge), and for 26.1.2.
- **FTB Chunks on Fabric 26.1 and 26.1.1:** its 26.1.2 build also says it supports them, with a newer Fabric API than ours. Our class for it is included there if it compiles. If it doesn't, §7's rule for a claim mod that can't be asked applies. The first build of those versions settles this.
- A claim mod's class is used only after the loader says that mod is installed, and nothing else names its classes (AR-21).
- The startup log lists the claim mods found, or `none detected` (PR-3).
- **Adding another claim mod** means one small class for each loader and one line in the list. A writer may do that under tier (b), and tells the owner, because the PRD names the list.

## 11. Exceptions to other rules

This decision needs these exceptions, which the documents named state:
- **A loader's own shims may import the core**, as other loader code does (ADR-1 §6). The core's own shims never do. Otherwise a class for a claim mod, or NeoForge's storage adapter, couldn't implement the core's interface.
- **§8's routine is part of package `pile`,** and is a named exception to ADR-2 §12's script that lets only the publish step place blocks.
- **AR-3 and AU-4:** every check that can refuse, protection included, is settled before the commit, and a refused insertion keeps its items, except for the place event for a block that automation adds (§8, "For automation").
- **GR-5:** another mod refusing the block counts as another block taking that space.
- **SB-10:** a claim mod that refuses the break event can hide the removal from logging mods (§9).
- **PR-1:** automation needs no permission to use existing stacks, as with a chest. It needs build permission to add a block.

## 12. Consequences

**Better**
- There is one build question for every loader and version, and clicking a stack is judged by the same event as clicking a chest, with one added question on Fabric.
- Trial and real inserts agree, so a claim can't make hoppers lose items.
- Other mods see no placement made only as a test.
- No items are worked out or moved until the block they go into is really there.

**Worse, or needing care**
- **A protection mod that refuses only by event** can stop automation only after the items have been accepted (§8).
- **An unknown claim mod on Fabric** hears only clicks. It can't stop automation from growing a pile, or a player who clicks a block just outside a claim from placing a stack just inside it. Nothing on Fabric could do better. Most Fabric claim mods use Common Protection API.
- **The direct question can refuse more than the claim mod's own event would.** This happens if an administrator has marked *our* blocks as always editable in FTB Chunks, if an OPAC claim allows one particular block item, or if another mod has given a player a "full pass" in OPAC.
- **In a claim where visitors may use blocks but not build,** a visitor who is holding a *block* can't deposit it. FTB Chunks and OPAC judge the click by the held item. With a chest the visitor would open it with an empty hand first. Avoiding this would mean overriding the claim mod's own answer.
- **Logging mods can miss the removal of an emptied block** where the actor may not build (§9).
- **A mod that treats every break event as mining** may break blocks beside a stack that was emptied.
- **The publish step works out the arrangement twice** when a pile has a pending block, and once otherwise.

## 13. How it is checked

- **Script:** only `Protection` calls `mayInteract`, `mayUseItemAt` or a `ClaimMod`, and only `pile` calls `Protection`, except that `command` empties the refusal tables after a settings read (ADR-9 §4.5).
- **Script:** place, break and click events are sent from one class for each loader.
- **Script:** a claim mod's package name appears only in its own shims.
- **In the game, by the owner, once for each loader,** with OPAC, and with FTB Chunks where it exists:
  - in another player's claim: place, deposit, extract, rotate, and grow a pile with a hopper; the hopper again after giving `[SomeStacks]` permission;
  - as a visitor who may use but not build: empty a stack;
  - across a claim border: a deposit through a neighbor;
  - placing into tall grass and into water;
  - a hopper inside spawn protection on a dedicated server.

| PRD | Decided in |
| --- | --- |
| PR-1, SB-9 | §6, §7 |
| PR-2, PR-5 | §6, §8, §9 |
| PR-3 | §7, §10 |
| PR-4 | ADR-2's operations, and §7 for permission |
| SB-10 | §9 |
| AU-4, AU-10 | §5, §7, §8 |
| CF-13, CO-15 | §5 |

**Open**
- The claim mods' behavior (PF-150 to PF-160) was read in source, not run. The in-game check covers it.
- OPAC finds an id by asking for a real account with that name, and `[SomeStacks]` isn't one (PF-154). If its group command can't find it, the administrator documentation gives the id itself.
- Which events block-logging mods listen to hasn't been surveyed.

## Appendix. History

- **Accepted** by the owner, 2026-12-16 (draft 3). Drafts 2 and 3 applied `ADR-3-review-round-1.md` and `ADR-3-review-round-2.md`; all findings were accepted.
- **The owner's answers, 2026-12-16**, accepting all seven proposals: a protection mod that refuses only by event leaves a hopper's accepted items in free slots or dropped, and automation stops adding blocks there for 10 minutes (§8); a visitor who empties a stack may be told wrongly that they can't break blocks, and logging mods may miss the removal (§9); a supported claim mod that can't be asked stops all adding and turning of blocks, and operators are told (§7); hoppers can't add blocks inside spawn protection (§5); the publish step places and asks about a new block before moving items (ADR-2 §7); automation may use stacks in any claim, as chests (PR-1); a visitor who may use but not build can't deposit a block item (§12).
- **2026-12-16:** the changes this decision needed were made in ADR-1 §6, ADR-2 §4, §5, §7 and §12, principles AR-3, and PRD AU-4, GR-5, SB-10 and PR-1. ADR-2's provision that ADR-4 could keep a block made by the loader's own placement was withdrawn.
- **2026-12-18, ADR-9:** §13 (`command` empties the refusal tables).
- **2026-12-18, structure amendments** (recorded in ADR-1's history appendix): §5, the stand-in player's class is `StandInPlayer`.
- **2026-12-18:** made ahistorical. The options narrative became §4's "Do not" rules, the changes to other documents became §11's list of exceptions, and the owner's answers were written into the sections they govern.
