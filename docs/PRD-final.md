# Some Stacks — Product Requirements

This document says what the mod does, as seen by players, server administrators, automation builders, and pack authors. It says nothing about how.

## 1. Product summary

Some Stacks turns held items into visible storage in the world. Three stack blocks — Storage, Singles, Bar — have no block item, recipe, creative-tab entry, or screen. A stack exists because a player deposited something and disappears when emptied, unless its pile is permanent (Storage and Bar only). Storage and Singles show each stored item as Minecraft draws that item (AP-1). Bar does not draw the item: it draws each bar as a cuboid of one fixed size, with an ingot or brick base texture (BR-2).

Audiences: players (gestures, one key, HUD), automation builders (item handlers and comparators over whole piles), server administrators (one TOML policy file, `/ss` commands), pack authors (data-pack tag, resource-pack sounds, bar textures, item render profiles, client-local authoring commands).

Platforms: Minecraft 1.20.1 (Fabric, Forge); 1.21.1, 1.21.4, 1.21.8, 1.21.11 (Fabric, Forge, NeoForge); 26.1, 26.1.1, 26.1.2, 26.2, 26.3 (Fabric, NeoForge). Quilt is advertised; it runs the Fabric build, and the mod does nothing unusual there. Fabric requires Fabric API and bundles Common Protection API. Required on both client and server. Behavior is identical on every platform. Do not vary it by version or loader, except where Appendix A says a platform forces a difference.

## 2. Glossary

- **0.8.x** — the 0.8 releases of Some Stacks (0.8.0 to 0.8.3 and any later 0.8 maintenance release). This document names them only where they bind a requirement: saved worlds, settings files, ids and tags that must still load or be recognized.
- **Automation identity** — the single named actor, `[SomeStacks]`, used for edits not attributable to a player.
- **Bar** — an item a Bar stack admits: anything in the `somestacks:bars` tag (AP-8). Ingots and bricks are the shipped kinds; "ingot" and "brick" in this document mean only those. Blocks made from bricks are not bars. "Bar" also names the cuboid a Bar stack draws for each one. Ingots and bricks draw as the same cuboid and differ only in base texture (BR-2).
- **Compaction** (Singles) — items above a gap in a visible column drop straight down into it, keeping their own rotation (SN-2), like boxes in a stack.
- **Headroom** — the slots of one further block, offered to automation when a pile can grow (AU-3).
- **Housekeeping** — the removal of a stack block left empty, whatever emptied it: extraction, automation, compaction, toppling, settlement, or a command or structure that created it empty (SB-14). It removes an emptied block at once unless the pile is permanent (Storage and Bar), drops nothing, and is permitted whenever the action that emptied the block was (SB-10). It is attributed to that action's player or to the automation identity. Storage settles toward the base, Singles compact, and Bar quarters stay contiguous, so an emptied block is always the top of its pile and housekeeping never splits a pile. The one exception is a block a command or structure created empty (SB-14).
- **Pile** — a single stack block, or several of the same type stacked directly on one another. A lone block is a pile of one. A pile always extends as far as it goes: every same-type block directly above or below belongs to it. A pile has one inventory. Different types may sit beside or atop each other; only same-type contiguous blocks form a pile. "Pile" is the one word for this on every type; "column" means only Singles' visible column.
- **Pile floor** — the bottom face of a pile's lowest block.
- **Quarter** (Bar) — one of the four groups that a Bar pile's bars form, each interleaved from the pile floor to the top. Each layer holds two bars in each quarter of the block's footprint, crossing the pair below within a block (across a seam, the two layers may lie parallel, BR-5). A quarter holds 16 bars per block and continues across seams through the whole pile; bars in different quarters never touch.
- **Seam** — the boundary between two vertically adjacent blocks of one pile. Support crosses a seam: a Singles item or a bar in a block's bottom layer rests on the top layer of the block below. Visible columns and quarters continue across seams. Storage slots ignore seams; the pile is one inventory. The pile floor is not a seam.
- **Settle** (Storage) — the reorganizing of a Storage pile after every change to it, which merges identical items, packs them toward the base, sorts them, and trims emptied top blocks unless the pile is permanent (SG-3). Slot numbers are not stable across it. Singles and Bar have no settlement; their equivalents are **compaction** and **toppling**.
- **Slot** — one place in a stack that holds items, drawn at a fixed place in the block's grid: 27 per Storage block (3×3×3, each holding a stack of items), 64 per Singles block (4×4×4, one item each), 64 per Bar block (8 layers × 8, one bar each). Automation numbers the same slots (AU-2). The drawn place and the inventory entry are one thing, called a slot.
- **Stack** — one block of one of the three types.
- **Stack mode** — the client-selected type for new blocks: Storage, Singles, or Bar.
- **Stack Modifier** — the held key, default `V`.
- **Topple** (Bar) — bars that lose their support fall and drop as items, scattered as a broken chest's contents are (EX-5, BR-4, BR-5).
- **Visible column** (Singles) — the slots stacked vertically at one horizontal position *as drawn*, followed across block seams regardless of each block's rotation.

## 3. Stack types

| Id | Type | Per block | Admits |
| --- | --- | --- | --- |
| ST-1 | Storage | 27 ordinary item stacks | any allowed item |
| ST-2 | Singles | 64 items, one per slot | allowed items **not** in `somestacks:bars` |
| ST-3 | Bar | 64 items, one per slot | allowed items in `somestacks:bars` |

