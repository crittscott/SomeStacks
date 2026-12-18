# ADR-4: Clicks

## 1. The question

PRD CT-7 says what each right-click does: deposit, place, extract, rotate, change permanence, change mode, or nothing special. This decision says how a press of the mouse button becomes one of those, on every loader and version.

A click that the mod handles must never also use the held item: empty a bucket, place a torch, throw a snowball, eat food. So the player's game and the server decide what a click means with the same table, each in one place (failure analysis).

This must satisfy PRD §4 to §6 (CT-1 to CT-10, DP-1 to DP-14, EX-1 to EX-3), PR-4, SB-8 and NW-2, the principles AR-6, AR-7, AR-8 and AR-10, and ADR-3 §6, which says that the mod acts only on the game's own click, after other mods have been asked.

## 2. Decision in brief

1. **One table decides.** A single class, `GestureTable`, is CT-7 as code. It is given what is held, whether `V` is down, whether the player is sneaking, and what the click points at, and it names the gesture. The player's game and the server both use it.
2. **On the player's side, one place handles every click**, before the game has done anything with it. If the table says the click is the mod's, the game does nothing else with that click: no item use, no off hand.
3. **The click goes to the server as the game's own click message**, so claim mods and the loader see an ordinary click.
4. **Just before it, the server is told `V`, the mode, and which click outcome the player's game decided on**, in a small message that is sent only when one of them has changed.
5. **The server decides again for itself. If its answer is a different gesture, it does nothing**, and neither the block nor the item is used.
6. **The player's game shows no result.** The result, or the reason for a refusal, comes from the server.
7. **Holding the button down repeats only the gesture it started with**, on the same pile.

**Example: a player holds `V` and cobblestone, and clicks a wall.**
1. The player's game asks the table: `V`, an item, a block that isn't a stack. The answer is "place", so the click is the mod's.
2. It sends "`V` is down, mode Storage, gesture place", if the server doesn't know that yet. Then it sends the game's own click on the wall, for the main hand, and stops.
3. On the server, claim mods are asked about the click. None refuses, so the mod asks the same table, gets the same answer, and places the stack.
4. If the stack can't be placed, the reason appears above the hotbar. The mod ends the click in either case, so the cobblestone isn't placed as a block.

### Glossary

Earlier ADRs' terms keep their meaning.

- **Client** — the player's game. **Server** — the part that holds the world. In single-player both run in one program.
- **Block click** — the message the game sends when the player right-clicks a block. It carries the block, the face, and the exact point that was hit. On the server it can use the block, or use the held item on the block, such as placing it.
- **Item click** — a second message, "use the held item", which the game sends if nothing answered the block click. Buckets, food and snowballs need it.
- **Consume a click** — decide that it is the mod's, so that nothing else happens with it. This is the PRD's word.
- **End a click** — the client tries no further hand or item; the server uses neither the block nor the item.
- **Target** — what the click points at: nothing, an entity (a mob, another player, a boat), a stack, or another block.
- **Press** — the mouse button going down. **Repeat** — another click that the game makes because the button is still down.
- **Prediction** — the game's habit of showing the likely result of a click before the server has answered.
- **Listener** — code that a loader calls when an event happens. **Mixin** — code that a mod adds inside one of Minecraft's own methods.
- **Slot space** — the part of a block that belongs to one slot. The slot spaces fill the block without gaps, also where the item or bar drawn in them is smaller.

## 3. Evidence

