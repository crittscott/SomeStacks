# ADR-9: Packages, scoped state, commands and the stack block

## 1. What this ADR decides

This ADR decides four things that ADR-1 to ADR-8 leave open:

- **Structure:** packages, governing classes, what each may import, which object holds each scope's state, the shims' names and order, what is registered and where, and words that would otherwise mean two things.
- **The stack block's answers to vanilla** (AR-18).
- **Commands** (PRD CO-1, CO-2, CO-15).
- **The saved stack mode** (PRD CT-6).

It decides these PRD ids: ST-6 (§11.5), CT-6 (§12), SG-4 (§11.6), SB-5 and SB-6 (§11.1 rows 1 to 3 and 15), BR-7's shapes (§11.1), SB-4 (§11.1 rows 14 and 19 to 22), SB-7's mirroring (§11.7), CO-1 and CO-2 (§10.2), CO-15 (§10.3), and the commands of CO-3 and CO-7 to CO-10 (§10.1).

Programming questions are decided here (GV-3, GV-5). Platform facts come from the survey only. What 0.8.x does is in the 0.8.x column of §11.1. Where nothing else decides, the question goes to GV-5's tiers: a writer decides one of a kind that §16 or the architecture document's §10 lists, the same on every loader and version, and records it in that register; any other goes to the owner. Do not read 0.8.x's code to decide it.

## 2. Decision in brief