- ST-4 Bar and Singles admission are exact complements over allowed items. Bars never go in Singles, even when Bar is disabled.
- ST-5 Each pile is at most `piles.max_pile_height` blocks (default 8). The limit is per pile. Blocks of different types stacked on each other are separate piles, so their combined height is not limited.
- ST-6 Admission (type, server policy, tag) applies to new contents only. Nothing stored is ever ejected or hidden by a policy or tag change; it stays extractable.
- ST-7 Any item may be stored in Storage, including filled containers (shulker boxes, bundles).

## 4. Controls

- CT-1 One key, **Stack Modifier (Hold)**, default `V`, under Options → Controls → Some Stacks. Held, not toggled.
- CT-2 Stack mode cycles Storage → Singles → Bar, skipping types the server has disabled. Permanence is not a stack mode; it has its own gesture (CT-7). With every type disabled, cycling shows "No stack types are enabled".
- CT-3 The mode shows above the hotbar as "Stack Mode: %s".
- CT-4 If the server disables the selected type, the mode moves to the next enabled one.
- CT-5 The mode decides what every *new* block becomes. It never changes an existing block or where a deposit into an existing stack goes.
- CT-6 The mode persists per client across sessions and worlds. A type the server moves you away from (CT-4) stays your saved choice.
- CT-7 Gesture matrix. Only the main hand acts; the off hand never deposits, never blocks a gesture, and never prevents cycling. "Item" means a non-empty main hand.

| `V` | Shift | Main hand | Target | Result |
| --- | --- | --- | --- | --- |
| held | any | any | air | Cycle mode. The item is never used. |
| held | any | empty | Storage or Bar stack | Toggle the pile's permanence, in any mode; HUD "Pile: Permanent/Temporary". |
| held | any | empty | Singles stack | Nothing; no vanilla use, no message |
| held | any | empty | other block | Vanilla use |
| held | any | item | a mob or other entity | Nothing; the item is never used. The same if the entity is just out of reach and a block in reach is behind it: the mode doesn't change (ADR-4 §5, §6). |
| held | any | item | a stack | Deposit (§5.2), or top-face overflow (§5.3), or refuse with reason. The item and block are never used otherwise. |
| held | any | item | other block | Neighbor deposit (§5.4) if a Singles/Bar stack occupies the space against that face; else place the selected type there with the first deposit (§5.1); else refuse with reason. The block and item are never used otherwise. |
| not held | no | any | a stack | Extract (§6). Always consumed; silent if the hand can't take the item. |
| not held | yes | redstone torch | any stack | Rotate that block 90° clockwise seen from above; HUD "Rotation: %s°". Torch kept. |
| not held | yes | soul torch | occupied Singles slot | Rotate that item 90° clockwise; HUD "Item Rotation: %s°". Torch kept. |
| not held | — | anything else | anything else | Vanilla use |

- CT-8 Rotation has no reverse gesture.
- CT-10 Holding the right mouse button down repeats a deposit or an extraction, but only on the pile the press began with, or the one it just placed. Changing the mode, permanence and rotation happen once for each press. A repeat that would do anything else does nothing, and nothing more happens until the button is released. This includes a press that began as vanilla use and then meets a stack (ADR-4 §6).
- CT-9 With `V` held, `V` gestures take precedence over Shift-torch rotation: `V` + Shift + torch on a Storage stack deposits the torch.

## 5. Depositing and placing

### 5.1 Placing a new stack

- DP-1 Placement and first deposit are atomic: no block appears unless the deposit succeeds. Required: item admitted by the type and by policy; the type enabled; the target space replaceable (grass, snow layers, and similar are replaced) and unobstructed; the pile, including any pile it would join, within max height (GR-2); the target slot supported; build permission (§12). A refusal leaves the world unchanged and reports why (DP-14).
- DP-2 Every player-created stack block counts as the player placing a block for advancements and statistics: placement against a block, top-face overflow, and growth caused by a player's deposit.
- DP-3 The new block goes in the space against the clicked face, or replaces the clicked block if that block is replaceable.
- DP-4 In creative mode, deposits do not reduce the held stack.

### 5.2 Depositing into a stack

- DP-5 Storage takes as much of the held stack as fits: it merges into matching partial stacks, then fills free slots from the base up, then grows the pile while it **can grow now** (GR-1) and growth is permitted. Any remainder stays in the hand with a reason.
- DP-6 Singles and Bar take one item per click.
- DP-7 Singles: the deposit goes into the slot the hit face points into (DP-9), which must be empty and supported, either on the pile floor or on an item. As in vanilla, you place against a face and never pick a slot in mid-air. You reach an inner column by aiming at the top face of its top item, or, if it is empty, by aiming through the pile's empty space at whatever holds the pile up (DP-13).
- DP-8 Bar: the deposit goes into the aimed slot (DP-9), which must be empty and supported (BR-3).
- DP-9 Targeting, in player terms: what you aim at is what the server uses.
  - The hit is the first drawn item or bar the view ray meets anywhere in the pile. The selected slot is the one the hit face points into, wherever it lies within the pile (as vanilla placement does against a block face).
  - Singles and Bar: the deposit goes to the selected slot (DP-7, DP-8).
  - A selection outside the pile goes to top-face overflow (DP-10) if the hit face points up; otherwise (a side or bottom face) it is refused with a reason.

### 5.3 Top-face overflow

- DP-10 Overflow applies only when the hit face points up and lies in the pile's **top block**. It then places a new block of the **selected** type directly above and deposits there, when:
  - Singles and Bar: the selected slot lies above the pile's top block, because you aimed at the top face of an item or bar in its top layer;
  - Storage: the pile is full and cannot grow now (GR-1);
  - any type: the stack's type does not admit the item (ST-2/ST-3). An item refused by *server policy* is refused with its reason and never overflows.