| Fact | What it requires |
| --- | --- |
| A right-click tries up to four things: a block click and an item click for the main hand, then both for the off hand. Each is its own message (PF-161). | The client must stop the later ones. |
| The server handles each message by itself and never learns that an earlier one was handled (PF-165). | The server can't stop the others. Only the client can. |
| The block click alone can place the held block or use the held tool (PF-35). | The server must end a consumed click too, also when it refuses the gesture. |
| On Forge and NeoForge an event fires before the game looks at the target, also for a click on air, and cancelling it stops everything (PF-163). Fabric has no such event (PF-164), but one point in `startUseItem` serves all ten versions (PF-177). | One place for every click. On Fabric the mod adds it with a mixin. |
| Cancelling the click event on the client still sends the block click on Forge and NeoForge. On Fabric it is sent in every version only if the answer is `SUCCESS` (PF-163, PF-164). | The client's listener answers `SUCCESS` on every loader. |
| The client changes the held stack before the server answers, and a wrong prediction may not be corrected (PF-161, PF-166). | Consume the click before the prediction. |
| A repeat comes after 4 ticks, a fifth of a second (PF-161). The server's answer can take as long. | A second click can leave before the client knows what the first one did. The server must be able to notice. |
| A message sent before a click is handled before it. On Forge 1.21.11 that needs a special call, which exists (PF-169, PF-176). | `V`, the mode and the gesture can be sent ahead. |
| The click message doesn't say whether `V` was down. The game itself sends whether the player sneaks, also ahead of the click (PF-170). | The mod sends `V`, not Shift. |
| Sneaking with anything in either hand skips the block's own use (PF-168). | Rotating with a torch can't be done in the block's own use. |
| The server doesn't check the face or the exact point of a click beyond a rough distance (PF-171). | The server works out the slot itself and checks it. |

## 4. What not to do

The client decides once, before the game starts on the click, and then sends one ordinary block click. The client prevents what it alone can prevent, and everything that should happen goes the normal way. The cost is a mixin on Fabric.

- **Do not send a message of the mod's own for a gesture.** Claim mods and loaders would see no click, so the mod would have to send their events itself.
- **Do not let each loader's click hooks decide a part of a click.** `V` isn't in the click message, and there are up to four messages to judge.

## 5. The table

`GestureTable` is in the core and has no access to the world, the network or the player object. It receives:
- whether the player is a spectator, whether `V` is down, and whether the player is sneaking;
- the main hand: empty, redstone torch, soul torch, or another item;
- the target: nothing, entity, stack (with its type), or another block.

The first row that matches counts:

| Click outcome | When | Consumed |
| --- | --- | --- |
| ordinary | spectator | no |
| cycle mode | `V`, nothing targeted | yes |
| toggle permanence | `V`, empty hand, Storage or Bar stack | yes |
| nothing | `V`, empty hand, Singles stack; `V`, item, entity | yes |
| deposit | `V`, item, stack | yes |
| place | `V`, item, other block (includes the neighbor deposit, DP-13) | yes |
| ordinary | any other click with `V` | no |
| rotate block | sneaking, redstone torch, stack | yes |
| rotate item | sneaking, soul torch, Singles stack | yes |
| extract | not sneaking, stack | by the block's own use |
| ordinary | everything else | no |

- The off hand isn't an input, because it never matters (CT-7).
- The table says what the player *asks for*. Whether it succeeds is decided on the server (§8). For example, "rotate item" on an empty slot is refused there. If the table called it ordinary, the torch would be placed.
- `V` with an item and an entity does nothing, also if the entity is just too far away to touch (§6; CT-7).

**Extract is different on purpose.** It is an ordinary click on a block that does something, as with a chest. So it runs in the block's own use, where a chest opens, after every other mod has had its say. On the client that method only answers "handled", so the game stops there.

**One rule comes on top of the table:** a repeat may be stopped (§6, "Holding the button down"). That is the only other place that decides what a click does, and it can only turn a gesture into nothing. AR-7 names this exception.

## 6. On the client

### The one place

A method in the core, `ClientClick.before(...)`, runs at the start of each click, before the game looks at the target. It acts only for the main hand.
- On Forge and NeoForge it is called from `InteractionKeyMappingTriggered`. On Fabric it is called from a mixin in `Minecraft.startUseItem`, just before its only call of `getItemInHand` (PF-177).
- It isn't reached while the player is eating, drawing a bow, breaking a block or rowing (PF-161), so those go on undisturbed.

It asks the table. If the target is a block, it sends `ClickState` if that has changed (§7), whatever the answer. Then:

| Answer | What happens |
| --- | --- |
| ordinary, extract | the game goes on as usual |
| cycle mode | the client changes the mode and shows it (CT-3), then ends the click. Nothing is sent. |
| nothing | the client ends the click |
| any other | the client makes one main-hand block click through the game's own method (PF-178), swings the arm, and ends the click |