1. **Packages:** `command` (the `/ss` server commands and galleries), `setaside` (the set-aside list) and `scope` (the holder of scoped state), besides those of ADR-2 §5. The client commands and the renderers go in `client/appearance`.
2. **Every package's governing class is named for its concept** (DS-2). Where that word is also a Minecraft or Java class the package imports beside it, the name starts with `Stack`, as `StackBlock` does: `Gesture`, `ClickOutcome`, `Network`, `StackType`, `Saving`, `StackCommand`, `Scope`.
3. **Another package reaches a part through the governing class.** Four kinds of class are public besides governing classes: Minecraft subclasses, interfaces implemented outside their package with the message classes, the classes of `platform`, and value types that a governing class's methods take or return.
4. **One class, `Scope`, holds the state of every AR-13 scope** (server, level, connection, client session, the player's game), by keys each package declares. There are nine static fields (§6.3).
5. **`command`, not `policy`, finishes a settings reload; `pile` runs the set-aside write** for moves into and out of blocks. No dependency cycle exists.
6. **Shim names, the order of the block superclasses and the client shims** are fixed (§7).
7. **Registration:** three blocks and three block-entity types with the ids 0.8.x saved, all from one block class and one block-entity class; two renderer classes for three registrations; ten sounds; one item tag; one key mapping; one `/ss` root on each side.
8. **Stack blocks answer vanilla as 0.8.x does,** the same on every loader and version, except: no stack is replaced by a fluid from a bucket, so lava can't burn a stack's items; neighbours are told when contents change a shape; Singles and Bar always pass light and shade as Storage does; the face a click reports is the slot's; and on 26.3 a block tag makes Storage behave as in earlier versions. Pathfinding keeps 0.8.x's answer, which already does what PRD SB-5 asks (PF-278).
9. **The mode the player chose is saved** in `config/somestacks/stack_mode.json` (PRD CT-6), and kept when a server moves the player to another mode.
10. **The sample check ships in the released mod:** `/ss samples`, for operators of level 4, loads the sample of each old saved form and settings file and prints what came out (§10.4). It is AR-16's one exception. Do not make a separate developer build: two builds confuse.

**Example.** A player on Fabric 26.3 extracts the top item of a Singles block that a torch is attached to. `Gesture` calls the extract operation in `pile`. The publish step sends the new look and, because the set of occupied slots changed, tells the neighbours (§11.4). The torch is asked again whether the face still holds it (PF-72), and falls off if it does not. A zombie nearby treats the block as it treats a slab: not a place to stand in, but a top to walk onto, at the height of its collision shape (§11.3). Had the player poured lava into the block's space, the block would have refused it (§11.2).

### Glossary

Earlier ADRs' terms keep their meaning; §9 fixes the one meaning of words that could mean two things.

- **0.8.x** — the last released versions of the mod (PRD glossary).
- **Governing class** — the class that carries a package's concept name and is its face to other packages (principles DS-2).
- **Part** — any other class of a package (DS-2).
- **Value type** — a record, an enum, or an object another package keeps and passes back to a governing class, with no method of its own that another package calls.
- **Scope** — one of AR-13's lifetimes: the game instance, the player's game while it runs, a server, a level, a player connection, a client session. (A loaded pile and the reload generations are AR-13 scopes too; their state is held by the pile, or replaced at the reload, and needs no holder.)
- **`Scope`** — the class that holds the state of one running scope, as values found by key.
- **Key** — a constant that a package declares to keep one value in a `Scope`, and which says how to make the value.
- **Shim chain** — the line of superclasses from Minecraft's `Block` (or `BlockEntity`) to the core's class, one superclass per version shim (ADR-1 §6).
- **Occupied slots** — the slots of a block that hold an item or bar.
- **Shape from contents** — a block's collision and outline shape worked out from its occupied slots; Singles and Bar have one, Storage has none (it is always a full cube).
- **Fluid replacement** — a bucket or dispenser destroying a block to put a fluid in its place (PF-70).
- **Click outcome** — what the gesture table names for a click: a gesture, "ordinary" (vanilla handles it), or "nothing" (consumed, no effect).
- **Gate** — who may run a command (PRD §13's table column).
- **Gallery queue** — the galleries a server is building or will build, in order.
- **Sample check** — the command `/ss samples`, which loads the sample of each old saved form and old settings file, packed in the jar, through the mod's own loading code and prints what came out (§10.4).
- **Draw output** — what items and geometry are drawn into: a buffer source up to 1.21.8, a submit collector from 1.21.11 (ADR-7 §5).
- **Thread point Tn** — an entry of `architecture.md` §5's list of places where code runs off the game thread.

## 3. Evidence

| Fact | What it requires |
| --- | --- |
| Shape answers are cached per state with an empty level unless the block has `dynamicShape`; `dynamicShape` without `forceSolidOn` makes `isSolid` false (PF-62, PF-64). | Singles and Bar have `dynamicShape`. |
| A bucket or dispenser replaces a block whose `canBeReplaced(state, fluid)` is true, by default any state that is not `isSolid`. The method is public in 1.20.1 and protected from 1.21.1, with the same parameters (PF-70, PF-272). | In 0.8.x lava poured from a bucket into a Singles or Bar block's space destroys it and burns its items. In 0.8.x on Forge 1.20.1 a dispenser ejects a lava bucket aimed at a stack. One public override refuses lava on every version. |
| Slabs, stairs, chests, beds and fences answer `isPathfindable` false and count as blocked; mobs path onto their tops at the height of their collision shape. A block answering true counts as walkable on the floor below, and its own collision shape is not read (PF-278). From 1.20.5 path types are kept per position and emptied only by `sendBlockUpdated` there (PF-279). | Answering false gives the slab behavior PRD SB-5 asks for, on every loader, with no level-aware hook. |
| A block attached to another is asked again only when a neighbour or shape update reaches it (PF-72). | Neighbours are told when contents change a shape. |
| Defaults: skylight passes when the shape is not full and there is no fluid, computed per call in 1.20.1 and 1.21.1 for a `dynamicShape` block and with an empty level from 1.21.4; shade brightness is 0.2 for a full collision shape, else 1.0; sound type `STONE` (PF-274). | Left to the defaults, Singles and Bar dim light by one when waterlogged, and on 1.20.1 and 1.21.1 also when full, and a full one shades its neighbours' corners. |
| 26.3 replaces `blocksMotion` by block tags. A mod's file for `blocks_motion_no_leaves` adds its block to `blocks_motion` and to every tag built from it: suffocation, height maps, fluid flow, lava fire spread, teleport landing, dolphin jumps, ice melting (PF-273). | One 26.3 tag file gives Storage every answer it has up to 26.2. |
| Forge posts `AttachCapabilitiesEvent` for every block entity, but `clearRemoved` does not revive capabilities that `setRemoved` invalidated; a block entity that answers `getCapability` itself before calling `super` is not stopped (PF-275). | On Forge the storage is answered by a small loader subclass (§8). |
| Vanilla unloads server levels only while the server stops (PF-276). | A level's scope ends with its server. |
| `rotate` and `mirror` have the same parameters in every version; public in 1.20.1, protected later (PF-277). | Public overrides in the core; no shim. |
| Structures mirror a block by its `mirror` method and load block-entity data unchanged; only NeoForge from 26.1.2 also gives the block entity the mirror (PF-267). | Mirroring is a turn of `facing`. |
| Commands are registered from vanilla's `Commands` constructor, possibly on a worker thread from 1.21.1 (PF-89); `sendCommands` re-checks each `requires` (PF-236). | The tree building touches no game state (thread point T13). |
| Block ids `storage_stack_block`, `singles_stack_block`, `bar_stack_block` and block-entity ids `stack_be`, `singles_stack_be`, `bar_stack_be` are the same in every saved form (`ADR-6-old-formats.md` §1.2, §5). | The ids stay. |

## 4. Packages, governing classes and parts

### 4.1 Names and visibility

- **A governing class carries its package's concept name** (DS-2). If that word is also a Minecraft or Java class the package imports beside it (`Block`, `Command`), the name starts with `Stack`: `StackBlock`, `StackCommand`.
- **Another package reaches a part through the governing class,** which passes the call on. Where an accepted ADR names the callers of a part (for example ADR-4 §12 for `GestureTable`), that list applies to the governing class's method that passes the call on.
- **Public besides governing classes,** and only these four kinds, each listed in the architecture document's package table:
  1. Minecraft subclasses that platform or client code constructs or registers: `StackBlock`, `StackBlockEntity`, `StackRenderer`, `BarRenderer`.
  2. Interfaces implemented outside their package (`Platform`, `Message`, `ClaimMod`, `ClientSide`, `ServerSender`), and the message classes `network` registers (`SharedPolicy`, `ClickState`).
  3. The classes of `platform` (§4.2).
  4. Value types that a governing class's methods take or return. Known now: `Change` and its saved point, which loader code opens, keeps and passes back to commit or discard (ADR-2 §5, §6); the operations' result with its reason; `ClickOutcome` and `StackMode`, which `ClientClick` receives and keeps (ADR-4 §6); the slot position of `contents`.

### 4.2 The core packages

| Package | Governing class | Parts | Source |
| --- | --- | --- | --- |
| `contents` | `Contents` | slot positions | ADR-2 |
| `actor` | `Actor` | — | ADR-2, ADR-3 |
| `scope` | `Scope` | — (`Scope.Key` is nested) | §6 |
| `platform` | `Platform` | `Message`, `SafeFile`, `Texts` (the English texts) | ADR-1, ADR-5, ADR-8 |
| `stacktype` | `StackType` (the type definition) | `StorageType`, `SinglesType`, `BarType`; the slot spaces | ADR-2 §5, ADR-4 §9 |
| `policy` | `Policy` | `PolicyFiles`, `OldPolicy`, `SharedPolicy` | ADR-8 |
| `protection` | `Protection` | `ClaimMod`, the refusal table | ADR-3 |
| `saving` | `Saving` (the saved form of a block, both ways) | `SavedStack`, `SavedItem`, `OldForms` | ADR-6 |
| `setaside` | `SetAside` (the list, its file, its entries) | — | ADR-6 §7 |
| `pile` | `Pile` | `StackBlockEntity`, `Change`, the operations, their result, the publish step, the level's lists, the automation view, `Look`, the routine for adding a block | ADR-2, ADR-3, ADR-5 |
| `gesture` | `Gesture` | `GestureTable`, `ClickOutcome`, `ClickState`, `StackMode` | ADR-4 |
| `block` | `StackBlock` | — | ADR-4 §9 |
| `network` | `Network` | `ProtocolCheck`, the protocol version, `ClientSide` | ADR-5 |
| `command` | `StackCommand` (the server `/ss` tree) | `Help`, `Gallery`, `Samples` | §10 |

- **`platform` is what the core gets from the platform it runs on** (DS-4): `Platform` gives the loader's calls; `SafeFile` is the only way the core touches the disk; `Texts` holds the texts shipped in the jar, read once; `Message` is the form in which the loader carries data between the sides. Each is named for what it is.
- **`Policy`** is the value ADR-8 describes and the package's face: its static methods (start, reload, edit a list, the policy in use) pass the work to `PolicyFiles`. Static methods hold no state.
- **`setaside` is its own package** because `pile` and `command` both use the list.
- Neither `gesture` nor `block` uses `saving` or `setaside`.

### 4.3 The client tree

| Package | Governing class | Parts |
| --- | --- | --- |
| `client/policy` | `ClientPolicy` | — |
| `client/gesture` | `ClientClick` | the key mapping, the mode file (§12) |
| `client/network` | `ClientNetwork` (implements `ClientSide`) | `ServerSender` |
| `client/appearance` | `Appearance` | `StackDrawing`, `FlatArt`, `BarDrawing`, `StackRenderer`, `BarRenderer`, `ClientCommand` (`/ss item`, `/ss write`), ADR-8 §6's file handling |

- The renderers are in `appearance` because they call `StackDrawing` and `BarDrawing`, which then stay package-private.
- `ClientCommand` is in `appearance` because both its commands only call `appearance`. It holds the root's name `ss` as its own constant. The package then has seven classes and the file handling, within DS-5's eight.

### 4.4 The set-aside write

ADR-6 §7's write moves entries out of blocks and items into blocks, which only `pile` may do.

- **`pile` runs the write** from the server's end-of-tick hook (PF-133), at most once a second as ADR-6 §7 says, and when the server is stopping: steps 1 and 4 (check each move with a discarded change; make the moves) are in `pile`; steps 2 and 3 (change the list; write the file) are `SetAside` calls made between them.
- **When a block holding unread entries is removed,** the write runs at once, inside the removal callback, for that block's own entries only: they go onto the list, the file is written, and the block gives them up. Returns into other blocks wait for the next end-of-tick write (ADR-2 §8: no other block is edited from a removal callback).
- **A hand-out to a player** (`/ss recovered give`) moves nothing into or out of a block, so `SetAside` runs it alone, with its own write. `command` first checks the `disable_*` lists of `Policy` and warns, as CO-17 asks, since `setaside` doesn't use `policy`.
- `setaside` uses `saving` to read an entry's raw data. It does not use `pile`.

### 4.5 Finishing a settings read

ADR-8 §4's reading step 6 also empties `Protection`'s tables, sends changed values to players and sends the command tree again. `policy` may use neither `protection` nor `network`. So:

- `PolicyFiles` makes the new policy, logs it and puts it in place, and returns the old and the new policy.
- The caller finishes the step: `command` after `/ss reload`, `/ss deny` and `/ss gen`; loader code at the start, where no table and no player exists yet.
- `command` therefore uses `protection` (only to empty the refusal tables; ADR-3 §13) and `network`.

## 5. Allowed dependencies (DS-6)

| Package | May use |
| --- | --- |
| `contents`, `actor`, `scope` | — |
| `platform` | `actor` |
| `stacktype` | `contents` |
| `policy`, `protection` | `actor`, `platform` |
| `saving` | `contents`, `actor`, `stacktype`, `platform` |
| `setaside` | `saving` and what it may use |
| `pile` | `contents`, `actor`, `platform`, `stacktype`, `policy`, `protection`, `saving`, `setaside` |
| `gesture` | `contents`, `actor`, `platform`, `stacktype`, `policy`, `pile` |
| `block` | `gesture` and what it may use |
| `network` | `platform`, `policy`, `gesture` |
| `command` | every core package except `block` and `gesture` |
| `client/policy` | `policy`, `platform` |
| `client/network` | `network`, `platform`, `policy`, `client/policy` |
| `client/gesture` | `contents`, `platform`, `stacktype`, `pile`, `gesture`, `client/policy`, `client/network` |
| `client/appearance` | `contents`, `platform`, `stacktype`, `pile`, `client/policy` |
| loader code, loader shims | the core, its client tree on the client, the core shims |

- **Every package may use `scope`,** and every core and client package may use any core shim; client packages may also use the client shims (§7.3). A shim uses only the shim it extends (§7.2); `capture` uses `itemrender`, and `itemrender`, `capture` and `blockentityrenderer` use `drawoutput` (ADR-7 §5).
- Common code reaches client code only through `ClientSide` (ADR-5 §8).
- Loader code gives each type definition its registered block and block-entity type (ADR-4 §9); `stacktype` imports nothing for that.
- **Cycle check.** In the order `contents`, `actor`, `scope` → `platform` → `stacktype` → `policy`, `protection` → `saving` → `setaside` → `pile` → `gesture` → `block`, `network` → `command` → `client/policy` → `client/network` → `client/gesture`, `client/appearance`, every allowed import points to an earlier package.

## 6. Who holds each scope's state, and the static list

### 6.1 The holder

One holder, `Scope`, in a package below all others, holds each scope's values, found by keys each package declares. Any package can reach its own state from a level, a server, a player or the client, and nothing imports upward. One class starts and ends every scope.

- Do not give each scope a holder class with a field for each piece of state: the holder would import every package whose state it holds, while those packages reach their state from it (Minecraft calls the block entity in `pile` with only a `Level`), which is an import cycle.
- Do not give each package a static field for its own state: many static fields, each with its own clearing code, cause the lifetime bugs AR-13 exists to prevent.

**`Scope`.**

- A `Scope` holds values by key. `Scope.Key<T>` is a `static final` constant a package declares, with the function that makes the value. Each key gets a number when it is made, and a `Scope` keeps its values in an array by that number, so a lookup is one array read. A value is made the first time its scope is asked for it.
- When a scope ends, its values are dropped; a value that holds a thread is closed first. Work due at a server stop (ADR-2 §7, ADR-6 §7) is done in the stopping event, before the scope ends.
- `Scope` is used only on the game thread of its own side (AR-11). Its static fields are private; it is reached only through the lookups below.

| Scope | Starts | Ends | Found from |
| --- | --- | --- | --- |
| server | Forge and NeoForge `ServerAboutToStartEvent`, Fabric `SERVER_STARTING` (PF-224) | the server-stopped event | `MinecraftServer`, a `ServerLevel`, a `ServerPlayer` |
| level | the first lookup, keyed by dimension | with its server (vanilla unloads levels only while stopping, PF-276) | a `ServerLevel` |
| connection | the join event (PF-237), or the first lookup | the leave event, or with its server | the player's UUID, from a `ServerPlayer`; respawning makes a new `ServerPlayer`, but the UUID stays the same from join to leave (PF-281) |
| client session | the client's join (ADR-5 §6) | the client's leave (thread point T6) | the client level that client loader code registered at the join and at each level change, or the client |
| player's game | client start | never; the game closes | the client |

- **Lookups take the game object.** A `ServerLevel` of the current server gives its level scope. The client level that client loader code registered with `Scope` at the join and at each level change gives the client session's scope; `Scope` compares the object, so it needs no client class. Any other level has no scope; such a level is a mod's preview or schematic. Then the entering list (ADR-2 §4) is not kept and the renderer draws nothing for that block. A `ServerLevel` or `MinecraftServer` of a server other than the current one can only come from a bug in the mod, so that lookup throws (AR-15).
- **A stand-in player (ADR-3 §5) has no connection scope.** It sends no clicks.
- **The renderer takes the rebuild queue from the client session's scope once per frame,** at the frame-start event (ADR-7 §5), not once per block.

### 6.2 Where each piece of state lives

| State (ADR) | Scope | Key declared in |
| --- | --- | --- |
| the policy in use and whether its file could be read (ADR-8 §7) | server | `policy` |
| the set-aside list, moves waiting, time of the last write (ADR-6 §7, §9) | server | `setaside` |
| the gallery queue (§10) | server | `command` |
| positions that have entered; positions to publish (ADR-2 §4) | level | `pile` |
| the refusal table; the stand-in player (ADR-3 §5, §7) | level | `protection` |
| `ClickState` held, time of the last rotation sound (ADR-4 §8) | connection | `gesture` |
| `ClientPolicy`'s values (ADR-5 §9) | client session | `client/policy` |
| the press and what was last sent (ADR-4 §6) | client session | `client/gesture` |
| the rebuild queue; flat art, failure marks, tried stacks (ADR-7 §5) | client session (flat art and marks also emptied at each reload) | `client/appearance` |
| profiles, Bar sprites and tints (ADR-7 §5) | player's game, replaced at each resource reload | `client/appearance` |
| the mode the player chose (§12) | player's game | `client/gesture` |
| the mode in use, when CT-4 moved it (§12) | client session | `client/gesture` |
| `/ss item` entries, first-load flag, `/ss write` running (ADR-8 §7) | player's game | `client/appearance` |
| the background thread for the player's files (ADR-8 §6) | player's game; made at first use | `platform` (`SafeFile`) |
| the collision and outline shape last worked out (§11.4) | each block entity, server and client copies | — (a field of `StackBlockEntity`) |
| claim mods already named in the server log; the notices for operators, also given to an operator who joins later (ADR-3 §7) | server | `protection` |
| items already named in the server log because their data couldn't be written into a look (ADR-5 §5) | server | `pile` |
| positions already named in the client log because a look couldn't be read (ADR-5 §5) | client session | `pile` |
| a failed write of the set-aside file already logged, until a write succeeds (ADR-6 §7) | server | `setaside` |
| a failed write of a last good copy already logged (ADR-8 §4 step 5) | server | `policy` |
| the overrides from `item_overrides.json` (ADR-8 §7) | player's game, replaced at each resource reload | `client/appearance` |

### 6.3 The static list (AR-13)

These are the only static mutable fields besides registration objects:

| Field | Scope | Why static |
| --- | --- | --- |
| resource generation counter | client, raised at each resource reload | ADR-7 §5 |
| profile generation counter | client, raised at each profile change | ADR-7 §5 |
| the registered `ClientSide` | game instance; set once at client start | ADR-5 §9 |
| the `Platform` instance | game instance; set once at start | a Minecraft callback has no other way to reach loader code |
| the English texts (`Texts`) | game instance; read once at start, never changed | the same |
| the current server `Scope` | set at server start, cleared at server stopped | Minecraft calls the block and block entity with only a level |
| the current client-session `Scope` | set at the client's join, cleared at its leave | the same, on the client |
| the player's-game `Scope` | set once at client start | the same, for state that outlives a session |
| the next key number (an `AtomicInteger`, only raised) | game instance | each key is numbered when its class is loaded, which can happen on any thread |

- **Registration objects** are exempt (AR-13). The type definitions' references to their block and block-entity type are registration objects.
- **The claim-mod list** is not static: `Platform` returns it (ADR-3 §10).
- **AR-11 in single-player:** the server scope and the client-session scope are different objects, and a lookup gives each side only its own.

### 6.4 Building the command tree off the game thread

From 1.21.1 vanilla may build its command tree, and with it the mod's `/ss` tree, on a worker thread (PF-89). Building the tree reads no game state and no `Scope`; each command's `requires` and its execution run on the server thread later (PF-236). This is thread point T13.

## 7. Shims

### 7.1 Names of the core's non-client shims

| Shim (ADR-1 §6 description) | Package | Variants begin at |
| --- | --- | --- |
| Saved data, also the update tag | `blockentitydata` | 1.20.1, 1.21.1, 1.21.8 |
| Item data | `itemdata` | 1.20.1, 1.21.1 |
| Block use | `blockuse` | 1.20.1, 1.21.1, 1.21.4 |
| Block shape update | `blockupdate` | 1.20.1, 1.21.4 |
| Block light | `blocklight` | 1.20.1, 1.21.4, 26.1 |
| Block removal | `blockremoval` | 1.20.1, 1.21.1, 1.21.8 |
| Block comparator | `blockcomparator` | 1.20.1, 1.21.11 |
| Block construction | `blockconstruction` | 1.20.1, 1.21.4, 26.2, 26.3 |
| Pathfinding (`isPathfindable`, §11.3) | `pathfinding` | 1.20.1, 1.21.1 |
| Identifiers and registry lookup | `identifier` | 1.20.1, 1.21.1, 1.21.4, 1.21.11 |
| Permissions | `permission` | 1.20.1, 1.21.11 |
| Player messages (text above the hotbar) | `overlay` | 1.20.1, 26.1 |
| Item drops to a player | `playerdrop` | 1.20.1, 26.3 |
| Advancement triggers | `trigger` | 1.20.1, 1.21.11, 26.2 |
| Payload form | `payload` | 1.20.1, 1.21.1 |

- **The update tag** (a registries parameter from 1.21.1, PF-26) is in `blockentitydata`: both are the block entity's data in Minecraft's form, with variants at the same versions.
- **Pathfinding** has its own shim, because `isPathfindable` loses its level and position at 1.21.1 (PF-71) and is a callback in the block's shim chain.
- `canBeReplaced(state, fluid)`, `rotate` and `mirror` need no shim: a public override compiles in every version (PF-272, PF-277).

### 7.2 The shim chains

**Block:** `Block` → `blockconstruction` → `blocklight` → `blockupdate` → `blockuse` → `blockremoval` → `blockcomparator` → `pathfinding` → `StackBlock`.

**Block entity:** `BlockEntity` → `blockentitydata` → `blockremoval` (its block-entity superclass) → `StackBlockEntity`.

- Each superclass's constructor passes the properties (or the block entity's type, position and state) on. Only `blockconstruction`'s differs (a registry key from 1.21.4, PF-88), so it is next to Minecraft's class. The order of the others is fixed only so that it is written down: none calls another.
- `blockremoval` has a superclass in each chain. Before 1.21.8 the block-entity one only passes the constructor on; from 1.21.8 it carries `preRemoveSideEffects` (ADR-2 §8, PF-24).

### 7.3 The client shims

| Shim | Variants begin at | Holds | PF |
| --- | --- | --- | --- |
| `itemrender` | A 1.20.1, B1 1.21.4, B2 1.21.8, C 1.21.11, D 26.1 | as ADR-7 §5 | PF-93 to PF-97 |
| `capture` | 1.20.1, 1.21.1, 1.21.8, 1.21.11, 26.1, 26.3 | as ADR-7 §5 | PF-194 |
| `drawoutput` | 1.20.1, 1.21.1, 1.21.11 | as ADR-7 §5 | PF-194 |
| `blockentityrenderer` | 1.20.1, 1.21.8, 1.21.11, 26.1 | as ADR-1 §7, ADR-7 §5 | PF-195 |
| `keymapping` | 1.20.1, 1.21.11, 26.3 | making the key mapping: category, key type, key number | PF-190 |
| `reloadlistener` | 1.20.1, 1.21.4, 1.21.11 | the superclass of the one reload listener | PF-193 |
| `texture` | 1.20.1, 1.21.4, 1.21.11, 26.1 | reading a pixel, colour channels, finding the block atlas | PF-196 |
| `clienttext` | 1.20.1, 26.1 | the client's own text, in chat (client commands' replies, `/ss write` progress) and above the hotbar (CT-3; PF-286) | PF-192 |