- DP-11a An up-facing hit in a lower block of the pile deposits or is refused with a reason; it never places a block.
- DP-11 Overflow follows DP-1 in full, including max height and joins (GR-2).
- DP-12 Growing a pile by hand. A Singles or Bar pile grows only by top-face overflow (DP-10): aim at the top face of an item or bar in its top layer. Any other aim deposits into the pile or is refused. A Storage pile grows when a deposit fills it (DP-5). Automation (hoppers, pipes, storage networks) can grow a pile of any type (AU-4); it is the only way a Singles or Bar pile grows without a click. The new block's type is the selected mode, so with mode = Storage, overflowing a full Singles pile puts a Storage block on top. Storage admits everything, so this is never refused, and the HUD mode is the only warning.

### 5.4 Depositing through a neighbor

- DP-13 With `V` and an item, clicking a non-stack block whose clicked face has a Singles or Bar stack occupying the space against it targets **that stack only**: typically, aiming through the stack's empty space at the block holding it up. The deposit follows DP-7/DP-8, after a container-access check at the stack (§12). If it cannot happen, nothing is placed and the reason is reported.

### 5.5 Refusal feedback

- DP-14 Every refused `V` gesture and every refused rotation reports a one-line reason above the hotbar: not accepted by this type ("Bars go in a Bar Stack", or "Bars go in a Bar Stack, which this server has disabled"; "Only bars go in a Bar Stack"); type disabled by the server; item or mod disabled by the server; at maximum height; protected; no room; unsupported; aim outside the block. One exception: if a claim mod or the game refuses the click before the mod is asked, the mod shows nothing (ADR-4 §8).

## 6. Extracting

- EX-1 Plain right-click (no `V`, no Shift) targets the nearest drawn item or bar along the view ray in the clicked block.
- EX-2 The main hand must be empty, or hold the same item with the same data and room.
- EX-3 Storage gives as much of the targeted stack as the hand holds; Singles gives one item; Bar gives one bar.
- EX-4 Singles: every item above in that visible column moves down one layer, across seams, keeping its rotation (SN-2).
- EX-5 Bar: pulling a bar topples every bar above it in the same quarter, through every block of the pile above it. They drop as items, scattered as a broken chest's contents are. The bar beside it in the same layer and the other three quarters stay. Pulling the bottom bar of a quarter in a six-block pile makes that quarter fall in all six blocks. Bars are interleaved like a real stack of gold bars, so a quarter falls as a whole.
- EX-6 Storage: the pile settles afterwards (§7.1).
- EX-7 An emptied top block is removed by housekeeping (§8), unless it belongs to a permanent Storage or Bar pile.

## 7. Per-type behavior

### 7.1 Storage

- SG-1 27 stacks per block, drawn as a 3×3×3 grid; the art does not vary with count. There is no quantity readout.
- SG-2 A pile is one inventory.
- SG-3 Settlement completes by the next game tick after any change: identical items with identical data merge; stack sizes are restored to legal maxima; contents sort by item id, then item data, then descending count; everything packs toward the base; empty top blocks are removed unless the pile is permanent. Slot numbers are not stable across settlement.
- SG-4 A slot holds up to the item's own maximum stack size, as a chest slot does: 64 for most items, 16 for ender pearls, 1 for tools or water buckets, so two water buckets take two slots. This holds for players, automation, and settlement alike.
- SG-5 Permanence belongs to the pile (SB-13).
- SG-6 A redstone torch rotates one block (SB-12), not the pile.
- SG-7 Breaking a block of a pile drops the slots displayed in that block at that moment (SB-11). The parts above and below become separate piles and settle independently.

### 7.2 Singles

- SN-1 One item per slot, 4×4×4.
- SN-2 Invariant: every visible column of a pile is contiguous from the pile floor, across seams. Any change that would leave a gap — extraction, block rotation, structure rotation or mirroring, a join, a split, loading an old world — compacts the column downward. Items keep their own rotation as they move. Singles behave like small boxes, which drop straight down into a gap.
- SN-3 A redstone torch rotates a whole block (SB-12). A soul torch rotates one item 90° clockwise seen from above, relative to its block. Per-item rotation is saved and travels with the item.
- SN-4 When two Singles piles join, the joined pile compacts (SN-2); the first deposit goes wherever DP-7 puts it, possibly in the lower block.

### 7.3 Bar

- BR-1 64 bars per block: eight layers of eight, each layer perpendicular to the one below. Bars are fixed cuboids; the item's model is not drawn.
- BR-2 Bricks and ingots draw as bars of the same size; bricks use the brick base texture, which shows that they are rough, and ingots the ingot base texture, on every version.
- BR-3 **Adding:** a bar above the bottom layer of the pile must rest on a bar of its own quarter in the layer below. Across a block seam, a block's bottom layer rests on the top layer of the Bar block below. Nothing newly added ever floats. The footprint rule ("rests on") is 0.8.x's bar geometry, documented with a diagram.
- BR-4 Invariant: every bar above the pile floor rests on a bar of its own quarter in the layer below (BR-3). Within a block the layers cross, so either bar of the pair below holds a bar up and each quarter fills layer by layer. Across a seam between blocks of different rotation the two layers lie parallel, and a bar rests only on the bar directly beneath it. Player removal keeps the invariant by toppling (EX-5), automation by moving a bar into the hole (AU-7), breaking a block by toppling everything above it (SB-11), and rotation by toppling (BR-5).
- BR-5 A redstone torch rotates a Bar block 90° about the vertical, as it does Storage and Singles blocks, and its bars turn with it, so every layer in the block takes the other direction. Two turns give the original layer pattern with the contents turned 180°. Layers still alternate within the block, but at a seam with a block of the other rotation they lie parallel; that is accepted. Bars that lose support because of the turn topple and drop, as if pulled (EX-5). A soul torch does nothing to a Bar block.
- BR-6 Housekeeping removes an emptied Bar block unless its pile is permanent (BR-7). Because quarters are contiguous (BR-4), an emptied block is always at the top of its pile, so removal runs from the top down.
- BR-7 A Bar pile can be permanent (SB-13). Its emptied blocks are always its top blocks (BR-4). An empty permanent Bar block has a full-cube outline, so it can be targeted, and no collision. A deposit into it goes into the bottom-layer slot under the hit point, which must be supported (BR-3); above another empty block, nothing is supported, and the refusal says so (DP-14). Under these rules an empty middle Bar block cannot arise from play (BR-4); only commands and structures create one (SB-14).