On Forge and NeoForge, ending the click means cancelling the event, with the event's own arm swing switched off.

**A mob that is just out of reach.** If a mob is nearer than the block but too far away to touch, the game reports "nothing targeted" (PF-172), and `V` would change the mode by accident. So before it accepts "nothing", the client looks along the line of sight for a block in reach. If there is one, something is in the way, and the target counts as an entity.

### Two listeners on the click event

The client also listens to the loader's click event, twice, for the main hand only. Both run also for a click that another mod makes by calling the game's method directly, which `ClientClick` never sees.
- **As early as possible: tell the server.** It sends `ClickState` if it has changed. On Forge and NeoForge it also receives cancelled clicks, because those are still sent to the server (PF-163). On Forge 1.21.8 and 1.21.11 that means a monitoring listener (PF-167).
- **As late as possible: prevent the prediction.** If the gesture is consumed, it answers `SUCCESS`. The game then sends the block click without predicting. If the gesture is extract, it denies the use of the item on Forge and NeoForge, because some modded tools otherwise act before the block does (PF-44).

If another mod's listener has answered first, its answer stands. `ClientClick` ends the click all the same.

### Reading `V`

On Forge and NeoForge, the key mapping is asked. On Fabric up to 1.21.8, two mods that use the same key share it badly: ours may never go down, or stay down after it is let go (PF-173). So on Fabric the client asks whether the key that is bound to the mapping is physically down, at the moment of the click. ADR-5 §8 gives the calls, also for a mouse button and for a mapping bound to nothing.

### Holding the button down

The game repeats a click every 4 ticks while the button is down. Without a rule, a repeat can turn into something else:
- `V` and an item: the last item goes in, the hand is empty, and the next repeat changes the pile's permanence.
- Extracting: the last item comes out, the stack disappears, and the next repeat uses the item now in the hand on the block behind it.
- `V` is let go before the mouse button, and the repeats begin to take items out again.

So the client remembers how the press began: the gesture and its target (CT-10). Depositing and extracting repeat only on the pile the press began with, or the one just placed; the mode, permanence and rotation change once for each press. So holding the button while walking doesn't place one new stack after another, and holding it to place ordinary blocks stops when the aim crosses a stack.

| The press began as | A repeat |
| --- | --- |
| deposit | deposits again, only into the same pile |
| extract | extracts again, only from the same pile |
| place | places again, only while the same block and face are targeted. Once a stack is targeted, it deposits, only into that stack's pile |
| cycle mode, permanence, rotation, nothing | does nothing |
| ordinary | stays ordinary. If it would become one of the mod's gestures, extract included, it does nothing |

- **The same pile** means a stack of the same type directly above or below the first one, with no gap between. A click on a block behind the pile, through its empty space (DP-13), counts as the same pile.
- **Overflow onto a pile of the same type** therefore goes on, since it is the same pile. If overflow has put a stack of another type on top, the next repeat does nothing.
- **Once a repeat has done nothing, that press is over.** Nothing more happens until the button is released.

**Telling a repeat from a press.** Both arrive as the same call (PF-161). A repeat never comes less than 4 ticks after the call before it. So a call is a new press if it comes sooner, or if the button was seen up since the last one. The client looks at the button once per tick. Letting go and pressing again within one tick, after a pause of 4 ticks or more, is the one case that is taken for a repeat.

## 7. What the server is told

One message, `ClickState`, holds three things: whether `V` is down, the selected mode, and the click outcome that the client decided on (`ClickOutcome`), which may be "ordinary".

- **When:** before a block click, and only if it differs from the last one sent. Holding the button sends nothing extra.
- **Why the gesture is in it:** the client may not yet know what its last click did.
  - *Example.* A player clicks twice, quickly, to take out a stack of cobblestone. The first click takes the last of it and the stack disappears. The second click is already on its way. The server sees a click on a wall with cobblestone in the hand, and would place one. But the message says "extract", so it does nothing.
  - The gesture can only stop something. It never makes the server do anything that the server's own table didn't say.