- **Loader client shims** in each loader's tree carry what PF-198 lists: Fabric's payload receivers (1.21.1), reload-listener registration (1.21.11, 26.1), client command registration (26.1) and key-mapping registration (26.1), and Forge's and NeoForge's equivalents where their names change.

## 8. Registration

| What | How many | Declared in | Registered by |
| --- | --- | --- | --- |
| Blocks | 3, all `StackBlock`: `storage_stack_block`, `singles_stack_block`, `bar_stack_block` | each `StackType` names its ids | loader code, package `block` (a loader shim where the call changes, PF-86, PF-87) |
| Block-entity types | 3, all `StackBlockEntity` (on Forge, its loader subclass): `stack_be`, `singles_stack_be`, `bar_stack_be` | the same | the same |
| Item storage | one per block-entity type | — | loader code, package `pile`: NeoForge `RegisterCapabilitiesEvent`, Fabric `ItemStorage.SIDED` (PF-269); Forge, the subclass below |
| Renderers | 2 classes, 3 registrations: `StackRenderer` for Storage and Singles, `BarRenderer` for Bar | `client/appearance` | loader client code (PF-91) |
| Sounds | 10, the ids of PRD AP-6 | each `StackType` names its sounds | loader code, package `block` |
| Item tag | `somestacks:bars` (a data file; its key in `StackType`) | `stacktype` | not registered (PF-86) |
| Block tag | 26.3 only: `data/minecraft/tags/block/blocks_motion_no_leaves.json` naming `storage_stack_block` (PF-273) | resources, a 26.3 variant (ADR-1 §8) | not registered |
| Key mapping | 1, the Stack Modifier (`V`); from 1.21.11 its category | `client/gesture` | loader client code (PF-90) |
| Commands | one server root `ss`, one client root `ss` | `command`, `client/appearance` | loader code, packages `command` and `client/appearance` (PF-89, PF-198) |
| Payload types, reload listener | as ADR-5 and ADR-7 | | loader code |