## 8. Shared block behavior

- SB-1 Breaking a stack block, or having it replaced by anything but a command (SB-14), drops that block's contents, even with `doTileDrops` off: stored items are never destroyed by breaking. No block item drops.
- SB-2 Waterloggable; placing into water keeps the water. Water and lava behave as with a vanilla waterlogged block. No stack is replaced by a fluid emptied from a bucket or dispenser: water waterlogs it, and lava is refused.
- SB-3 Light: each slot holding a light-emitting `BlockItem` adds floor(its light ÷ 4), capped at 15 per block; a Storage slot's count does not matter.
- SB-4 Block properties: hardness, preferred tool, and blast resistance as 0.8.x has them. Pistons cannot push or pull stacks (they block the piston). Explosions break stacks and drop their contents like a chest. Not flammable. Endermen cannot take them.
- SB-5 Collision: Storage is always a full cube. Singles and Bar collide only on occupied slots, so players and mobs walk on and over partial stacks as they do on vanilla slabs and stairs: a rise within the vanilla step height is walked, and a higher one is jumped. A ramp of Bar stacks filled to rising heights can be walked up. Mobs path over partial stacks as vanilla judges any block with that collision shape. An empty block of a permanent Bar pile is avoided by mobs, as a solid block would be. Empty space does not suffocate or fog the camera.
- SB-6 Outline: Singles and Bar outline occupied slots only; aiming through empty space reaches the block behind. The exception is an empty permanent Bar block (BR-7), which has a full-cube outline so it can be aimed at. A hit anywhere on it selects the bottom-layer slot below the hit point, so the player still reaches inside it. Once it holds a bar, its outline is its bars again. Permanent Storage blocks are full cubes in any case. Empty blocks made by commands and structures: SB-14.
- SB-7 Storage, Singles, and Bar blocks and per-item Singles rotations rotate and mirror with structure placement (then SN-2 and BR-4 apply).
- SB-8 Sounds: §14.2. The rotation sound plays at most once per 4 ticks per player; the rotation itself is never withheld.
- SB-9 Adventure mode: build permission is judged as vanilla judges a player placing a block with the held item (`can_place_on`). Without it a player can deposit and extract in existing blocks but cannot create blocks (placement, overflow, growth), rotate, or toggle permanence. Housekeeping removal is not subject to it, so a block an Adventure player empties is removed.
- SB-10 **Housekeeping removal.** Removing a block that an action emptied is permitted whenever that action was: protection does not refuse it, for Singles, Bar, and Storage trimming alike. It is still visible to block-logging and rollback mods and attributed to the player whose action caused it, or to the automation identity. On Forge and NeoForge, a claim mod that refuses the removal event can hide the removal from logging mods, and may tell the player that the block can't be broken although it goes; no way to avoid this is known (ADR-3 §9).
- SB-11 A pile's floor always supports its bottom layer, whatever is or stops being beneath it. Stack blocks need nothing under them, and nothing falls or collapses because something outside the pile changed (the dirt below mined, an explosion beneath). Breaking any stack block, by hand or by explosion, drops that block's contents. Storage and Singles: the parts above and below become separate piles, each with its own floor (Singles parts compact per SN-2). Bar: every bar above the broken block topples and drops, as if the broken block's bars had been pulled (EX-5).
- SB-12 Rotation. A redstone torch turns one block 90° clockwise seen from above (north → east), and everything drawn in it turns too. Slots move to their turned places, and each item's facing turns with the block: an asymmetric item facing north faces east afterward, in Storage and Singles alike. A Singles item's own rotation (SN-3) is relative to its block, so the two add. Bars turn with their block (BR-5). Other blocks of the pile do not turn.
- SB-13 Permanence is set on a pile, whether one block or several, and all its blocks share it. Storage and Bar piles can be permanent. Singles piles cannot: an empty Singles block has no outline and takes no space, and attached to a storage system it could not be told from a Storage stack; automation still works with Singles (§10). The same gesture toggles it on either type (CT-7). A permanent pile keeps its emptied blocks and survives being emptied. A block that is added and emptied again within one tick never appears. A temporary pile loses its emptied blocks to housekeeping and vanishes when emptied. A block added to a pile by growth, overflow, or a join takes the pile's permanence. When piles join, the result is permanent if either was; when a pile splits, both parts keep its permanence.
- SB-14 Commands and structures (`/setblock`, `/fill`, `/clone`, structure blocks, generated structures) treat stack blocks as they treat chests, and then the ordinary rules apply to the result.
  - **With items in the block data**, they create real stacks. This is how map makers prebuild storage. Copying a stack copies its contents, as copying a chest does.
  - **Without items**, the result is an empty block, which play never produces. An empty Singles block, or an empty block of a temporary Storage or Bar pile, is removed by housekeeping on the next tick, so the command has no lasting effect. Do not leave such a block standing: an empty Singles or Bar block is invisible and cannot be targeted, so nothing could clear it. An empty block that is part of a permanent Storage or Bar pile stays.
  - **Replacing or clearing a stack** by command removes its contents without drops, as for a chest, unless the command's `destroy` mode is used, which drops them (SB-1). Without `destroy`, the bars above a removed Bar block stay, as a pile of their own, because the command asked for no drops.
  - **Afterward**, placed blocks join same-type neighbors above and below into piles (SB-13 for permanence). Singles compact (SN-2), and Storage settles (SG-3). Bars with nothing beneath them topple (BR-4): an empty Bar block set into the middle of a Bar pile topples every bar above it, and it is then removed unless the pile is permanent. A pile made taller than max height keeps its blocks but cannot grow (GR-3).