- **Where it is kept:** for each connection, not for each player object, because a player who dies gets a new object on the same connection (PF-174). Until the first message the connection holds no `ClickState`: `V` counts as up, and step 3 of §8 is skipped. Some mods have machines that click with a stand-in player. They have no client and never send the message, and they can take items out of a stack as out of a chest.
- **After joining:** the client forgets what it last sent whenever it joins a server or enters a world, so the next click sends it again.
- **Order:** the server handles it in the same queue as clicks (PF-169). On Forge 1.21.11 the loader shim puts it there with the game's own public call (PF-176).
- Shift isn't in it. The game sends it, and the server uses its own value. If the two differ, which can happen after a respawn (PF-170), the gestures differ and nothing happens.
- The protocol version and the encoding are ADR-5's.

## 8. On the server

### The click listener

The mod's listener for the click event comes last (ADR-3 §6). It:
1. ignores the off hand, spectators, and any click event that the mod itself sent. (On Fabric a spectator's client sends no `ClickState`, so there would be an old one to compare with.)
2. asks the table, with the stored `V` and mode, the player's own hand and sneaking, and the block that is there now;
3. compares the answer with the click outcome in `ClickState`. If they differ, it ends the click and does nothing more. Deposit and place count as the same here, because the new stack may just have appeared;
4. for "ordinary", does nothing, and the game goes on;
5. for extract, denies the use of the item on Forge and NeoForge, and leaves the rest to the block's own use;
6. for a consumed gesture, ends the click. If use of the block or of the item was denied by another mod, nothing is carried out, and the player is told "protected". That covers rotation too, since it uses the torch;
7. otherwise carries the gesture out, and sends the result.

**Ending the click** means cancelling the event on Forge and NeoForge, and answering on Fabric. The answer is `CONSUME` everywhere, because with `SUCCESS` the server would swing the arm a second time (PF-162, PF-165). If the client treated the click as ordinary, the server also sends the held slot again, since the client may have predicted one item fewer (PF-166).

**Extract** runs in the block's own use, for the main hand only. It asks the table first, so a sneaking player with empty hands gets "ordinary". On the client it needs no `V`, because a click with `V` on a stack never gets that far. If the hand can't take the item, nothing is said, and the click still counts as handled.

**If another mod, or the game, has refused the click before our listener,** on no loader is the mod sure to be called, so it does nothing. The client has already ended the click. The mod shows no reason (DP-14). FTB Chunks on 1.20.1, and the server's spawn protection before 26.1, show no message of their own, so there the player sees nothing at all.

### What each gesture does

`Gesture` carries out consumed gestures. For a `V` click with an item, the first line that applies decides:

| Clicked | Condition | Operation (ADR-2 §5) |
| --- | --- | --- |
| a stack | DP-10's conditions for overflow are met | place a block of the selected type above the pile |
| a stack | otherwise | deposit, or refuse with the reason |
| another block | a Singles or Bar stack fills the space against the clicked face (DP-13) | deposit there, or refuse. `Gesture` tells the operation that the stack was reached through a neighbor, and the operation asks `Protection.mayUseNeighbor` (ADR-3 §6) |
| another block | it can be replaced, such as tall grass (DP-3) | place there |
| another block | otherwise | place in the space against the clicked face |

- "Can be replaced" is the game's own test, given an *empty* item. The test depends on the item (PF-37). Given a slab, it can answer yes for a slab of the same kind, because two slabs merge, and the stack would then destroy the slab that was clicked. Automation's growth uses the same test.
- Whether a Storage deposit grows the pile is part of deposit (DP-5). `Gesture` asks for overflow from Storage only if the pile is full and can't grow.
- Every reason comes back from the operation as a value, and `Gesture` shows it (DP-14). A refused rotation also says why, as `V` clicks do.

### Which slot

The click message gives the block, the face and the exact point. The server turns the point and the face into the block's own directions, since a stack can be rotated, and finds the slot space.

| Gesture | Slot |
| --- | --- |
| extract or rotate item, Singles and Bar | the **hit slot**: the slot space whose item or bar has the point on its surface |
| deposit, Singles and Bar | the slot space next to the hit slot, across the clicked face. For an upward or downward face, that is the slot space of the next layer that contains the point |
| deposit into an empty permanent Bar block | the slot space of the bottom layer under the point (BR-7) |
| deposit through a neighbor; first deposit in a new block against a face | the slot space of that stack or new block that the point touches, after moving the point straight across the clicked face to the block's edge if it isn't there already |
| first deposit in a block added by overflow | the slot space of its bottom layer directly above the point |
| first deposit in a block that replaces the clicked one | the slot space of the bottom layer under the point |
| extract, Storage | the first occupied slot on the line from the player's eye through the point (EX-1), because Storage's outline is the whole cube |
| deposit into Storage; permanence; rotate block | none needed |

- Using slot spaces rather than the drawn shapes matters for bars. A drawn bar is smaller than its slot space, so "just in front of a bar" is often a gap, and a click there is valid.
- The next slot space may be in the block of the pile above or below (DP-9). That block's own rotation then counts. If it is outside the pile, DP-10 applies.
- "On its surface" allows a difference of 1/1000 of a block, because the point is sent with limited precision (PF-171).
- If no occupied slot space fits the point, because the item has gone in the meantime, the gesture is refused. Extract then does nothing.
- If items in a Storage pile move between the click and its arrival, the server may pick another item than the player saw. That can't be avoided.

### Order after a player's placement

When a player's gesture adds a block (DP-2), this follows the commit, in one order on every loader:
1. the deposited items leave the hand, except in creative mode (DP-4);
2. the advancement trigger for a placed block, with the stack block's state and a copy of the item as it was;
3. the sound, and the vibration for a placed block. The publish step doesn't send that vibration again;
4. the statistic "used" for the item, and the trigger "item used on a block".

- **The hand comes first** because the trigger, the sound and the vibration can run other mods' code. If that code moved the held items away before they were counted off, they would exist twice. ADR-3 §8 already requires this.
- The place event was sent earlier, when the block was added (ADR-3 §8). Vanilla and the loaders use other orders (PF-36, PF-39); AR-6 refers to this one.
- The placement checks are the ones in ADR-2 and ADR-3: replaceable, unobstructed, height, border, protection.
- A deposit that adds no block has its sound, and the vibration for a changed block from the publish step.

**The rotation sound** plays at most once in 4 ticks for each player (SB-8). The time of the last one is kept with `ClickState`, for each connection.

## 9. Where the code lives

| Part | Where |
| --- | --- |
| `Gesture`, the package's governing class: §8 | core, package `gesture` |
| `GestureTable`, `ClickOutcome`, `ClickState`, `StackMode` | core, package `gesture` |
| the slot spaces, and which slot a point belongs to | core, package `stacktype`, which already holds the slots |
| `ClientClick`: the mode, the press, what was last sent | core's client tree, package `gesture` |
| the events, the mixin, sending and receiving, reading `V` | each loader's code |
| the block class, with its own use | core, package `block`, through the block-use shim (ADR-1 §6) |

- `gesture` may use `pile` and everything `pile` may use, except `protection`, which only operations ask (ADR-3 §7), and `saving` and `setaside` (ADR-9 §4.2).
- The stack blocks' properties (`facing`, `light`, `waterlogged`) are declared in `stacktype`, and each type definition is given its block when the blocks are registered. So `pile` can place a block, and `gesture` can tell which type a block is, without using `block`. `block` may use `gesture` and `pile`. Neither `pile` nor `gesture` uses `block`, so no two packages use each other.
- Loader code passes the event on and turns the answer into the loader's result. It contains no test of the hand, the mode or the block (AR-8).

**State added to ADR-2 §4's table:** `ClickState` and the time of the last rotation sound, for each connection, not saved, ending with the connection. On the client: the mode (saved in `stack_mode.json`, ADR-9 §12), the press, and what was last sent.

## 10. Consequences

**Better**
- The message that uses buckets, food and snowballs is never sent for a consumed click, and the server ends the block click whether or not it carries the gesture out.
- One table, one place on the client and one on the server, on every loader.
- Claim mods, logging mods and the loader see ordinary clicks.
- Nothing is predicted, so no wrong item count is shown.

**Worse, or needing care**
- **Nothing is shown until the server answers.** On a slow connection a deposit appears after the delay, as opening a chest does.
- **On a slow connection, a quick second click may do nothing,** if the first one changed what it would have meant. The player clicks again.
- **A mod that shortens the game's 4-tick delay** makes each repeat look like a new press, so the held-button rule then has no effect.
- **On a slow connection, holding the button after placing** may briefly show "no room", although the first click worked.
- **The Fabric mixin** must be checked at every port. A normal build doesn't notice if it no longer fits; the game then stops with an error when it starts. So each port includes starting the Fabric client once.
- **Other mods' listeners run before ours.** One that uses the held item itself does so also with `V` down. ADR-3 needs this order, so that claim mods are asked first.
- **A mod that replaces the game's click handling entirely** could bypass §6. The server still carries out the gesture, but the item might then also be used.
- **A changed or damaged client can send any click.** The server judges every gesture itself (PR-4), so the worst result is what that player could do anyway.

## 11. What writers may add under tier (b)

Each is recorded in the architecture document in the same change (GV-5): a reason for refusal, a new caller of `Gesture`, and a correction to a loader's hook that leaves the outcome of every click as it was. A new row in the table, a new field in `ClickState` and another place that decides about clicks need an amendment.

## 12. How it is checked

- **Script:** `GestureTable` is called from `ClientClick`, the client's click listeners, `Gesture` and the block's own use only. No loader code names a torch, a mode or a stack type.
- **Review:** the table in §5 is compared row by row with CT-7.
- **In the game, by the owner, once for each loader:**
  - `V` with a water bucket, cobblestone, a snowball, food and a torch, each on air, on a wall, on a stack that takes it, on one that refuses it, and on a mob;
  - the same with a torch or food in the off hand;
  - holding the button until a stack is full, and until it is empty; letting go of `V` first;
  - dying, and reconnecting, with `V` held;
  - a click on stacks inside someone else's claim.

| PRD | Decided in |
| --- | --- |
| CT-1 to CT-6 | §6, §7 (keeping the mode between sessions: ADR-9 §12) |
| CT-7 to CT-9 | §5 |
| CT-10 | §6, holding the button down |
| DP-2, DP-4 | §8, order after a placement |
| DP-3, DP-10, DP-13 | §8, what each gesture does |
| DP-7 to DP-9, EX-1 | §8, which slot |
| DP-14, NW-2 | §6, §8 |
| PR-4 | §8 |
| SB-8 | §8, the rotation sound |

**Open:** Forge 1.21.11's message order and the Fabric mixin were read in source and still have to be tried in a build.

## Appendix. History

- **Accepted** by the owner, 2026-12-16 (draft 3), after two reviews (`ADR-4-review-round-1.md`, `ADR-4-review-round-2.md`).
- **The owner's answers, 2026-12-16:** holding the button repeats depositing and extracting only on the pile the press began with, and other gestures once per press (§6; CT-10); `V` with an item and an entity in the way does nothing, also when the entity is just out of reach (§5, §6; CT-7); a click refused before the mod is asked shows nothing from the mod (§8; DP-14); a refused rotation says why (§8; DP-14).
- **2026-12-16:** the changes this decision needed were made in principles AR-6 (one order after a placement, §8) and AR-7 (the client may stop a repeat, §5), ADR-2 §4 and §5, ADR-3 §6 (rotation), and PRD CT-7, CT-10 and DP-14.
- **2026-12-18, ADR-9:** `StackInteraction` renamed `Gesture`, this decision's `Gesture` renamed `ClickOutcome`, and §9's saved mode.
- **2026-12-18, wording** corrected from `architecture-review-round-1.md`; no decision changed.
- **2026-12-18, structure amendments** (recorded in ADR-1's history appendix): §2, §7 and §8 (`ClickState` holds a `ClickOutcome`) and §9 (property names).
- **2026-12-18:** made ahistorical. The options narrative became §4's "Do not" rules, the evidence from 0.8.x's defects was left to the failure analysis, and the owner's answers were written into the sections they govern.