- **The ids are the ones 0.8.x saved,** because saved chunks name them. `be` in three ids is saved data, not a word of the code (VO-5 is about code names).
- **Forge's item storage** is answered by `ForgeStackBlockEntity`, a subclass of `StackBlockEntity` in Forge's loader code. It answers `getCapability` before calling `super`; it invalidates its `LazyOptional` in `invalidateCaps`, makes a new one in `reviveCaps` or on `clearRemoved`, and answers nothing while the block entity is removed (PF-269, PF-275), so a pipe that kept the old one can't insert into a removed block. `StackBlock` makes its block entity through the block-entity type registered for its type (ADR-4 §9), never with `new StackBlockEntity`, so Forge gets the subclass. Do not use an attached capability: `setRemoved` turns it off and `clearRemoved` doesn't turn it on again (PF-275). The subclass holds no behavior (AR-8), so AR-5's one block-entity class still holds for every type; it is a public Minecraft subclass of loader code, listed in the architecture document.

## 9. Words

| Word | Meaning |
| --- | --- |
| message | Only ADR-5's message (`Message`). Text above the hotbar is **overlay text** (shim `overlay`); text in the player's own chat is **chat text** (shim `clienttext`); what the server sends players to read is **text** (`Texts`). |
| platform | In code, only the `Platform` interface and its package. In documents, "a platform" may also mean a Minecraft version with a loader, as PRD Appendix A uses it. |
| gesture | ADR-2's meaning: a player's click the mod handles. The gesture table's answer is a **click outcome** (`ClickOutcome`). |
| actor | ADR-3 §5's four kinds: a player, the automation identity, an operator's command, returning set-aside items. |
| clear, arrange | Operation verbs in VO-2's list. "Clear" is the PRD's own word (SB-14). "Arrange" is the mod's own name for doing the PRD's join, split, settle, compact and topple together (ADR-2 §5); those five keep their own verbs. |
| entry | Only the saved data of one slot (ADR-6). An element of the set-aside list is a **set-aside entry**; ADR-7 §4.2's per-stack entry is a **drawn item**; a line of an override file is an **override** (PRD §14.1). |
| record | A **pending record**: a pending block's contents, rotation and actor (ADR-2 §4, §7). ADR-7 §4.2's records are **slot records** and **bar records**. |
| target | Only what a click points at (ADR-4). What items are drawn into is the **draw output** (shim `drawoutput`), and the trial draws into "an output that keeps nothing". |
| drawing | Only the kept data of a block (ADR-7 §2). The shim that calls Minecraft's `ItemRenderer` is `itemrender`. |
| capture | Recording the quads vanilla draws for an item, and measuring them. |
| role words | `Table`, `Check`, `Sender`, `Side` and `Files` are role words in VO-4's list. A table maps inputs to an answer; a check refuses what does not match; a sender sends to the other side; a side is the route from common to client code; files are the reading and writing of one concept's files. |
| other words | scope, key, value type, click outcome, gate, gallery queue, occupied slots, shape from contents, draw output, sample check: the glossary of §2, also in the architecture document's §4. |