## 9. Growth and joins

- GR-1 **Can grow now** — one predicate used by deposits, overflow, and automation headroom: the type is enabled; the pile is below max height; the space above is inside build limits and the world border, and replaceable (entities standing there are ignored by the predicate, though they still obstruct the actual growth, DP-1); and if filling it would join a same-type pile above, the joined height is within max height. For a Bar pile, there must also be no Bar block directly above that space (GR-2). Protection is not part of it; protection can still refuse a growth the predicate allowed (§12).
- GR-2 A placement or growth that would join two same-type piles is refused when the joined pile would exceed max height. Otherwise the piles join (SG-5, SN-4). A Bar block is never placed or grown directly under another Bar block: the new block would hold one bar, so nearly every bar above would lose its support and fall. The reason given is "no room" (DP-14). Two Bar piles therefore join only by command.
- GR-3 A pile taller than a lowered max height keeps its blocks and contents, cannot grow, and stays extractable.
- GR-4 Disabling a type stops placement and growth of that type only. Existing blocks keep accepting deposits within their current size.
- GR-5 An item can be accepted for a block that the pile adds at the end of the same tick. If another block takes that space first, or another mod refuses the block, the item goes into a free slot of the pile, or else drops in an open place nearby, not inside a block if that can be avoided. If a player or mob steps into the space, the block is placed anyway: the space was free when the item was accepted (DP-1).

## 10. Automation

- AU-1 Every stack block exposes the loader's native item storage on all six sides (Appendix A), and each block exposes the **whole pile**.
- AU-2 Slots are positions numbered from the bottom block up: Storage one inventory slot (limit SG-4); Singles one slot (limit 1); Bar one slot (limit 1).
- AU-3 Advertised slots: every current slot, plus one block of headroom when the pile can grow now (GR-1), on every version.
- AU-4 Inserting into headroom grows the pile, subject to protection for the automation identity. A refused insertion keeps its items. The one exception is in GR-5.
- AU-5 Storage insertion goes into the named slot; settlement then packs and sorts (SG-3).
- AU-6 Singles and Bar insertion accepts only the exact empty, supported slot named (SN-2: the lowest empty slot of its column; BR-3). Inserting into slots in ascending number order fills layer by layer.
- AU-7 Extraction never drops items. Storage takes from the named slot, then settles. Singles moves the items above down one layer (EX-4). Bar moves the topmost bar of the same quarter into the hole, so the quarter stays contiguous (BR-4) and nothing topples.
- AU-8 Both `disable_mods` and `disable_items` apply to automation, so a hopper cannot insert an item that crashes clients.
- AU-9 One observable contract on every loader: simulation and aborted operations change nothing; nothing is ever duplicated or lost, including under concurrent or re-entrant access; at least one structural Singles/Bar extraction succeeds per operation; throughput does not otherwise depend on the loader. Transactional and non-transactional loaders behave alike.
- AU-10 Growth in a claim needs the automation identity trusted by the claim mod. Admin documentation says so.

### 10.1 Comparators

- CM-1 A comparator against any block reads the whole pile: 0 when empty, otherwise floor(fill × 14) + 1, where fill = contents ÷ the capacity of the pile's current blocks. A full pile gives 15. Growing a full pile lowers the reading; for example, a full one-block pile reads 15, then about 8 once it grows to two blocks. Do not scale the signal to the pile's reachable height: nothing in game would show a player that scale.
- CM-2 Storage contents = sum over slots of count ÷ legal max. Singles/Bar contents = occupied positions.
- CM-3 Neighbors are notified only when the value changes.

## 11. Configuration

### 11.1 Server policy

- CF-1 One `somestacks-server.toml`, documented, every setting explained. Same observable rules on every loader: `config/somestacks-server.toml` holds instance defaults (created if missing); `<world>/serverconfig/somestacks-server.toml`, when present, overrides it for that world. Edits take effect on `/ss reload`; loaders that watch files may apply them sooner, with the same outcome as `/ss reload`. Locations, reload triggers, and error handling are the same on every loader.
- CF-2 Settings:

| Setting | Default | Range | Effect |
| --- | --- | --- | --- |
| `piles.max_pile_height` | 8 | 1–64 | Max blocks per pile (ST-5, GR-1…3) |
| `stacks.enable_storage_stack_block` | true | | false stops placement and growth of Storage (GR-4) |
| `stacks.enable_singles_stack_block` | true | | same for Singles |
| `stacks.enable_bar_stack_block` | true | | same for Bar |
| `compatibility.disable_mods` | empty | ≤256 namespaces, ≤256 chars each | Items from these namespaces refused on every insertion path |
| `compatibility.disable_items` | `evilcraft:broom_part` | ≤4096 items | Exact items refused on every insertion path; the default lists client-crashing items |
| `render_gallery.enabled` | false | | Enables `/ss gallery`, `/ss bargallery` |
| `render_gallery.required_permission_level` | 3 | 2–4 | Operator level those two need. Never below 2: galleries overwrite terrain and load the server (CO-15) |
| `render_gallery.placements_per_tick` | 64 | 1–4096 | Gallery blocks placed per tick, floor blocks included |
| `render_gallery.gen_mods` | empty | ≤256 namespaces | Namespaces for the `list` gallery forms and `/ss write list` |
| `render_gallery.gen_items` | empty | ≤4096 items | Items for `/ss gallery items` |