## 10. Commands (PRD CO-1, CO-2, CO-15)

### 10.1 The trees

- **One root, `ss`, on both sides.** The server tree (`StackCommand`) holds `help`, `gallery`, `bargallery`, `gen`, `deny`, `reload`, `recovered` and `samples`; the client tree (`ClientCommand`) holds `item` and `write`.
- **Gates** (PRD §13): `reload`, `gen`, `deny` and `recovered` need permission level 2; galleries need a player, `render_gallery.enabled` and the configured level (never below 2), re-checked when the tree is sent again (CO-13, PF-236); `samples` needs permission level 4, fixed, not a setting (§10.4); `help` and the client commands have none. Checked through the `permission` shim (PF-237).
- **What each calls:** `reload`, `gen` and `deny` call `Policy`, then finish the read (§4.5); `recovered list` calls `SetAside`; `recovered give` checks the policy and warns, then calls `SetAside`'s hand-out (§4.4); galleries call `pile`'s place operation with the operator actor (ADR-3 §5); `samples` calls the loading methods of `Saving` and `Policy` (§10.4).
- Building the trees reads no game state (§6.4).

### 10.2 Help (CO-1, CO-2)

- `Help` holds one entry for each subcommand of both trees, `item` and `write` included: its usage, a one-line explanation and its gate.
- **Usages and explanations are texts like any other the server sends:** a translation key with its English version from `Texts` (ADR-5 §4), so a player with an older mod sees a sentence.
- `/ss help` lists every entry. An entry whose gate the player does not pass is marked with that gate ("operators only", "players only", "galleries are off"). `/ss help <command>` shows one entry in full.

### 10.3 Galleries (CO-7, CO-8, CO-15)

- **Layout:** from the direction the player faces, rounded to the nearest of the four. Row *k* (0 for the first namespace in alphabetical order) begins one block ahead of the player and *k* blocks further ahead, and runs to the player's left, one stack per block. `items` makes one row, sorted by mod, then name. Each stack stands on a sandstone block and holds one layer: 9 items in Storage, 8 bars in Bar, in settlement order (SG-3). A namespace or item that is disabled or unusable is skipped and reported; naming one unusable namespace fails before anything is queued.
- **The gallery joins the server's gallery queue;** one is worked on at a time, in order, at the end of each server tick after the levels' publish steps (PF-133).
- **First it checks the area:** the positions of the stacks and of their floor blocks, `placements_per_tick` positions a tick, read with `getChunkNow`, which never loads a chunk (PF-145); `getBlockState` would load or generate it, holding up the server thread (PF-283). Then it reports the two corners and the number of stacks. A chunk the area reaches that isn't loaded is loaded by reading a block there, which loads or generates it on the server thread (PF-283), at most one chunk a tick, as part of the spread-out work. If any position is not air and the command did not end in `confirm`, the gallery is dropped from the queue and the report says to add `confirm`.
- **Then it builds,** at most `placements_per_tick` blocks a tick, a floor block and a stack each counting as one (CF-2). Each stack is the place operation for the operator actor (ADR-2 §5): it sets the sandstone block below, places the empty stack, checks that it is there, commits the contents and tells the neighbours. A stack whose floor was set in one tick is placed first in the next. It is exempt from protection and maximum height, not from build height and the world border (ADR-3 §5).
- **At each placement, the position is checked again.** A position whose stack space or floor holds a block entity is skipped, with or without `confirm`: most vanilla containers replaced by `setBlock` drop their contents, but shulker boxes never do (PF-282), so a gallery never overwrites a block entity (QA-5). Without `confirm`, a position that is no longer air is skipped too. A position in a chunk that has unloaded since the check is loaded again as in the check, at most one chunk a tick. Each skip is counted and reported. Other blocks are replaced only with `confirm`.
- **Reports:** after the check (area, count, the entries skipped); every 100 ticks while building (blocks placed of the total); and at the end (placed, skipped, and why). A gallery cut short by the server stopping is logged as partial. If the player who started it has left, the reports go to the log, and the building goes on.

### 10.4 The sample check (ADR-6 §12, ADR-8 §10)

The sample check ships in the released mod. Do not make a separate developer build for it: two builds confuse. It is AR-16's one exception, kept small and for administrators only:

- **Command and gate:** `/ss samples`, on the server, for permission level 4 only (the server console and its owners). The level is fixed, not a setting. `/ss help` lists it with its gate like any other entry (CO-1).
- **Samples:** one sample of each old saved form (ADR-6 §12) and each old settings file (ADR-8 §10), kept in the repository and packed in the jar under `somestacks/samples/`, outside `assets` and `data`, so no resource pack or data pack sees them; they are read from the mod's jar through `Platform`. They are a few small files.
- **What it runs:** only the loading code a world already uses: `Saving` (with `OldForms` and Minecraft's data fixer) for saved forms, and `Policy`'s reading for settings files (`OldPolicy` for the old JSON file). Those methods take the data that was read, so the command needs no method, flag or hook of its own in any other class.
- **What it changes:** nothing. The loaded objects are dropped after printing; it places no block, writes no file, sets nothing aside and changes no policy.
- **Output:** one line per sample to the command's source (loaded, or the error), and the full result of each in the server log, for comparing after a port.
- **Size:** one part, `Samples` in package `command`, under the 200-line size trigger. It runs at once on the server thread, since the samples are few and small.

## 11. The stack block's answers to vanilla (AR-18)

### 11.1 The answers

The PRD decides some rows (marked "PRD"). For the rest, the answer is 0.8.x's, the same on every loader and version. The 0.8.x column is 0.8.3 on 1.20.1, 1.21.1 and 26.3 (completed with PF-274); no loader code of 0.8.x overrides a block query. The core overrides one loader-specific query: Forge's render box on the block entity (ADR-7 §5; row 31), which only Forge calls, so the box is the unit cube on every loader. No other loader-specific query is overridden: light emission, explosion resistance and the push reaction keep the vanilla value, and pathfinding uses only vanilla's `isPathfindable` (§11.3). The list of overrides is in §11.4, and is completed under GV-3's tier (b).

| # | Mechanic (PF) | Type | 0.8.x | Decided | Differs from 0.8.x? |
| --- | --- | --- | --- | --- | --- |
| 1 | Collision: walking, standing (PF-65) | Storage | full cube | full cube | no (PRD SB-5) |
| | | Singles, Bar | the union of the occupied slots' spaces | the same | no (PRD SB-5) |
| | | empty permanent Bar block | (0.8.x has no Bar permanence) | none | PRD BR-7 |
| 2 | Outline and aiming (PF-66) | Storage | full cube | full cube | no |
| | | Singles, Bar | occupied slots' spaces | the same | no (PRD SB-6) |
| | | empty permanent Bar block | — | full cube | PRD BR-7 |
| 3 | Face reported for a click (interaction shape, PF-66) | Singles, Bar | the block's outer face | the face of the slot space hit, which ADR-4 §8 reads; vanilla items used on a stack see the same face | yes |
| 4 | Third-person camera (visual shape, PF-66) | Storage | full cube | full cube | no |
| | | Singles, Bar | none: the camera passes through | the same | no |
| 5 | Line of sight, explosion exposure (PF-66) | all | follows row 1 | the same | no |
| 6 | Cached answers (PF-62, PF-64) | Storage | cached as a full cube; `isSolid` | the same | no |
| | | Singles, Bar | `dynamicShape`; not `isSolid` | the same | no |
| 7 | Light given off (PF-67) | all | the `light` property from contents | the same | no (PRD SB-3) |
| 8 | Light and skylight passing (PF-67, PF-274) | Storage | passes both | the same | no |
| | | Singles, Bar | passes both, except: dims by one when waterlogged; on 1.20.1 and 1.21.1 also when full | passes both, always | yes |
| 9 | Shading of neighbours' corners (PF-274) | Storage | none (1.0) | the same | no |
| | | Singles, Bar | none, except a full block shades them (0.2) | none, always | yes |
| 10 | Hiding neighbours' faces (PF-67) | all | hides nothing (`noOcclusion`) | the same | no |
| 11 | Suffocation and view blocking (PF-68, PF-273) | Storage | yes up to 26.2; no on 26.3 | yes on every version (26.3: the tag file of §8) | yes, 26.3 |
| | | Singles, Bar | never | never | no (PRD SB-5) |
| 12 | Flowing water and lava (PF-69) | all | waterloggable; lava neither enters nor destroys | the same | no (PRD SB-2) |
| 13 | Pouring a bucket or dispensing into the block's space (PF-70, PF-272) | Storage | water waterlogs it; lava is refused | the same | no |
| | | Singles, Bar | water waterlogs it; **lava from a bucket destroys the block, and its items fall into the lava** | water waterlogs it; lava is refused | **yes** |
| | | Singles, Bar, Forge 1.20.1, by a dispenser | water waterlogs it; lava is refused and the dispenser ejects the bucket | the same | no |
| 14 | Fire (PF-69) | all | not flammable | the same | no (PRD SB-4) |
| 15 | Pathfinding (PF-71, PF-278, PF-279) | Storage | not passable | the same | no |
| | | Singles, Bar | never passable, empty or not; as for any block answering so, mobs path onto the top of its collision shape (PF-278) | the same: judged as vanilla judges slabs and stairs | no (PRD SB-5) |
| 16 | Blocks placed on or against it (PF-72) | Storage | every face holds torches, ladders, levers; banners, signs, cakes, paintings and frames attach | the same | no |
| | | Singles, Bar | a face holds what needs it where the occupied slots cover it; banners, signs, cakes, paintings and frames never attach | the same; and a torch on the side of a stack falls off when the items that hold it are taken | yes (§11.4) |
| 17 | Redstone (PF-73) | all | gives no power | the same | no |
| | | Storage | conducts | the same | no |
| | | Singles, Bar | conducts while the occupied slots fill the cube | the same; redstone beside it notices when that changes | yes (§11.4) |
| 18 | Comparators (PF-73) | all | the whole pile's reading | the same | no (PRD CM-1 to CM-3) |
| 19 | Pistons (PF-58, PF-74) | all | the piston stops (`BLOCK`; 26.3 `IMMOVEABLE`) | the same | no (PRD SB-4) |
| 20 | Explosions (PF-57, PF-75) | all | resistance 6.0; the block goes, its contents drop as a chest's; bars above topple | the same | no (PRD SB-4, SB-11) |
| 21 | Breaking by hand (PF-52, PF-62) | all | hardness 0.5; no preferred tool; contents drop; no block item; no loot table | the same | no (PRD SB-1, SB-4) |
| 22 | Mobs that take or destroy blocks (PF-60) | all | endermen can't take them; a wither or dragon removing one drops its contents | the same | no (PRD SB-4) |
| 23 | Height maps: where rain and snow stop (PF-76, PF-273) | Storage | counts up to 26.2; not on 26.3 | counts on every version (26.3: the tag file) | yes, 26.3 |
| | | Singles, Bar | never | the same | no |
| 24 | Mobs spawning on top (PF-76) | all | where the top face is fully covered and the block's light is below 14 | the same | no |
| 25 | Mobs spawning inside (PF-76) | Singles, Bar | allowed in a block whose shape is not a full cube and holds no water | the same | no |
| 26 | Replaced by a placement (PF-37) | all | never: not replaceable | the same | no |
| 27 | Survival and shape updates (PF-63) | all | always survives | the same | no (PRD SB-11) |
| 28 | Random ticks, ticking block entity (PF-62) | all | none | the same | no (AR-14) |
| 29 | Map colour (PF-62) | Storage, Bar / Singles | metal / wood | the same | no |
| 30 | Sound type for breaking and stepping (PF-274) | all | stone (not set) | the same | no |
| 31 | Chunk meshing and the renderer's box (PF-102 to PF-105) | all | nothing in chunk meshes; drawn by the block-entity renderer; render box the unit cube | the same | no (ADR-7) |
| 32 | Pick block (middle click) | all | nothing is picked: no block item | the same | no |
| 33 | Mirroring by a structure (PF-267) | Storage, Singles | `facing` turned, as vanilla does for directional blocks; slots and item turns follow | the same | no |
| | | Bar | not changed (0.8.x's Bar has no `facing`) | as Storage and Singles | PRD SB-7 |

### 11.2 Fluid replacement (row 13)

- **Decided:** every stack answers "no" to `canBeReplaced(state, fluid)`, with one public override in `StackBlock` (PF-272: public in 1.20.1, protected later). Water still enters, because a stack is a waterloggable block that accepts water (PF-70). Lava is refused.
- **Why:** in 0.8.x lava poured from a bucket into a Singles or Bar block's space destroys it, and its items fall into the lava (PF-70). That loses items (QA-5). Storage already refuses, because it is `isSolid`. Do not make Singles and Bar `isSolid` (`forceSolidOn`) to refuse lava: that would also change rows 11, 16 and 23.
- **After a refusal** a player's bucket keeps its lava and the use fails, and a dispenser throws the full bucket out (PF-280). Nothing is lost.
- **Other mods:** Forge's fluid helper, and NeoForge's up to 26.1.1, put a fluid into any block that is not `isSolid`, destroying it with drops, whatever `canBeReplaced` answers (PF-280). A modded pump that uses them can still destroy a Singles or Bar block there. That is the other mod's doing. Do not guard against it: guarding would make partial stacks hold banners, stop rain and suffocate (rows 11, 16, 23). This is QA-5's stated exception.

### 11.3 Pathfinding (row 15)

PRD SB-5 decides the outcome: mobs path over partial stacks as vanilla judges a block with that collision shape, as on slabs and stairs.

- **The answer:** every stack answers `isPathfindable` false for every kind of pathfinding, land, air and water. Vanilla's slabs, stairs, chests, beds and fences answer the same, and mobs path onto their tops at the height of their collision shape, read with the real level (PF-278). So a Singles or Bar block filled three layers high is a rise of 0.75, which a mob jumps, and a ramp of Bar stacks is walked. Storage, a full cube, gets the answer its default already gives.
- **The same on every loader and version.** Forge's and NeoForge's `getBlockPathType` is not overridden, and no Fabric path-type registration is made. The shim `pathfinding` holds only `isPathfindable`, whose parameters change at 1.21.1 (PF-71).
- **Do not add a level-aware path-type hook:** `isPathfindable` false already gives the slab behavior (PF-278).
- **An empty permanent Bar block** (PRD BR-7) has no collision but still answers false, so mobs don't path through it. The answer can't depend on contents, because from 1.21.1 `isPathfindable` gets no level (PF-71). A mob that paths onto it stands where its collision shape is, which is nothing, and drops to the block below.
- **When a shape changes,** nothing more is needed: the answer is always "blocked", and the standing height is read in each search. Mobs already on a path don't look again when only contents change (PF-279).

### 11.4 Shapes, overrides, and updates when a shape changes

- **A slot's shape is its slot space,** not the drawn item, for every type, as ADR-4 §8 aims.
- The type definition answers whether its blocks have a shape from contents (Singles, Bar) and which slot spaces are occupied. `StackBlock` asks the block entity at the position; where there is none (an empty level, PF-62), Singles and Bar answer an empty shape and Storage a full cube. `dynamicShape` is set on Singles and Bar, not on Storage (row 6): type data (AR-5).
- **No interaction shape is given** (row 3), so the face a click reports is that of the slot space hit (PF-66).
- **Light passing, skylight, occlusion and shade** are constants, the same for every state (rows 8 to 10), so no block-state property carries them. `getLightBlock`, `propagatesSkylightDown` and `getShadeBrightness` are overridden to give them (shim `blocklight`), and none reads a shape.
- **Shapes asked from other threads.** A `dynamicShape` block is asked for its shape on the thread that asks (PF-285). Client workers that build chunk sections ask every neighbour's `getShadeBrightness`, whose default reads `getCollisionShape`, with a copied level (the copy of part of a level that the client gives those workers, `RenderChunkRegion`), in every version: thread point T14. On 1.20.1 and 1.21.1 the server light worker and chunk-loading workers ask `getLightBlock` and `propagatesSkylightDown`, whose defaults read `getShape`, with a chunk as the level: thread point T15. The overrides above read no shape, so none of these paths reaches the stack's shape, and no answer of the §11.1 table changes. The shape methods are still safe on any thread, since other mods may ask them from anywhere:
  - The kept shape is one value that never changes, held in a `volatile` field and replaced by one reference write (ADR-2 §4). Any thread may read it.
  - Only the game thread of the block entity's side stores a kept shape. Another thread that finds none works it out from the block entity's `Contents` (a value never modified, read once from its `volatile` field) and its type's data, and returns it without storing it. So a shape worked out from contents that have since been replaced is never kept.
  - Working out a shape touches no `Scope`, no list of the level and no other state that changes. Given a level from which no block entity of ours can be read at the position (an empty level, a chunk without it), it gives the empty-level answer above.
- **The block's overrides.** The core overrides one loader-specific query: Forge's `public AABB getRenderBoundingBox()` on the block entity (ADR-7 §5; row 31), one form in every Forge version, with no variant (PF-287). Only Forge's `LevelRenderer` calls it; NeoForge and Fabric have no such method on the block entity, so there it is never called. The core declares it without `@Override`, since the core compiles against vanilla. The block's overrides known now: `canBeReplaced(state, fluid)`, `isPathfindable`, `rotate`, `mirror`, `getShape`, `getCollisionShape`, the render shape (row 31), `getLightBlock`, `propagatesSkylightDown` and `getShadeBrightness` (shim `blocklight`), `updateShape` (shim `blockupdate`), the comparator calls (shim `blockcomparator`), and the render box. Writers complete the list under GV-3's tier (b), recording each override in the architecture document's §8 with the row it answers.
- **The shape last worked out** is kept on each block entity, server and client copy, and dropped when its contents change or its block state changes (`setBlockState` is called for every property change, PF-128), so rotation and mirroring move it too. The client works it out from the contents it received (ADR-2 §9).
- **Updates when contents change a shape.** When the publish step sends a block's new look (ADR-2 §7 step 9) and its type has a shape from contents, it compares the occupied slots of the contents last sent with the new ones. If they differ, it tells the neighbours with the calls step 5 uses, `updateNeighborsAt` and `updateNeighbourShapes` (PF-148). Attached blocks and redstone then look again (PF-72, PF-73). At most six neighbours per changed block (AR-14). A comparator reached this way reads the same value; CM-3's rule governs only step 10's comparator update.

### 11.5 Admission only for new contents (PRD ST-6)

- **Only the deposit operation asks admission** (`StackType`'s rule, `Policy`'s `disable_*` lists, the `somestacks:bars` tag). Place, overflow and growth reach it through deposit. Returning set-aside items is a deposit with its own actor, which CF-13 subjects to admission.
- No other operation asks it: extract and its filling of a hole (AU-7), settle, compact, topple, join, split, rotate, clear, remove and arrange move contents already stored. Loading and a policy or tag change don't ask it either.

### 11.6 Slot limits (PRD SG-4)

- **The type definition answers a slot's limit:** without an item, 64 for Storage (as a chest's slot) and 1 for Singles and Bar; for an item, Storage the item's own maximum stack size, Singles and Bar 1.
- The automation view advertises the limit without an item (Forge and NeoForge ask per slot without one); deposit, from players and automation, and Storage's settling use the limit for the item. So SG-4 holds on every route.

### 11.7 Mirroring (PRD SB-7)

- `StackBlock.mirror` turns `facing` by the mirror's rotation for that facing, as vanilla does for directional blocks (PF-267); `StackBlock.rotate` turns `facing` by the rotation. Both are public overrides (PF-277), for all three types.
- Slot positions and Singles items' turns are relative to the block (ADR-6 §4), so they follow the new `facing`. A layout that is not symmetric is turned, not reflected, as a mirrored chest's contents are not reflected (PRD SB-14: as chests).
- A mirror can change how a pile's blocks stand to each other (SG-6). The block entities enter the level and the publish step arranges the pile (ADR-2 §8): Singles compact (SN-2), unsupported bars topple (BR-4).
- NeoForge's `applyStructureRotation` from 26.1.2 (PF-267) is not used, so the outcome is the same on every loader.

## 12. The selected mode is saved (PRD CT-6)

- **File:** `config/somestacks/stack_mode.json`, holding `{"mode": "storage"}` (or `singles`, `bar`): a new player's file under `config/somestacks/` written with `SafeFile`, ADR-8 §9's tier (b).
- **Read** once at client start by `ClientClick`. Missing: Storage. Unreadable or unknown value: Storage, with a line in the client log; the file is not rewritten until the mode changes.
- **Written** when the player changes the mode, on the background thread for the player's files, from the value at that moment. A change made in the last moment before the game closes may not be written, as for the measured cache (ADR-8 §6).
- **When CT-4 moves the mode** (the server disables the selected type), the file keeps the type the player chose, and the mode in use for this session is held apart (§6.2). On the next world the chosen type is used again if that server allows it.

## 13. Deciding and relied-on sections in the trace

The trace (architecture §7) names in "Decided in" the one ADR section that states a rule's outcome. A section that supplies a check the rule relies on, without stating its outcome, goes in "Relies on":

| Id | Decided in | Relies on |
| --- | --- | --- |
| DP-7, DP-8 | ADR-4 §8 (which slot) | ADR-2 §5 (empty and supported) |
| DP-10 | ADR-4 §8 | ADR-2 §5 (place) |
| AU-4 | ADR-2 §5 (grow) | ADR-3 §8 (protection for automation) |
| SB-10 | ADR-3 §9 | ADR-2 §7 step 6 |
| PR-4 | ADR-4 §8 | ADR-3 §7 |
| PR-5 | ADR-2 §7 steps 9 and 10 | ADR-3 §8, §9 |

## 14. Where the code lives

Packages and classes are in §4; registration in §8. Besides those:

| Part | Where |
| --- | --- |
| the stack block's answers of §11 | `StackBlock` and the shim chain (§7.2) |
| starting and ending scopes | loader code, in the events of §6.1 |
| Forge's `ForgeStackBlockEntity` | Forge loader code, package `pile` |
| the sample check | `Samples` in `command`; the samples in the jar's resources (§10.4) |
| the 26.3 block tag | resources, a 26.3 variant |

## 15. Consequences

**Better**
- No dependency cycle and no unplaced package; every package's governing class is named for its concept.
- Scoped state is started and ended in one class; nine static fields, each set once or set and cleared by one event.
- No route destroys stack contents with a fluid or a gallery. Mobs path over partial stacks the same way on every loader. Attached blocks and redstone see shape changes. 26.3 behaves as the other versions.

**Worse, or needing care**
- **`Scope` finds values by key,** which a reader follows less directly than a field; the keys are listed once, in the architecture document.
- **Forge has a small loader subclass of the block entity,** for the capability (§8).
- **Neighbour updates on shape changes** cost up to six calls per changed Singles or Bar block per publish.
- **A gallery's area check spreads over ticks,** so an operator sees the area report a moment after the command, not at once.
- **The released jar carries the sample check and its samples,** AR-16's one exception (§10.4).
- **Other mods' fluid tools** on Forge, and on NeoForge before 26.1.2, can still destroy Singles and Bar stacks: QA-5's stated exception (§11.2).

## 16. What writers may add under tier (b)

- A key in a `Scope` for state of a kind an accepted ADR already gives a scope, recorded in the architecture document's §6.
- A subcommand under `/ss` that the PRD adds, with its `Help` entry and gate.
- A new variant of a shim named in §7, or a member added to every variant (ADR-1 §11).
- A block tag in a version's resources that keeps an answer of §11.1 the same on that version.
- A value type in a governing class's methods, listed in the architecture document's package table.

A new scope kind, a second holder of scoped state, a new static field, a new package, another governing-class name, or a change to an answer of §11.1 needs this ADR amended.

## 17. How it is checked

- **Script (DS-6):** the dependency table of §5, with no cycles; parts are package-private except the four kinds of §4.1, each listed.
- **Script (AR-13, AR-11):** the only static mutable fields are the nine of §6.3 and registration objects; no `Scope` value is put into a static field; client code never passes a server object to a `Scope` lookup.
- **Search:** `StackType`'s admission is called only from deposit (§11.5); the fluid `canBeReplaced` and `isPathfindable` are overridden once each, and no loader path-type hook exists.
- **Compile:** every shim variant compiles for its versions (ADR-1 §11).
- **In the game, by the owner, once per loader on 1.20.1, 1.21.1 and 26.3:**
  - lava poured into the space of a Singles and of a Bar block, by hand and by a dispenser: refused, nothing lost; water: waterlogged;
  - a zombie walking up a ramp of Bar stacks filled to rising heights, and over one Singles block filled three layers high (it jumps);
  - a torch on the side of a Singles block whose items there are taken: it falls off;
  - a Singles block turned with a redstone torch: collision and outline turn with it;
  - on 26.3, standing with the head inside a Storage block, and rain on a Storage block;
  - a structure with stacks placed mirrored;
  - `/ss help` as an operator and as a player, with a client one version older; a gallery facing each direction, with and without `confirm`, and with a chest and a shulker box placed in its area after the command (both skipped);
  - the mode after closing and starting the game, and after a server that disables the chosen type;
  - `/ss samples` as a level-4 operator (every sample loads) and as a level-2 operator (refused).

## Appendix. History

- **Accepted** 2026-12-18. Drafts 1 to 4; drafts 1 and 3 reviewed in `ADR-9-review-round-1.md` and `ADR-9-review-round-2.md`. Platform facts from survey entries PF-272 to PF-283. Drafted to decide the points `architecture.md` draft 1 left open.
- **Owner's answers, 2026-12-18:** (1) the §11.1 changes accepted, lava refused, and other mods' fluid tools accepted as an exception to QA-5; the owner observed that in 0.8.x on Forge 1.20.1 a dispenser waterlogs a stack and ejects a lava bucket rather than burning the stack. (2) The sample check ships in the released mod as an exception to AR-16, since two builds would confuse; a separate developer build was proposed and not taken. (3) Accepted: galleries skip, without `confirm`, a spot where a block appeared after the check; the game remembers the type the player chose; the principles' rule changes (visibility, the `Stack` prefix, "clear" and "arrange", five role words); the client shim table.
- **Changes made to other documents on acceptance, 2026-12-18:** PRD SB-2, SB-5, CO-15, CT-6 and the §13 table (CO-18); principles DS-2, VO-2, VO-4, QA-5 and AR-16; ADR-1 §6 and §7; ADR-2 §2, §4, §5 and §7 step 9; ADR-3 §13; ADR-4 (class names, §5, §9); ADR-5 (`Network`, §9); ADR-6 §7, §9 and §12; ADR-7 §2, §4.2 and §5; ADR-8 §4 step 6, §6 and §10; the architecture document. Class and shim names chosen then: `Gesture`, `ClickOutcome`, `Network`, `itemrender`, `drawoutput`.
- **2026-12-18:** wording corrected from `architecture-review-round-1.md` (PF-284; `/ss samples` reaches settings through `Policy`).
- **2026-12-18:** the structure amendments (recorded in ADR-1's history appendix) amended §4.3, §5, §6.2, §6.3, §7.3, §11.1, §11.4, §15 and §17; their thread-safety reasoning and list of overrides are in §11.4.
- **2026-12-18:** an undecided question is decided by the writer under tier (b), not by keeping 0.8.x's answer (owner).
- **2026-12-18:** the record of how 0.8.3 answers the block queries (`architecture-gaps-old.md`, now in `redo-records/adr/` in the SomeStacks directory) is no longer cited; its answers are §11.1's 0.8.x column.
- **2026-12-18:** rewritten in the ahistorical form; no decision changed. Sections 13 and later renumbered: the bookkeeping section became §13 (the trace's two columns), the list of changes to other documents and the owner's questions and answers moved here.