- CF-3 Errors: an invalid field, including an over-limit list, falls back to its default with a log line naming file and field; the rest of the file applies. A file that cannot be parsed: at startup, that file's last successfully loaded copy (each file — instance defaults and each per-world override — keeps its own beside it, refreshed by every successful load or save) is used, else full defaults; on reload, the active policy is kept. Either way ops are warned in chat on join and the log names the file and reason. In single-player the player is always told, operator or not.
- CF-4 Namespace lists are trimmed, lowercased, validated, and deduplicated; the mod need not be installed. Item ids are validated against the registry when added by command.
- CF-5 The log records the active policy at startup and on every change, saying whether it was loaded, defaulted, reloaded, or changed by command.
- CF-6 Clients receive the three enable flags, for mode cycling (CT-2, CT-4), and `render_gallery.gen_mods`, for `/ss write list` (CO-6), on login and whenever they change. The disable lists and max height stay on the server; the client predicts no refusals. The `somestacks:bars` tag reaches clients with the other item tags.
- CF-7 Tag changes apply on vanilla `/reload`.
- CF-8 The mod never rewrites the admin's file except for a `/ss deny|gen` save (CO-12).

### 11.2 Client files

- CF-9 `config/somestacks/item_overrides.json` — the player's render overrides. Reread on resource reload as well as at start. In-memory `/ss item` entries survive a reload and keep precedence over the file until reset or saved.
- CF-10 `config/somestacks/measured_cache.json` — cached measurements, invalidated by a relevant mod-version change, a change of selected resource packs, or a manual resource reload. On every version, measurements taken while a server or world resource pack is active are not saved.
- CF-11 `config/somestacks/generated_overrides/<namespace>.json` — output only; never read.

### 11.3 Saved worlds

- CF-12 A world saved by any 0.8.x or later release, for any Minecraft version, loads without losing anything: contents, rotations, permanence. Every release reads every form the mod has saved, so a world can skip releases. This includes 0.8.2's item data, among them items still in the 1.20.1 format in chunks not loaded since an upgrade from 1.20.1. On first load, a block in a state the current rules forbid is normalized: Singles visible columns compact (SN-2); Bar quarters compact downward as automation fills a hole (AU-7, BR-4); an empty Singles/Bar block is removed (BR-6); recovery data stored in blocks moves to set-aside storage. Normalization never drops items.
- CF-13 Items that cannot be read are set aside in world-level storage, never discarded, and logged with dimension, position, and raw id. They do not keep an otherwise empty block in the world. When an entry is readable as its original block's chunk loads, it returns automatically as an insertion into its original block, meaning a stack block of the same type at the same position — subject to `disable_*` and admission, and placed where a deposit would go (Storage settles; Singles goes to the lowest empty slot of its original column, else any column; Bar to any supported slot) — or stays listed if it cannot. `/ss recovered` (CO-17) lists and hands them out. If the storage's file is damaged, it is kept under another name, a new one is begun, and operators are warned on join, as in CF-3.
- CF-14 Saved Storage stacks above the legal maximum split into free slots or are set aside.
- CF-15 A world JSON policy (`<world>/serverconfig/somestacks-server.json`, as 0.8.2 writes it on every loader of Minecraft 1.21.1) migrates once to TOML, keeping the original as `.json.migrated`; an existing TOML takes precedence. Unmigratable JSON is kept and a dedicated server refuses to start until it is fixed, with a message naming both files. In single-player the world opens with default settings and a chat message naming the file; the file is tried again at the next start, and until then `/ss deny` and `/ss gen` refuse to save. Custom `compatibility.ingots` entries (and `ingot_tags` from 0.8.0) are logged for transfer to the data-pack tag.

## 12. Protection

- PR-1 One rule, on every loader: deposit and extract need container-access permission at the stack; place, overflow, grow, rotate, toggle permanence, and break need build permission; housekeeping removal follows the action that caused it (SB-10). Automation needs no permission to use existing stacks, as with a chest. It needs build permission to add a block (ADR-3 §6, §7). Build limits, world border, spawn protection, and obstruction apply to every block the mod creates.
- PR-2 The mod acts as the player: its world edits go through the same permission checks and events vanilla and the loader use for a player doing the same by hand, so claim and protection mods apply without special handling. Automation edits use the automation identity.
- PR-3 Claim mods queried directly, beyond the loader's own mechanisms, are one product list queried on every loader where the mod exists: Common Protection API on Fabric, FTB Chunks, Open Parties and Claims. The startup log lists those detected, or `none detected`. If one is installed and can't be asked (its version is too old or too new, or the mod has no code for it on this Minecraft version), stacks stay usable, nobody can add or turn a block, and operators are told in chat (ADR-3 §7, §10).
- PR-4 Every gesture is validated by the server: main hand, spectator state, held item, target, support, enablement, height, obstruction, and permission.
- PR-5 Block changes signal as vanilla's do (vibrations, neighbor updates); removing the last item of a Singles/Bar block signals destruction.

## 13. Commands

- CO-1 One root, `/ss`, combining server administration with client-local authoring. `/ss help` lists every command, marking those the player cannot run; usages are translated.

| Id | Command | Gate | Side | Purpose |
| --- | --- | --- | --- | --- |
| CO-2 | `/ss help [<command>]` | anyone | server | List or explain commands |
| CO-3 | `/ss item <item> <mode> [<scale> [<x> <y> [<z>]]]` | anyone | client | Set one item's render profile in memory, this client only |
| CO-4 | `/ss item <item> reset` | anyone | client | Drop that entry |
| CO-5 | `/ss write changed` | anyone | client | Save in-memory overrides to `item_overrides.json`; refuses if the file can't be read; keeps unusable existing entries verbatim |
| CO-6 | `/ss write <modid>\|all\|list` | anyone | client | Write complete resolved profiles per namespace to `generated_overrides/`. Runs without freezing the client and reports progress |
| CO-7 | `/ss gallery <modid>\|all\|list\|items [confirm]` | operator only (level from config, never below 2), player only, off by default | server | Build Storage galleries |
| CO-8 | `/ss bargallery <modid>\|all\|list [confirm]` | same | server | Build Bar galleries |
| CO-9 | `/ss gen mod\|item add\|remove\|list <id>` | level 2 | server | Edit the gallery lists |
| CO-10 | `/ss deny mod\|item add\|remove\|list <id>` | level 2 | server | Edit the disable lists |
| CO-11 | `/ss reload` | level 2 | server | Reread policy (CF-1, CF-3) and send changed settings to clients; reports how many clients were updated |
| CO-17 | `/ss recovered list` / `/ss recovered give <n>` | level 2 | server | List set-aside items (dimension, position, raw id, readable?, and when an item was handed out, until the server stops) and give a readable one to the op; `give` ignores `disable_*` (the op asked explicitly) but warns |
| CO-18 | `/ss samples` | level 4 | server | Load the sample of each old saved form and settings file packed in the jar and print what came out, for comparing after a port; changes nothing |

- CO-12 `gen` and `deny` edits update the running policy and save to the per-world file, creating it if needed (the world then no longer uses the instance defaults; documented). If the file on disk can't be parsed, the save is refused and the change is not applied. If a save fails, the command says so and the change lasts until shutdown or the next successful `/ss reload`.
- CO-13 Changing gallery enablement or permission refreshes connected players' command availability.
- CO-14 `/ss reload` does not reload resources or data packs.
- CO-15 Galleries build a single horizontal layer over a sandstone floor, laid out by the cardinal direction the player faces. Each namespace gets one row of separate one-block stacks, starting just ahead of the player and running to the player's left. Each following namespace, in alphabetical order, starts its row one step further ahead. Facing north, for example, every row runs west and the rows advance north. `items` builds one row, sorted by mod then name. Each stack holds one layer (9 items Storage, 8 bars Bar), within each stack in settlement order (SG-3). Spread over ticks by `placements_per_tick`. Disabled and unusable entries are skipped and reported; naming one unusable namespace fails. Galleries are an admin tool, exempt from protection and max height. A position that holds a block that stores data of its own (a block entity: chests, signs, beds and the like) when the gallery reaches it is skipped and reported; without `confirm`, so is one that is no longer air. Before building, the command reports the target area; if it contains any non-air block, the command needs a trailing `confirm`. Progress and completion, including partial completion, are reported.
- CO-16 Servers cannot invoke the client-local commands or make clients write files.

## 14. Presentation and extension

### 14.1 Item appearance (Storage and Singles)

- AP-1 Each item resolves to a profile — mode, scale, offset. Modes: `2d` (flat art on a slot background), `3d` (the item as drawn in an item frame), `gui` (the item as drawn in an inventory), `block` (a block item's plain block model; not valid for items without one, AP-4).
- AP-2 Precedence, first match wins: local overrides (`item_overrides.json` plus in-memory `/ss item`); resource-pack overrides (`assets/<ns>/item_render_overrides/<ns>.json`, normal pack order, including server packs); automatic measurement. Entries in a file whose items are outside the file's namespace are ignored with a log line.
- AP-3 An override entry sets the whole presentation: omitted scale is 1 and omitted offset is 0; an omitted mode alone is measured (intended: mode is discrete, and measurement is the only sensible default). Scale 0.01–20; each offset component −1 to 1; out-of-range values are rejected.
- AP-4 An item's mode is decided before it is drawn: by an override (AP-2), or else by measurement. Drawing never tries another mode. Measurement:
  - Pressure plates and carpets, whose art lies flat and would show as a one-pixel edge in `2d`, are measured as an inventory slot draws them and get `gui` when that yields a usable size.
  - Every other item is measured as an item frame draws it. It gets `2d` (scale 1, no offset) when its model is made only of plain quads and has a thinnest side under 10% of its longest, on every version. A model's own declaration that it is flat in the inventory does not count. Otherwise it gets `3d`, scaled so its longest side spans 90% of the slot (75% of that for buttons) and centered.
  - An item that draws nothing, draws something vanishingly small, or whose model throws while being measured gets `3d` at scale 1 with no offset; a throw is logged.
  - Measurement never chooses `block`; only an override does.
  - Results are cached per item in a client file across sessions. A resource reload, a change of resource-pack selection, a version change of the item's mod, or a change in the measurement method discards them.
- AP-4a `block` mode applies only to an item with a plain block model. An item that is not a block, or a block drawn by a block-entity renderer such as a chest or sign, is drawn as `3d` instead. This is decided from the item, not by trying.
- AP-4b If drawing an item in its decided mode fails, in any mode, the item shows a cube marked with a red "ERR" until the next resource reload, and the client log names the item and mode once. No item model, in any mode, crashes the client or a single-player world, except one case the mod can't reach: from 1.21.11, parts of another mod's item that Minecraft draws later in the frame with that mod's own code, and on Fabric quads another mod adds through Fabric's renderer, when they work once and fail later. Faults in other mods are their own; a player can force another mode with `/ss item`, and an administrator can forbid the item with `disable_items` (ADR-7 §4.7). The fix for an ERR item is an override choosing a mode that works for it.
- AP-4c Items whose look changes with time or the holder, such as compasses, clocks and cooldowns, stay still while stacked. They show the look they had when the stack's drawing was last rebuilt.
- AP-5 Render data is client-side and not synchronized; a server shares it through a server resource pack. A player's own overrides win on that player's screen.

### 14.2 Sounds

- AP-6 Registered sound events with their own subtitles: `somestacks:block.storage_stack.{deposit,extract,rotate}`, `somestacks:block.singles_stack.{deposit,extract,rotate,rotate_item}`, `somestacks:block.bar_stack.{deposit,extract,rotate}`. Defaults are vanilla wood place, break, and hit; replaceable in `sounds.json`. Placing and breaking a stack play vanilla block sounds; a Bar collapse plays the Bar extract sound once; toggling permanence plays the Storage rotate sound.

### 14.3 Bar textures

- AP-7 `assets/<ns>/textures/bars/*.json` maps item ids to a texture (a bare string: tint computed from the item) or `{texture, tint}` (a given tint, even white, is final). Unmapped items use the ingot or brick base texture (BR-2) with a derived tint. The per-face UV layout on a 32-unit grid is documented. Normal pack order. Not synchronized.

### 14.4 Data

- AP-8 The `somestacks:bars` item tag decides Bar admission. 0.8.x's tag `somestacks:ingots` is not read; data packs that extend it must rename their file. Shipped: optional conventional ingot and brick tags (Appendix A) plus listed vanilla and modded ingot and brick items; brick blocks excluded. Child tags count only through normal tag composition.

## 15. Networking

- NW-1 A missing mod or protocol mismatch on either side disconnects the player with a translated message. If the client lacks the mod or has another version, the message names the version the server has and says to install it. If the server lacks the mod, it says to remove the mod to join. Two exceptions: on Forge 1.20.1 the loader's own screen reports it, and a player without Forge who joins a Forge server sees Forge's own message.
- NW-2 The outcome and any refusal reason the player sees are the server's. Client-side prediction never shows a result the server did not produce.

## 16. Open questions

Behavior this document does not yet decide (principles GV-6). A writer who finds such a question adds it here, with the work it stops and where it was found, and tells the owner. When the owner answers, the answer becomes a requirement in its section and the question is removed.

None.

## Appendix A. Platform-forced differences

The only permitted differences between platforms:

- Native item storage: Forge (all versions) and NeoForge 1.21.1 to 1.21.8 `IItemHandler`; NeoForge from 1.21.11 `ResourceHandler<ItemResource>`; Fabric Transfer API `Storage<ItemVariant>`.
- Conventional tags in the shipped `somestacks:bars`: `#c:ingots`, `#c:bricks`, plus `#forge:ingots` where Forge tags exist (not 26.x).
- Resource- and data-pack format numbers and tag folder names (`tags/items` on 1.20.1, `tags/item` later).
- Item data identity: item, damage and NBT on 1.20.1; item and data components later. Both are "same item with same data".
- Which loader mechanisms carry PR-1 (events, Common Protection API) and which claim mods exist per platform.
- Half-transparent `2d` item pictures: drawn as cutout before 1.21.11, and with the item's own render type from 1.21.11, where item textures have their own atlas (ADR-7 §4.6).

## Appendix B. History

- **Origin and status.** Derived from `PRD-original.md`, which describes 0.8.x as built, through a three-round review (`review-round-*.md`, `lead-round-*.md`); prescriptive. Ids reuse `PRD-original.md`'s where a requirement survives, so the two can be compared. `PRD-original.md` §15 lists 0.8.x's per-version and per-loader differences, all dropped. Until 2026-12-18 each departure from 0.8.x was marked Δ in the body, with the 0.8.x behavior beside it; `PRD-original.md` and the review files hold that comparison.
- **2026-12-14, the owner's answers to the review:** keep the JSON-to-TOML policy migration for 0.8.2's world files (CF-15); advertise Quilt (§1); unsupported bars fall by quarter, Singles compact straight down (EX-5, BR-4, SN-2); no stack exists empty unless its pile is permanent, and only Storage and Bar piles can be (SB-13); comparators measure against the pile's current blocks, since a reachable-height scale would give no sign in game (CM-1); a redstone torch rotates Bar blocks, with parallel layers at a seam accepted (BR-5); every other proposed departure from 0.8.x accepted unless rejected.
- **2026-12-15:** CF-6 limited to the enable flags (principles); AP-4c added (principles).
- **2026-12-16:** ADR-2: SB-14's command replacement without drops, GR-2's Bar rule, GR-5. ADR-3: SB-10's logging note, PR-1's automation permission, PR-3's claim mod that can't be asked. ADR-4: CT-7's entity row, CT-10, DP-14's exception and refused rotations. ADR-5: `gen_mods` sent to clients (CF-6), NW-1's exceptions.
- **2026-12-17:** ADR-6: CF-12 reads every saved form, CF-13's damaged file, CF-15 in single-player. ADR-7: AP-4's flat-model rule, AP-4b's exception. ADR-8: CF-3 in single-player.
- **2026-12-18:** ADR-9 added CO-18. The body was made ahistorical: Δ marks, 0.8.x comparisons, amendment notes and the owner-decision list moved here; Appendix B "Dropped from as-built" became rules in §1, CT-2 and SB-14.
- **2026-12-18:** §16, the open-questions list, added.
- **2026-12-18:** §1, the Bar glossary entry and AP-7 say that ingots and bricks draw as the same cuboid, differing only in base texture.
