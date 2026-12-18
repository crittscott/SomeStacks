# Some Stacks — Architecture

## 1. Purpose and how to read it

This document records the structure that the accepted ADRs decided: the packages, what each may import, the words the code uses, where work crosses threads, which static fields exist, and which additions writers may make on their own. It is the one place for these lists (principles DO-3). It makes no decision of its own (GV-5): every entry names the ADR section it comes from. Where the ADRs leave something open or disagree, the entry says so and points to §11, which lists every open point and the document that will decide it.

- Order of precedence (GV-1): PRD, principles, ADRs, this document, the code. Where this document and an ADR differ, the ADR wins and this document is corrected.
- Words are defined in §4. Words from the ADR glossaries keep the ADR's meaning.
- "Core", "shim", "variant", "loader code" and `shared/` are ADR-1's terms (§4.2). A path such as `pile` means the core package of that concept; `client/pile` the package of that concept in the core's client tree; `shim/x` a version shim; `loader/<loader>/x` a loader's tree. Their Java packages are in §2.1.
- "Open point n" refers to §11.

## 2. Package tree

### 2.1 Layout on disk (ADR-1 §8)

```
core/{java,client/java,resources}                     the core and its client tree
shim/<concept>/shared/  shim/<concept>/<version>/     version shims, one directory per variant
loader/<loader>/                                      loader code, mixins, metadata template
loader/<loader>/shim/<concept>/...                    the loader's own shims
gradle/  version/<version>/                           build logic; per-version builds, no Java
```

Each code directory holds up to three roots: `java/`, `client/java/`, `resources/`. Client code is only under `client/` roots (DS-9, ADR-5 §8).

**Java packages** (ADR-1 §8). `<root>` is the mod's root package, `com.github.crittscott.somestacks`. Each tree has its own root package, with `client` directly under it; every variant of a shim declares the same package.

| Tree | Tree root | Example | Client example |
| --- | --- | --- | --- |
| core | `<root>` | `<root>.pile` | `<root>.client.gesture` |
| core shims | `<root>.shim` | `<root>.shim.blockuse` | `<root>.shim.client.itemrender` |
| a loader (`forge`, `neoforge`, `fabric`) | `<root>.<loader>` | `<root>.forge.pile` | `<root>.fabric.client.gesture` |
| a loader's shims | `<root>.<loader>.shim` | `<root>.neoforge.shim.pile`; claim mods `<root>.fabric.shim.protection.<claim mod>` | `<root>.fabric.shim.client.network` |
| a loader's mixins | `<root>.<loader>.mixin` | — | `<root>.fabric.client.mixin.gesture` |

So loader code, shims and the client tree can't reach a core package's parts, and the compiler checks AR-1 and DS-2 there, with ADR-2 §12's script: no class outside `core/` declares a core package (ADR-1 §8).

### 2.2 Core packages

Parts are package-private. Besides governing classes, only four kinds of class are public (DS-2; ADR-9 §4.1): Minecraft subclasses that platform or client code constructs or registers; interfaces implemented outside their package, and the message classes `network` registers; the classes of `platform`; and value types that a governing class's methods take or return. The last column lists them. Another package reaches a part through the governing class, which passes the call on (ADR-9 §4.1).

| Package | Concept (one sentence) | Governing class | Parts, as the ADRs name them | Public besides the governing class | Source |
| --- | --- | --- | --- | --- | --- |
| `contents` | What one stack block holds, as a value never modified. | `Contents` | slot positions | the slot position (value type) | ADR-2 §4, §5; ADR-9 §4.1 |
| `actor` | Who an operation is done for. | `Actor` | none | none | ADR-2 §5, ADR-3 §5, §10 |
| `scope` | The holder of the state of every AR-13 scope that needs one. | `Scope` | `Scope.Key` (nested) | none | ADR-9 §6 |
| `platform` | What the core gets from the platform it runs on. | `Platform` | `Message` (interface for the mod's messages), `SafeFile` (writes and renames every file the mod writes), `Texts` (the English texts, read once at start) | every class of the package | ADR-1 §5, ADR-5 §4, §9, ADR-8 §5, §7, ADR-9 §4.2 |
| `stacktype` | The three stack types: their data and type-specific rules. | `StackType` (the type definition) | `StorageType`, `SinglesType`, `BarType`; slot spaces and which slot a point belongs to; the stack blocks' properties (`facing`, `light`, `waterlogged`); admission; slot limits; whether a type has a shape from contents | none | ADR-2 §5, ADR-4 §9, ADR-6 §4, ADR-9 §4.2, §11.4 to §11.6 |
| `policy` | The server's settings in use, and their files. | `Policy` (a value; its static methods pass the work to `PolicyFiles`) | `PolicyFiles`, `OldPolicy`, `SharedPolicy` (a `Message`) | `SharedPolicy` (a message class) | ADR-8 §7, ADR-6 §8, ADR-5 §9, ADR-9 §4.2 |
| `protection` | Whether an actor may build or use at a position. | `Protection` | `ClaimMod` (interface: a name and the one question), the remembered-refusal table per level | `ClaimMod` (interface) | ADR-3 §7, §10 |
| `saving` | The saved form of a block, both ways, and the old forms. | `Saving` | `SavedStack`, `SavedItem`, `OldForms` | none | ADR-6 §9, ADR-9 §4.2 |
| `setaside` | The set-aside list, its file and its entries. | `SetAside` | none | none | ADR-6 §7, ADR-9 §4.2, §4.4 |
| `pile` | Piles, the only route by which contents change, and the publish step. | `Pile` | `StackBlockEntity`, `Change`, the operations (deposit, extract, place, rotate, toggle permanence, clear, remove, arrange), their result, the publish step, the level's lists, the automation view, `Look` (write, read, compare), the routine for adding a block (ADR-3 §8); steps 1 and 4 of the set-aside write | **`StackBlockEntity`**; `Change` and its saved point, the operations' result (value types) | ADR-2 §5, ADR-3 §11, ADR-5 §9, ADR-7 §5, ADR-9 §4.1, §4.4 |
| `gesture` | What a player's click asks for, and carrying out consumed gestures. | `Gesture` | `GestureTable`, `ClickOutcome`, `ClickState` (a `Message`), `StackMode`; per connection: `ClickState` held and the time of the last rotation sound | `ClickState` (a message class); `ClickOutcome`, `StackMode` (value types) | ADR-4 §9, ADR-5 §9, ADR-9 §4.2 |
| `block` | The one stack-block class, with its own use and its answers to vanilla. | `StackBlock` | none | **`StackBlock`** (extends the block shim chain, §2.4) | ADR-4 §9, ADR-2 §5, ADR-9 §7.2, §11 |
| `network` | What crosses between client and server, and the protocol version. | `Network` | `ProtocolCheck`, the protocol version, `ClientSide` (interface, the one route from common code to client code) | `ClientSide` (interface) | ADR-5 §6, §7, §8, §9, ADR-9 §4.2 |
| `command` | The server's `/ss` commands and the galleries. | `StackCommand` | `Help`, `Gallery`, `Samples` (the sample check) | none | ADR-9 §10 |

- `pile` has more than 8 classes. DS-5 reason, from ADR-2 §5: "splitting it would make the changing methods public."
- `StackBlockEntity` is one class for all three types; `StackBlock` likewise (AR-5). Three blocks and three block-entity types are registered from them (§2.5; ADR-9 §8). On Forge the registered block-entity class is the loader subclass `ForgeStackBlockEntity` (§2.5).
- Neither `gesture` nor `block` uses `saving` or `setaside` (ADR-9 §4.2).
- **`Platform`'s members**, from the ADRs: the loader's calls (ADR-1 §5); sending a message to a player after asking whether the receiver knows it (ADR-5 §6, PF-205); the claim-mod list (ADR-3 §10); the stand-in player and posting the place, break and click events (ADR-3 §5, §8, §9); the config and world folders (ADR-8 §7); reading the samples from the jar (ADR-9 §10.4); whether an item transaction is open or closing on this thread (AR-3, §9.3).

### 2.3 Core client tree (`core/client/java`)

| Package | Concept | Governing class | Parts | Public besides the governing class | Source |
| --- | --- | --- | --- | --- | --- |
| `client/policy` | The server's settings as the client received them. | `ClientPolicy` | none | none | ADR-5 §6, §9 |
| `client/gesture` | The client's one place for each click, and the selected mode. | `ClientClick` | the key mapping; the mode file `stack_mode.json`; the press and what was last sent | none | ADR-4 §6, §9, ADR-9 §4.3, §12 |
| `client/network` | Messages on the client: receiving from the server and sending to it. | `ClientNetwork`, implementing `ClientSide` | `ServerSender` (interface, implemented by each loader's client code) | `ServerSender` (interface) | ADR-5 §6, §8, §9 |
| `client/appearance` | How stack contents are drawn, the client commands, and the player's appearance files. | `Appearance` (profile lookup, override layers and their files, measuring) | `StackDrawing`, `FlatArt`, `BarDrawing`, `StackRenderer`, `BarRenderer`, `ClientCommand` (`/ss item`, `/ss write`); ADR-8 §6's file handling | **`StackRenderer`**, **`BarRenderer`** (extend the `blockentityrenderer` shim superclass) | ADR-7 §5, ADR-8 §6, §7, ADR-9 §4.3 |

- The renderers are in `appearance` because they call `StackDrawing` and `BarDrawing`, which then stay package-private. `ClientCommand` is there because both its commands only call `appearance`; it holds the root's name `ss` as its own constant. `appearance` holds seven classes and ADR-8 §6's file handling, within DS-5's limit (ADR-7 §5, ADR-9 §4.3).
- A block's drawing is kept in a field of `StackBlockEntity` that common code sees only as an object (ADR-7 §4.2).

### 2.4 Version shims of the core (ADR-1 §6, §7; ADR-7 §5)

A shim never imports the core (ADR-1 §6). Each variant declares the same classes and members. Package names are ADR-9 §7.1's.

| Shim | Description (ADR-1 §6) | Variants begin at | Holds | Source |
| --- | --- | --- | --- | --- |
| `blockentitydata` | Saved data, also the update tag | 1.20.1, 1.21.1, 1.21.8 | the load and save methods Minecraft calls; reading a raw entry; the update tag (a registries parameter from 1.21.1, PF-26) | ADR-1 §6, ADR-6 §9, ADR-9 §7.1 |
| `itemdata` | Item data | 1.20.1, 1.21.1 | equality, copying, packet form; reading, writing and converting one item (the only caller of the data fixer); the list of item data left out of a look | ADR-1 §6, ADR-5 §5, §9, ADR-6 §9, §12 |
| `blockuse` | Block use | 1.20.1, 1.21.1, 1.21.4 | superclass for `use` / `useItemOn` | ADR-1 §6, ADR-4 §9 |
| `blockupdate` | Block shape update | 1.20.1, 1.21.4 | superclass for `updateShape` | ADR-1 §6 |
| `blocklight` | Block light | 1.20.1, 1.21.4, 26.1 | superclass for light block, skylight and shade | ADR-1 §6 |
| `blockremoval` | Block removal | 1.20.1, 1.21.1, 1.21.8 | a superclass in each chain: on the block, `playerWillDestroy`, `onRemove` and successors; on the block entity, from 1.21.8, `preRemoveSideEffects` (before that it only passes the constructor on) | ADR-1 §6, ADR-2 §8, ADR-9 §7.2 |
| `blockcomparator` | Block comparator | 1.20.1, 1.21.11 | superclass for the comparator call | ADR-1 §6 |
| `blockconstruction` | Block construction | 1.20.1, 1.21.4, 26.2, 26.3 | registry key, block-entity type, push reaction | ADR-1 §6 |
| `pathfinding` | Pathfinding | 1.20.1, 1.21.1 | superclass for `isPathfindable`, whose parameters change at 1.21.1 (PF-71) | ADR-9 §7.1, §11.3 |
| `identifier` | Identifiers and registry lookup | 1.20.1, 1.21.1, 1.21.4, 1.21.11 | the mod's own identifier value (in `shared/`) | ADR-1 §6 |
| `permission` | Permissions | 1.20.1, 1.21.11 | permission checks | ADR-1 §6 |
| `overlay` | Player messages (text above the hotbar) | 1.20.1, 26.1 | the overlay text | ADR-1 §6, ADR-9 §9 |
| `playerdrop` | Item drops to a player | 1.20.1, 26.3 | `drop` | ADR-1 §6 |
| `trigger` | Advancement triggers | 1.20.1, 1.21.11, 26.2 | trigger classes | ADR-1 §6 |
| `payload` | Payload form | 1.20.1, 1.21.1 | turns a `Network` entry into the version's form | ADR-1 §6, ADR-5 §6 |

- `canBeReplaced(state, fluid)`, `rotate` and `mirror` need no shim: a public override compiles in every version (PF-272, PF-277).

**Shim chains** (ADR-9 §7.2):

- Block: `Block` → `blockconstruction` → `blocklight` → `blockupdate` → `blockuse` → `blockremoval` → `blockcomparator` → `pathfinding` → `StackBlock`.
- Block entity: `BlockEntity` → `blockentitydata` → `blockremoval` (its block-entity superclass) → `StackBlockEntity`.
- Each superclass's constructor passes the properties (or the block entity's type, position and state) on. Only `blockconstruction`'s differs (a registry key from 1.21.4, PF-88), so it is next to Minecraft's class; the order of the others is fixed only so that it is written down.

**Client shims** (client roots only; ADR-9 §7.3):

| Shim | Variants begin at | Holds | Source |
| --- | --- | --- | --- |
| `itemrender` | A 1.20.1 (also 1.21.1), B1 1.21.4, B2 1.21.8, C 1.21.11, D 26.1 (also 26.3) | resolving an item, drawing a kept item, drawing a block model | ADR-7 §5; PF-93 to PF-97 |
| `capture` | 1.20.1, 1.21.1 (also 1.21.4), 1.21.8, 1.21.11, 26.1, 26.3 | capturing plates, measuring, the trial's output that keeps nothing | ADR-7 §5; PF-194 |
| `drawoutput` | 1.20.1, 1.21.1, 1.21.11 | what items and geometry are drawn into; writing the mod's own points. One class, `DrawOutput`, made by `blockentityrenderer`, passed on by the core, drawn into by `itemrender` and `capture` | ADR-7 §5; PF-194 |
| `blockentityrenderer` | 1.20.1, 1.21.8, 1.21.11, 26.1 (last two differ by one import; the rest in `shared/`) | the superclass that receives a frame and the camera position | ADR-1 §7, ADR-7 §5; PF-195 |
| `keymapping` | 1.20.1, 1.21.11, 26.3 | making the key mapping: category, key type, key number | ADR-9 §7.3; PF-190 |
| `reloadlistener` | 1.20.1, 1.21.4, 1.21.11 | the superclass of the one reload listener | ADR-9 §7.3; PF-193 |
| `texture` | 1.20.1, 1.21.4, 1.21.11, 26.1 | reading a pixel, colour channels, finding the block atlas | ADR-9 §7.3; PF-196 |
| `clienttext` | 1.20.1, 26.1 | text in the player's own chat (client commands' replies, `/ss write` progress); the client's own text above the hotbar, CT-3 (PF-286) | ADR-9 §7.3; PF-192, PF-286 |

Loader client shims in each loader's tree carry what PF-198 lists: Fabric's payload receivers (1.21.1), reload-listener registration (1.21.11, 26.1), client command registration (26.1) and key-mapping registration (26.1), and Forge's and NeoForge's equivalents where their names change (ADR-9 §7.3).

### 2.5 Loader trees (DS-8)

Each loader tree mirrors the core's concept packages; a piece sits under the concept it translates. Loader code translates and never decides (AR-8). Pieces that name a client class are in the loader's client tree (DS-9; ADR-4 §6, ADR-5 §6, §8).

The loader's tree root holds only its entry classes (DS-8): `<Loader>Entry` in the tree root and, where the loader needs one, `<Loader>ClientEntry` in the client tree root (`FabricEntry`, `FabricClientEntry`, `ForgeEntry`, `NeoForgeEntry`, and `ForgeClientEntry` or `NeoForgeClientEntry` if needed). The loader starts them; they start each concept's loader code and decide nothing.

| Concept | What the loader tree holds there | Source |
| --- | --- | --- |
| `platform` | the `Platform` implementation (its members: §2.2) | ADR-1 §5, ADR-5 §6, ADR-8 §7 |
| `scope` | starting and ending the server, level and connection scopes: server start (Forge and NeoForge `ServerAboutToStartEvent`, Fabric `SERVER_STARTING`) and stopped, join and leave | ADR-9 §6.1 |
| `pile` | the storage adapter, one per loader storage API: `…ItemHandler` (Forge; NeoForge to 1.21.8), `…ResourceHandler` (NeoForge from 1.21.11), `…Storage` (Fabric); registering it (NeoForge `RegisterCapabilitiesEvent`, Fabric `ItemStorage.SIDED`); on Forge, `ForgeStackBlockEntity`, which answers `getCapability` before `super`, invalidates its `LazyOptional` in `invalidateCaps`, makes a new one on revive and answers nothing while removed; end-of-tick and server-stopping hooks, from which `pile` also runs the set-aside write | ADR-2 §6, §7, ADR-1 §6, VO-3, ADR-9 §4.4, §8 |
| `protection` | sending place, break and click events (one class per loader, ADR-3 §13); the stand-in player (`StandInPlayer`, Forge from 1.21.1); one `ClaimMod` class per claim mod, in the loader's shims | ADR-3 §5, §10 |
| `gesture` | the server click listeners | ADR-4 §6, §7, §9 |
| `network` | registering messages from `Network`, sending, join and leave events, the protocol-check events and channels; Forge 1.21.11's call that puts `ClickState` into the click queue | ADR-4 §7, ADR-5 §6, §7, §9 |
| `policy`, `saving`, `setaside` | the start, join, stopping and stopped events; finishing the first settings read at start (no table or player exists yet) | ADR-6 §9, ADR-8 §7, ADR-9 §4.5 |
| `block` | registering the three blocks, the three block-entity types and the ten sounds | ADR-1 §6, ADR-9 §8 |
| `command` | registering the server `/ss` tree | ADR-9 §8, §10 |
| `client/scope` | the client's join and leave; registering the client level with `Scope` at the join and at each level change | ADR-9 §6.1 |
| `client/gesture` | the client click listeners; reading `V`; the Fabric mixin in `Minecraft.startUseItem`; key-mapping registration | ADR-4 §6, ADR-5 §8, ADR-9 §8 |
| `client/network` | the `ServerSender` implementation; the client's payload receivers; giving `ClientNetwork` its sender at client start | ADR-5 §6, §8 |
| `client/appearance` | registering the renderers, the one reload listener and the client `/ss` tree; the frame-start event; the sprite image for Bar tints (`getOriginalImage()` on Forge and NeoForge, an accessor mixin on Fabric) | ADR-7 §4.4, §5, ADR-9 §8 |

Resources: the item tag `somestacks:bars`; on 26.3 only, the block tag `data/minecraft/tags/block/blocks_motion_no_leaves.json` naming `storage_stack_block` (PF-273); the samples of the sample check under `somestacks/samples/` (ADR-9 §8, §10.4).

Mixins live in the package each mixin configuration names, mirrored by concept (DS-9): Fabric `client/gesture` (click), Fabric `client/appearance` (sprite accessor). No other mixin is decided.

**Loader shims** (ADR-1 §6; from PF-289 and the entries cited). A loader shim holds a loader name or signature that changes between the versions that loader supports.

| Loader | Shim (concept) | Variants begin at | Holds | Source |
| --- | --- | --- | --- | --- |
| Fabric | `pile` | 1.20.1, 26.1 | the level tick events (`END_WORLD_TICK`, then `END_LEVEL_TICK`) | PF-289 |
| Fabric | `network` | 1.20.1, 1.21.1, 26.1 | payload registration and sending | PF-289 |
| Fabric | `client/network` | 1.20.1, 1.21.1 | payload receivers | PF-198 |
| Fabric | `client/appearance` | 1.20.1, 1.21.11, 26.1 | reload-listener registration; client command registration (26.1) | PF-198 |
| Fabric | `client/gesture` | 1.20.1, 26.1 | key-mapping registration | PF-198 |
| Forge | each concept with a Forge listener, server or client | 1.20.1, 1.21.8 | adding listeners: one bus, then each event's own `BUS`, cancelling by return value | PF-49, PF-289 |
| Forge | `pile` | 1.20.1, 1.21.1, 1.21.8, 1.21.11 | the tick events | PF-265, PF-289 |
| Forge | `network` | 1.20.1, 1.21.1, 1.21.11 | the channel and sending; putting `ClickState` into the click queue from 1.21.11 | PF-289, ADR-4 §7 |
| Forge | `protection` | 1.20.1, 1.21.8 (PF-262); a 1.21.11 variant only if the interface change alters the call text | making and posting `BlockEvent.BreakEvent` | PF-262 |
| NeoForge | `pile` | 1.21.1, 1.21.11 | the storage adapter and its capability (`Capabilities.ItemHandler.BLOCK`, then `Capabilities.Item.BLOCK`) | ADR-2 §6, PF-269, PF-289 |
| NeoForge | `protection` | 1.21.1, 26.1.2 | the break event (`BlockEvent.BreakEvent`, then `BreakBlockEvent`) | PF-263, PF-289 |
| NeoForge | `client/network` | 1.21.1, 1.21.8 | sending to the server (`PacketDistributor`, then `ClientPacketDistributor`) | PF-198, PF-289 |
| each | `protection.<claim mod>` | as the survey shows for that claim mod | the claim mod's class | ADR-3 §10 |
| each | `block`; `client/appearance` (frame-start event) | as PF-86, PF-87 and ADR-7 §4.4 show | registration calls; the frame-start event | PF-86, PF-87, ADR-7 §4.4 |

Payload handler signatures per version are not yet compared (PF-289, unsettled).

### 2.6 Counts

- Packages: 14 core, 4 core client, 15 non-client shims and 8 client shims, plus a mirrored tree per loader: 41 core and shim packages.
- Classes the ADRs name: 52, all listed in §2.2, §2.3 and §2.5. Operations, results, the publish step and the level's lists are named only by role.

## 3. Allowed dependencies (DS-6)

"Uses" means may import. A package not listed in a row may not be imported by it. Nothing outside a `client` root imports client code (ADR-5 §8). The table is ADR-9 §5's.

| Package | May use | Source |
| --- | --- | --- |
| `contents`, `actor`, `scope` | — | ADR-2 §5, ADR-9 §5 |
| `platform` | `actor` | ADR-2 §5, ADR-5 §9 |
| `stacktype` | `contents` | ADR-2 §5 |
| `policy`, `protection` | `actor`, `platform` | ADR-2 §5 |
| `saving` | `contents`, `actor`, `stacktype`, `platform` | ADR-6 §9 |
| `setaside` | `saving` and what it may use | ADR-9 §5 |
| `pile` | `contents`, `actor`, `platform`, `stacktype`, `policy`, `protection`, `saving`, `setaside` | ADR-2 §5, ADR-9 §5 |
| `gesture` | `contents`, `actor`, `platform`, `stacktype`, `policy`, `pile` | ADR-2 §5, ADR-4 §9, ADR-9 §5 |
| `block` | `gesture` and what it may use | ADR-2 §5, ADR-9 §5 |
| `network` | `platform`, `policy`, `gesture` | ADR-2 §5, ADR-5 §9 |
| `command` | every core package except `block` and `gesture` | ADR-9 §5 |
| `client/policy` | `policy`, `platform` | ADR-9 §5 |
| `client/network` | `network`, `platform`, `policy`, `client/policy` | ADR-9 §5, ADR-5 §8 |
| `client/gesture` | `contents`, `platform`, `stacktype`, `pile`, `gesture`, `client/policy`, `client/network` | ADR-9 §5 |
| `client/appearance` | `contents`, `platform`, `stacktype`, `pile`, `client/policy` | ADR-9 §5 |
| every package | `scope`; any core shim; client packages also the client shims | ADR-1 §6, ADR-9 §5 |
| a shim | only the shim it extends (§2.4); `capture` also uses `itemrender`; `itemrender`, `capture` and `blockentityrenderer` use `drawoutput` | ADR-1 §6, ADR-7 §5, ADR-9 §7.2 |
| night-config (one renamed copy) | `policy` only | ADR-8 §2, §7 |
| Gson | `client/appearance` and `client/gesture` only | ADR-8 §6, ADR-9 §12 |
| a claim mod's API (Common Protection API, FTB Chunks, OPAC) | only that claim mod's loader shim | ADR-3 §6, §7, §10, §13 |
| loader code and loader shims | the core, its client tree on the client, the core shims | ADR-1 §6, ADR-3 §11, ADR-9 §5 |
| users of `network` | loader code, client code and `command` only | ADR-5 §9 |
| users of `ClientSide` | `Network` only | ADR-5 §8, §12 |
| users of `Protection` | `pile`; and `command`, only to empty the refusal tables after a settings read. Only `Protection` calls `ClaimMod`, `mayInteract`, `mayUseItemAt` | ADR-3 §13, ADR-9 §4.5 |
| users of `GestureTable` (through `Gesture`) | `ClientClick`, the client's click listeners, `Gesture`, the block's own use | ADR-4 §12, ADR-9 §4.1 |
| declaring a core package | the core only | ADR-1 §8, ADR-2 §12 |

- Loader code gives each type definition its registered block and block-entity type (ADR-4 §9); `stacktype` imports nothing for that.
- **Cycle check.** In the order `contents`, `actor`, `scope` → `platform` → `stacktype` → `policy`, `protection` → `saving` → `setaside` → `pile` → `gesture` → `block`, `network` → `command` → `client/policy` → `client/network` → `client/gesture`, `client/appearance`, every allowed import points to an earlier package. There is no cycle. The set-aside write is run by `pile` (ADR-9 §4.4) and a settings read is finished by its caller (ADR-9 §4.5), so neither needs an upward import.

## 4. Vocabulary (VO-1 to VO-6)

Code adds no word that is not here (VO-6). Each word has one meaning.

### 4.1 PRD words used in code (PRD §2 and the PRD's verbs, VO-2)

automation identity, bar, compaction (verb: compact), headroom, housekeeping, pile, pile floor, quarter, seam, settle, slot, stack, stack mode, Stack Modifier, topple, visible column; the type names Storage, Singles, Bar; the verbs deposit, extract, place, grow, overflow, remove, rotate, toggle permanence, settle, compact, topple, join, split; and clear and arrange, the mod's own operation words (VO-2); permanent. Meanings as in PRD §2. Render mode, profile and override as in PRD §14.1 and ADR-7.

### 4.2 Concept names adopted by the ADRs

| Word | Meaning | Defined in |
| --- | --- | --- |
| build (of the code) | the Gradle project for one Minecraft version | ADR-1 §2 |
| core | the shared source holding the mod's behavior, the same for every version and loader | ADR-1 §2 |
| loader code | the source for one loader, shared by the versions it supports | ADR-1 §2 |
| port | making the mod run on a new Minecraft version | ADR-1 §2 |
| shim | a package for one thing Minecraft changes between versions | ADR-1 §2 |
| variant | one form of a shim's code, named for the first version it serves | ADR-1 §2 |
| contents | everything one stack block holds; never modified once made | ADR-2 §2 |
| change | one operation's proposed new contents for one pile; ends committed or discarded | ADR-2 §2 |
| commit / discard | make a change real / drop it | ADR-2 §2 |
| actor | who an operation is done for: a player, the automation identity, an operator's command, or returning set-aside items | ADR-2 §2, ADR-3 §5, ADR-9 §9 |
| pending block | a block a committed change added that the publish step has not placed | ADR-2 §2 |
| publish step | the one place that edits the world for the mod and tells the game what changed | ADR-2 §2 |
| removal callback | the code Minecraft runs in a block when it goes away | ADR-2 §2 |
| transaction, root transaction | the loader's grouping of item movements; the outermost one | ADR-2 §2 |
| arrange | the operation that joins, splits, settles, compacts and topples after blocks appear, go or turn | ADR-2 §5 |
| clear | the operation `clearContent` calls | ADR-2 §5 |
| claim mod | a mod that lets players protect land | ADR-3 §2 |
| use / build | put items in or take them out / place, grow, turn, change permanence | ADR-3 §2 |
| loader event, listener | a message a loader sends to subscribed mods; a mod receiving it | ADR-3 §2, ADR-4 §2 |
| stand-in player | a player object with no person behind it; its class is `StandInPlayer` | ADR-3 §2, §5 |
| gesture | a player's click the mod handles | ADR-2 §2, ADR-9 §9 |
| click outcome | what the gesture table names for a click: a gesture, "ordinary" or "nothing" | ADR-4 §5, ADR-9 §2 |
| block click, item click | the game's two click messages | ADR-4 §2 |
| consume / end a click | decide a click is the mod's / stop it on both sides | ADR-4 §2 |
| target (of a click) | what a click points at | ADR-4 §2 |
| press, repeat | the button going down; a click made because it is still down | ADR-4 §2 |
| slot space | the part of a block that belongs to one slot | ADR-4 §2 |
| message | one piece of data sent between client and server; nothing else | ADR-5 §2, ADR-9 §9 |
| overlay text, chat text, text | text above the hotbar; text in the player's own chat; what the server sends players to read (`Texts`) | ADR-9 §9 |
| protocol version | the number saying which messages the mod sends | ADR-5 §2 |
| look | what a player can see of a block's contents | ADR-5 §2 |
| channel | the name under which a loader sends one kind of message | ADR-5 §2 |
| data version, data fixer | Minecraft's version number for saved data; its converter | ADR-6 §2 |
| saved form, entry | how the mod saves a block; the saved data of one slot, and nothing else | ADR-6 §2, ADR-9 §9 |
| set aside, set-aside list, set-aside entry, unread entry | kept unchanged outside the block; all such entries; one of them; an entry a block holds but could not place | ADR-6 §2, ADR-9 §9 |
| drawing (of a block), rebuild, stale | what is kept to draw a block; making it; out of date | ADR-7 §2 |
| kept item, trial | vanilla's resolved form of one stack; one draw into an output that keeps nothing | ADR-7 §2 |
| drawn item, slot record, bar record | one per distinct stack in a drawing; one per occupied slot; one per bar | ADR-7 §4.2, ADR-9 §9 |
| draw output | what items and geometry are drawn into: a buffer source up to 1.21.8, a submit collector from 1.21.11 | ADR-9 §2 |
| pending record | a pending block's contents, rotation and actor | ADR-2 §4, §7, ADR-9 §9 |
| capture | recording the quads vanilla draws for an item, and measuring them | ADR-9 §9 |
| resource generation, profile generation | counters raised at each resource reload / profile change | ADR-7 §2 |
| plate, background cube, flat art, capture, measurement, resolve, packed light | as `ADR-7-old-rendering.md` defines them | ADR-7 §2 |
| settings file, policy, last good copy, writing safely | as ADR-8 defines them | ADR-8 §2 |
| governing class, part, value type | the class carrying a package's concept name; any other class of the package; a record, enum, or object another package keeps and passes back, with no method of its own that another package calls | ADR-9 §2 |
| scope, `Scope`, key | one of AR-13's lifetimes; the class holding one running scope's state; a constant a package declares to keep one value in a `Scope` | ADR-9 §2 |
| shim chain | the line of superclasses from Minecraft's `Block` (or `BlockEntity`) to the core's class | ADR-9 §2 |
| occupied slots, shape from contents | the slots that hold an item or bar; the collision and outline shape worked out from them (Singles and Bar) | ADR-9 §2 |
| fluid replacement | a bucket or dispenser destroying a block to put a fluid in its place | ADR-9 §2 |
| gate, gallery queue | who may run a command; the galleries a server is building or will build | ADR-9 §2 |
| sample check | the command `/ss samples`, which loads the sample of each old saved form and settings file and prints what came out | ADR-9 §2, §10.4 |
| type definition | what one stack type is: its slots, admission, slot limits, properties and sounds (`StackType`) | ADR-2 §5, ADR-9 §4.2 |
| admission | whether an item may be stored in a stack type, asked only for new contents | PRD ST-1, ADR-9 §11.5 |
| slot position | where a slot is in a block | ADR-2 §4 |
| saved point | a point in an open change that loader code can return to | ADR-2 §5, §6 |
| automation view | the face a pile shows to the loaders' item storage | ADR-2 §6 |
| the level's lists | the positions that have entered a level, and the positions to publish | ADR-2 §4 |
| refusal table | the positions where automation was refused, with an end time | ADR-3 §7 |
| "waiting to drop" list | contents that must drop when their chunk is loaded, kept with the set-aside list | ADR-2 §7, ADR-6 §7 |
| open place | a position where a dropped item can appear | ADR-2 §7 |
| click state | the message saying whether `V` is down, the selected mode and the client's click outcome (`ClickState`) | ADR-4 §7 |
| help | the list of commands with usage, explanation and gate (`Help`) | ADR-9 §10.2 |
| gallery | a layer of stacks an operator builds to show items (`Gallery`) | PRD CO-15, ADR-9 §10.3 |
| appearance, saving, network, command, block | the concepts of those packages: how contents are drawn; the saved form; messages between the sides; the server's `/ss` commands; the stack-block class | §2.2, §2.3 |
| Shared, Client, Saved, Old, Forge | words that say which side, form or loader a class belongs to, put before a concept word (`SharedPolicy`, `ClientClick`, `SavedItem`, `OldForms`, `ForgeStackBlockEntity`) | §2.2, §2.3, §2.5 |

### 4.3 Role words (VO-4)

The role words (VO-4): **Operation**, **Rules**, **View**, **Platform**, **Table** (`GestureTable`), **Check** (`ProtocolCheck`), **Sender** (`ServerSender`), **Side** (`ClientSide`), **Files** (`PolicyFiles`). The words that say which side, form or loader a class belongs to are in §4.2.

### 4.4 Package concept words

contents, actor, scope, platform, stacktype (stack type), policy, protection, saving, setaside (set aside), pile, gesture, block, network, command, appearance; shims: the fifteen non-client shims of §2.4, and itemrender, capture, drawoutput, blockentityrenderer, keymapping, reloadlistener, texture, clienttext.

## 5. Thread points (AR-11)

Every place the ADRs name where work leaves the game's server or client thread, or where data crosses between them.

| # | Point | What crosses, and how it is kept safe | Source |
| --- | --- | --- | --- |
| T1 | Reading messages | on the network thread; reading checks every value and touches no game state | ADR-5 §6, §8 |
| T2 | Writing messages (from 1.21.1) | written later on the network thread from the sent object; a message holds only values that never change | ADR-5 §6 (PF-185) |
| T3 | Handling a message | always on the game thread, in order of arrival | ADR-5 §6 |
| T4 | Protocol check, server and client, on Fabric and Forge from 1.21.1 | on the network thread; touches no game state | ADR-5 §8 |
| T5 | `ClickState` on Forge 1.21.11 | the loader shim puts it into the click queue with the game's public call, so it is handled before the click | ADR-4 §7, ADR-5 §6 |
| T6 | Leaving a server on Fabric | the event may come on the network thread; loader code hands it to the game thread | ADR-5 §6 |
| T7 | Chunk meshing and light | read on other threads; `Contents` is never modified, so a thread may read the value it was given; light from contents is a block-state property | ADR-2 §3, §4, §9 |
| T8 | Server and client in one program | they share no object that can change; the client's `Contents`, `StackBlockEntity` and `Pile` are its own, made from received data | ADR-2 §9, ADR-5 §8 |
| T9 | World generation | the block entity has no level; clear only sets empty contents | ADR-2 §8 |
| T10 | Player's files: the measured cache and `/ss write` | written on one background thread; the cache's deletion at a reload goes to the same thread, so a write from before a reload cannot follow it. Entries are collected on the client thread | ADR-8 §6, ADR-7 §4.4, §5 |
| T11 | Reload listener (client) | its preparing step runs on a background thread and its apply step on the client thread (PF-238); the files (override files, bar textures) are read in the apply step, on the client thread, as ADR-8 §6 says | ADR-7 §5, ADR-8 §6, PF-238 |
| T12 | Settings files and the set-aside file | read and written on the server thread | ADR-8 §4, ADR-6 §7 |
| T13 | Building the command tree (from 1.21.1) | vanilla may build the `/ss` tree on a worker thread (PF-89); building reads no game state and no `Scope`; each command's `requires` and its execution run later on the server thread (PF-236) | ADR-9 §6.4 |
| T14 | Client section building (every version) | the workers ask each neighbour's `getShadeBrightness` with a copied level (PF-285). The stack's override gives a constant and reads no shape; the shape methods are safe on any thread (an unchangeable kept shape in a `volatile` field, worked out from the block entity's `Contents` only, touching no `Scope`, and stored only by the game thread of the block entity's side) | ADR-9 §11.4, PF-285 |
| T15 | Server light worker and chunk loading (1.20.1, 1.21.1) | they ask `getLightBlock` and `propagatesSkylightDown`, with a chunk as the level (PF-285). The overrides give constants and read no shape | ADR-9 §11.4, PF-285 |

The background thread of T10 is the only thread the mod starts. It is a value of the player's game scope, made at first use, declared by `platform` (`SafeFile`) (ADR-9 §6.2). `Scope` is used only on the game thread of its own side (ADR-9 §6.1).

## 6. Static state (AR-13)

Registration objects are exempt as a class (AR-13); the type definitions' references to their block and block-entity type are registration objects. Any other static mutable field must be on this list (ADR-9 §6.3).

| Field | Scope | Declared in | Why static | Source |
| --- | --- | --- | --- | --- |
| resource generation counter | game instance on the client, raised at each resource reload | `client/appearance` | drawings compare against it to know they are stale | ADR-7 §5 |
| profile generation counter | game instance on the client, raised at each profile change | `client/appearance` | the same, for profile changes | ADR-7 §5 |
| the registered `ClientSide` | game instance; set once at client start, never cleared | `Network` | common code has no other route to client code | ADR-5 §9 |
| the `Platform` instance | game instance; set once at start | `platform` (an interface can't hold it; the writer names the class) | a Minecraft callback has no other way to reach loader code | ADR-9 §6.3 |
| the English texts | game instance; read once at start, never changed | `Texts` | the same | ADR-9 §6.3 |
| the current server `Scope` | set at server start, cleared at server stopped | `Scope` | Minecraft calls the block and block entity with only a level | ADR-9 §6.3 |
| the current client-session `Scope` | set at the client's join, cleared at its leave | `Scope` | the same, on the client | ADR-9 §6.3 |
| the player's-game `Scope` | set once at client start | `Scope` | the same, for state that outlives a session | ADR-9 §6.3 |
| the next key number (an `AtomicInteger`, only raised) | game instance | `Scope` | keys are numbered when their class is loaded, on any thread | ADR-9 §6.1, §6.3 |

- `Policy` is not held in a static field (ADR-8 §4); it is a value of the server scope. The claim-mod list is not static: `Platform` returns it (ADR-3 §10).
- In single-player the server scope and the client-session scope are different objects, and a lookup gives each side only its own (AR-11).

**The holder** (ADR-9 §6.1). One class, `Scope`, holds the state of every scope by keys each package declares. A level scope is found from a `ServerLevel` of the current server; the client session's scope from the client level that client loader code registered at the join and at each level change; any other level has no scope, so its block keeps no entering list and is not drawn. A stand-in player has no connection scope.

| Scope | Starts | Ends | Found from |
| --- | --- | --- | --- |
| server | Forge and NeoForge `ServerAboutToStartEvent`, Fabric `SERVER_STARTING` (PF-224) | the server-stopped event | `MinecraftServer`, a `ServerLevel`, a `ServerPlayer` |
| level | the first lookup, keyed by dimension | with its server (PF-276) | a `ServerLevel` |
| connection | the join event (PF-237), or the first lookup | the leave event, or with its server | the player's UUID (PF-281) |
| client session | the client's join (ADR-5 §6) | the client's leave (thread point T6) | the registered client level, or the client |
| player's game | client start | never; the game closes | the client |

**Keys** (ADR-9 §6.2). A writer may add a key for state of a kind an accepted ADR already gives a scope, recording it here (ADR-9 §16).

| State (ADR) | Scope | Key declared in |
| --- | --- | --- |
| the policy in use and whether its file could be read (ADR-8 §7) | server | `policy` |
| the set-aside list, moves waiting, time of the last write (ADR-6 §7, §9) | server | `setaside` |
| the gallery queue (ADR-9 §10) | server | `command` |
| positions that have entered; positions to publish (ADR-2 §4) | level | `pile` |
| the refusal table; the stand-in player (ADR-3 §5, §7) | level | `protection` |
| `ClickState` held, time of the last rotation sound (ADR-4 §8) | connection | `gesture` |
| `ClientPolicy`'s values (ADR-5 §9) | client session | `client/policy` |
| the press and what was last sent (ADR-4 §6) | client session | `client/gesture` |
| the rebuild queue; flat art, failure marks, tried stacks (ADR-7 §5) | client session (flat art and marks also emptied at each reload) | `client/appearance` |
| profiles, Bar sprites and tints (ADR-7 §5) | player's game, replaced at each resource reload | `client/appearance` |
| the selected mode (ADR-9 §12) | player's game | `client/gesture` |
| the mode in use, when CT-4 moved it (ADR-9 §12) | client session | `client/gesture` |
| `/ss item` entries, first-load flag, `/ss write` running (ADR-8 §7) | player's game | `client/appearance` |
| the background thread for the player's files (ADR-8 §6) | player's game; made at first use | `platform` (`SafeFile`) |
| the collision and outline shape last worked out (ADR-9 §11.4) | each block entity, server and client copies | — (a field of `StackBlockEntity`) |
| claim mods already named in the server log; notices for operators, also given to one who joins later (ADR-3 §7) | server | `protection` |
| items already named in the server log for a look (ADR-5 §5) | server | `pile` |
| positions already named in the client log for a look (ADR-5 §5) | client session | `pile` |
| a failed set-aside write already logged (ADR-6 §7) | server | `setaside` |
| a failed last-good-copy write already logged (ADR-8 §4 step 5) | server | `policy` |
| the overrides from `item_overrides.json` (ADR-8 §7) | player's game, replaced at each resource reload | `client/appearance` |

## 7. PRD trace (QA-1, AR-1)

### Terms used in sections 7 to 9

- **Decided in** — the ADR section that decides the PRD rule. Where two ADRs each decide a part, both are named, the part each decides in brackets. Until the code exists the entry names the ADR section and the package; the writer of the deciding class adds its name in the same change, and review then checks that the class exists (QA-1).
- **Relies on** — a section that supplies a check the rule relies on, without stating the rule's outcome. "Decided in" then names one section.
- **Carried out by** — the packages whose code carries the decision out. Package names are those of §2: `contents`, `actor`, `scope`, `platform`, `stacktype`, `policy`, `protection`, `saving`, `setaside`, `pile`, `gesture`, `block`, `network`, `command`, and in the client tree `appearance` and `gesture` (client). "loader" means loader code (ADR-1 §2). "shim *name*" means the version shim of that name in ADR-1 §6 or ADR-7 §5. "(client)" marks the core's client tree.

The PRD's ids are listed in PRD order. The PRD has no VO ids; VO-1 to VO-6 are the principles' vocabulary rules. The PRD's Appendix A entries have no ids; they are numbered A-1 to A-6 here, in PRD order.

### §3 Stack types

| Id | Decided in | Relies on | Carried out by |
| --- | --- | --- | --- |
| ST-1 | ADR-2 §5 (the type definition answers slots and admission) | | `stacktype` |
| ST-2 | ADR-2 §5 (the type definition's admission) | ADR-5 §4 (admission is decided on the server) | `stacktype` |
| ST-3 | ADR-2 §5 (the type definition's admission) | ADR-5 §4 (admission is decided on the server) | `stacktype` |
| ST-4 | ADR-2 §5 | | `stacktype` |
| ST-5 | ADR-2 §5 (deposit and place check height), §7 step 3 | | `pile`, `policy` |
| ST-6 | ADR-9 §11.5 | | `pile`, `stacktype` |
| ST-7 | ADR-2 §5 (Storage admission); ADR-5 §5 (container data left out of the look) | | `stacktype`, shim `itemdata` |

### §4 Controls

| Id | Decided in | Relies on | Carried out by |
| --- | --- | --- | --- |
| CT-1 | ADR-4 §6 (reading `V`); ADR-5 §8 (bound key on Fabric) | | `gesture` (client), loader |
| CT-2 | ADR-4 §6 (cycle mode); ADR-5 §6 (`SharedPolicy`) | | `gesture` (client), `policy` (client) |
| CT-3 | ADR-4 §6 | | `gesture` (client); shim `clienttext` |
| CT-4 | ADR-5 §4, §6 (what the client receives, and moving the mode) | ADR-4 §6 (the selected mode in `ClientClick`) | `policy` (client), `gesture` (client) |
| CT-5 | ADR-4 §6, §7 | | `gesture` |
| CT-6 | ADR-9 §12 (the file `stack_mode.json`; the chosen type is kept when CT-4 moves the mode) | | `gesture` (client), `platform` (`SafeFile`) |
| CT-7 | ADR-4 §5 | | `gesture`, `block` (extract in the block's own use; shim `blockuse`), loader |
| CT-8 | ADR-4 §5 | | `gesture` |
| CT-9 | ADR-4 §5 (row order) | | `gesture` |
| CT-10 | ADR-4 §6 (holding the button down) | | `gesture` (client) |

### §5 Depositing and placing

| Id | Decided in | Relies on | Carried out by |
| --- | --- | --- | --- |
| DP-1 | ADR-2 §5 (deposit and place); ADR-3 §8 (adding a block, for a player) | | `pile`, `protection`, `gesture` |
| DP-2 | ADR-4 §8 (order after a placement) | | `gesture`, shim `trigger` |
| DP-3 | ADR-4 §8 (what each gesture does) | | `gesture` |
| DP-4 | ADR-4 §8 | | `gesture` |
| DP-5 | ADR-2 §5 (deposit) | | `pile`, `stacktype` |
| DP-6 | ADR-2 §5 | | `pile`, `stacktype` |
| DP-7 | ADR-4 §8 (which slot) | ADR-2 §5 (empty and supported) | `pile`, `stacktype`, `gesture` |
| DP-8 | ADR-4 §8 (which slot) | ADR-2 §5 (empty and supported) | `pile`, `stacktype`, `gesture` |
| DP-9 | ADR-4 §8 (which slot) | | `gesture`, `stacktype` (slot spaces) |
| DP-10 | ADR-4 §8 (when overflow is asked for) | ADR-2 §5 (place) | `gesture`, `pile` |
| DP-11a | ADR-4 §8 (overflow only on DP-10's conditions) | | `gesture` |
| DP-11 | ADR-2 §5 | | `pile` |
| DP-12 | ADR-2 §5 | | `pile`, `gesture` |
| DP-13 | ADR-4 §8 (which stack is reached) | ADR-3 §6 (`mayUseNeighbor`, the second click event) | `gesture`, `protection`, `pile`, loader |
| DP-14 | ADR-4 §6, §8 (showing the reason) | ADR-2 §5 (an operation returns its reason) | `gesture`, `pile`, `platform` (English texts), shim `overlay` |

### §6 Extracting

| Id | Decided in | Relies on | Carried out by |
| --- | --- | --- | --- |
| EX-1 | ADR-4 §8 (which slot) | | `gesture`, `stacktype` |
| EX-2 | ADR-2 §5 (extract) | | `pile`, `block` |
| EX-3 | ADR-2 §5 | | `pile`, `stacktype` |
| EX-4 | ADR-2 §5, with the type definitions | | `pile`, `stacktype` |
| EX-5 | ADR-2 §5 (topple, chosen by the caller) | | `pile`, `stacktype` |
| EX-6 | ADR-2 §5 (settle, by arrange) | | `pile`, `stacktype` |
| EX-7 | ADR-2 §7 step 6 | | `pile` |

### §7.1 Storage

| Id | Decided in | Relies on | Carried out by |
| --- | --- | --- | --- |
| SG-1 | ADR-7 §4.2 (what is drawn) | ADR-5 §5 (the count is not in the look) | `stacktype`, `pile` (`Look`), `appearance` |
| SG-2 | ADR-2 §4 (the pile numbers the slots of all its blocks) | | `pile` |
| SG-3 | ADR-2 §5 (type definitions, called by arrange) | | `stacktype`, `pile` |
| SG-4 | ADR-9 §11.6 | | `stacktype`, `pile` |
| SG-5 | ADR-2 §5 (toggle permanence, arrange) | | `pile` |
| SG-6 | ADR-2 §5 (rotate) | | `pile`, `gesture` |
| SG-7 | ADR-2 §8 (removal); §5 (arrange splits) | | `pile`, shim `blockremoval` |

### §7.2 Singles

| Id | Decided in | Relies on | Carried out by |
| --- | --- | --- | --- |
| SN-1 | ADR-2 §5 (type definition: slots) | | `stacktype` |
| SN-2 | ADR-2 §5 (type definitions, arrange); ADR-6 §5 (old worlds) | | `stacktype`, `pile`, `saving` |
| SN-3 | ADR-4 §5 (rotate item); ADR-2 §5 (rotate); ADR-6 §4 (`Turn`) | | `gesture`, `pile`, `contents`, `saving` |
| SN-4 | ADR-2 §5 (arrange: join, compact) | | `pile`, `stacktype` |

### §7.3 Bar

| Id | Decided in | Relies on | Carried out by |
| --- | --- | --- | --- |
| BR-1 | ADR-2 §5 (slots); ADR-7 §4.6 (drawing) | | `stacktype`, `appearance` |
| BR-2 | ADR-7 §4.6 | | `appearance` |
| BR-3 | ADR-2 §5 (type definition: what supports a slot) | | `stacktype` |
| BR-4 | ADR-2 §5 | | `stacktype`, `pile` |
| BR-5 | ADR-2 §5 (rotate, arrange); ADR-6 §4 (`facing` on Bar); ADR-5 §7 (protocol 10) | | `pile`, `stacktype`, `saving`, `gesture` |
| BR-6 | ADR-2 §7 step 6 | | `pile` |
| BR-7 | ADR-4 §8 (deposit into an empty permanent Bar block); ADR-9 §11.1 rows 1, 2, 15 (shapes, pathfinding) | ADR-5 §5 (permanence in the look) | `gesture`, `pile`, `block` |

### §8 Shared block behavior

| Id | Decided in | Relies on | Carried out by |
| --- | --- | --- | --- |
| SB-1 | ADR-2 §8 (removal drops with the chest helper) | | `pile`, shim `blockremoval` |
| SB-2 | ADR-3 §8 step 1 (placed waterlogged over water); ADR-2 §7 (pending block into water); ADR-6 §4 (`waterlogged`); ADR-9 §11.2 (buckets and dispensers: water waterlogs, lava is refused) | | `pile`, `stacktype` (properties), `block` |
| SB-3 | ADR-2 §7 step 8 | | `pile`, `stacktype` (light property), shim `blocklight` |
| SB-4 | ADR-9 §11.1 rows 14 and 19 to 22 | ADR-2 §8 (explosions); ADR-1 §6 (push reaction in shim `blockconstruction`) | `block`, shim `blockconstruction` |
| SB-5 | ADR-9 §11.1 rows 1, 11, 15; §11.3, §11.4 | | `block`, `stacktype`, shim `pathfinding` |
| SB-6 | ADR-9 §11.1 rows 2 and 3; §11.4 | ADR-5 §5 (permanence on the client) | `block`, `stacktype` |
| SB-7 | ADR-9 §11.7 (mirroring) | ADR-2 §8 (rotation by a structure: arrange) | `block`, `pile` |
| SB-8 | ADR-4 §8 (the rotation sound) | | `gesture` |
| SB-9 | ADR-3 §6, §7 | | `protection` |
| SB-10 | ADR-3 §9 (events) | ADR-2 §7 step 6 (removal) | `pile`, `protection`, loader |
| SB-11 | ADR-2 §8, §5 (arrange) | | `pile`, `block`, shim `blockremoval` |
| SB-12 | ADR-2 §5 (rotate) | | `pile`, `gesture` |
| SB-13 | ADR-2 §5 (toggle permanence, arrange) | | `pile` |
| SB-14 | ADR-2 §8 (as chests: clearing and vanishing) | ADR-6 §5 (the load route) | `pile`, `saving` |

### §9 Growth and joins

| Id | Decided in | Relies on | Carried out by |
| --- | --- | --- | --- |
| GR-1 | ADR-2 §5 (can grow now); ADR-4 §8 (the replaceable test with an empty item) | | `pile`, `policy` |
| GR-2 | ADR-2 §5, §7 step 3 | | `pile` |
| GR-3 | ADR-2 §5 | | `pile` |
| GR-4 | ADR-2 §5 | | `pile`, `policy` |
| GR-5 | ADR-2 §7 (pending blocks, where items drop); ADR-3 §8 (for automation) | | `pile` |

### §10 Automation and comparators

| Id | Decided in | Relies on | Carried out by |
| --- | --- | --- | --- |
| AU-1 | ADR-2 §6 | | `pile` (automation view), loader (adapters, NeoForge storage shim) |
| AU-2 | ADR-2 §4 (slot numbers) | | `pile` |
| AU-3 | ADR-2 §4, §6 | | `pile` |
| AU-4 | ADR-2 §5 (grow) | ADR-3 §7, §8 (protection) | `pile`, `protection` |
| AU-5 | ADR-2 §5 | | `pile` |
| AU-6 | ADR-2 §5 | | `pile`, `stacktype` |
| AU-7 | ADR-2 §5 (extract fills the hole) | | `pile`, `stacktype` |
| AU-8 | ADR-2 §5 | | `pile`, `policy` |
| AU-9 | ADR-2 §5, §6 | | `pile`, loader |
| AU-10 | ADR-3 §5, §7 | | `protection`; administrator documentation |
| CM-1 | ADR-2 §7 step 10 | | `pile`, shim `blockcomparator` |
| CM-2 | ADR-2 §7 step 10 | | `pile`, `stacktype` |
| CM-3 | ADR-2 §7 step 10 | | `pile` |

### §11 Configuration and saved worlds

| Id | Decided in | Relies on | Carried out by |
| --- | --- | --- | --- |
| CF-1 | ADR-8 §4 | | `policy`, `platform` (`SafeFile`), loader (folders) |
| CF-2 | ADR-8 §4 | | `policy` |
| CF-3 | ADR-8 §4 | | `policy`, loader (join event) |
| CF-4 | ADR-8 §4 | | `policy` |
| CF-5 | ADR-8 §4 | | `policy` |
| CF-6 | ADR-5 §4 (which values clients get) | ADR-5 §6 (sending them); ADR-8 §4 (the read that changes them) | `policy`, `network` |
| CF-7 | ADR-8 §10 (Minecraft's data packs, AR-6) | | data-pack resources |
| CF-8 | ADR-8 §4 | | `policy` |
| CF-9 | ADR-8 §6 (the file: when it is read and written); ADR-7 §5 (what its entries mean) | | `appearance` (client), `platform` |
| CF-10 | ADR-8 §6 (the file: when it is read, written and deleted) | ADR-7 §5 (when a measurement is ready to write) | `appearance` (client), `platform` |
| CF-11 | ADR-8 §6 | ADR-7 §4.5 (the profiles written) | `appearance` (client) |
| CF-12 | ADR-6 §5, §6 | | `saving`, `pile`, shim `blockentitydata`, shim `itemdata` |
| CF-13 | ADR-6 §7 | ADR-9 §4.4 (who runs the write); ADR-3 §5 (returning items never add a block); ADR-9 §11.5 (admission) | `setaside`, `pile` |
| CF-14 | ADR-6 §5 | | `saving` |
| CF-15 | ADR-6 §8; ADR-8 §4 (order of the moves) | | `policy` (`OldPolicy`) |

### §12 Protection

| Id | Decided in | Relies on | Carried out by |
| --- | --- | --- | --- |
| PR-1 | ADR-3 §6, §7 | | `protection`, `gesture`, loader |
| PR-2 | ADR-3 §6, §8, §9 | | `protection`, `pile`, loader (events, stand-in player) |
| PR-3 | ADR-3 §7, §10 | | `protection`, loader shims (one per claim mod) |
| PR-4 | ADR-4 §8 | ADR-3 §7 (permission) | `gesture`, `pile`, `protection` |
| PR-5 | ADR-2 §7 steps 9 and 10 (vibrations, neighbours) | ADR-3 §8, §9 (events) | `pile`, loader |

### §13 Commands

The server commands are in `command`, the client commands in `appearance` (client) (ADR-9 §10). The column lists the packages they call.

| Id | Decided in | Relies on | Carried out by |
| --- | --- | --- | --- |
| CO-1 | ADR-9 §10.1, §10.2 | | `command`, `appearance` (client) |
| CO-2 | ADR-9 §10.2 | | `command` |
| CO-3 | ADR-8 §6 (entries in memory); ADR-7 §4.4 (rebuild after `/ss item`); ADR-9 §10.1 (the command) | | `appearance` (client) |
| CO-4 | ADR-8 §6 (dropping the entry) | ADR-7 §4.4 (the rebuild) | `appearance` (client) |
| CO-5 | ADR-8 §6 | | `appearance` (client), `platform` |
| CO-6 | ADR-8 §6 (the files written) | ADR-7 §4.4 (the work spread over frames); ADR-5 §4 (`gen_mods`) | `appearance` (client), `policy` (client) |
| CO-7 | ADR-9 §10.1, §10.3 | ADR-2 §5 (place); ADR-3 §5 (operator actor); ADR-8 §4 (gate refresh, CO-13) | `command`, `pile`, `actor`, `policy` |
| CO-8 | as CO-7 | as CO-7 | `command`, `pile`, `actor`, `policy` |
| CO-9 | ADR-8 §4 (saving a list edit); ADR-9 §10.1 (the command), §4.5 (finishing the read) | | `command`, `policy` |
| CO-10 | ADR-8 §4 (the list edit); ADR-9 §10.1 (the command) | ADR-9 §4.5 (finishing the read) | `command`, `policy` |
| CO-11 | ADR-8 §4 (reading) | ADR-9 §4.5 (finishing the read) | `command`, `policy`, `network`, `protection` (refusal table emptied) |
| CO-12 | ADR-8 §4 | | `policy`, `platform` |
| CO-13 | ADR-8 §4 | | `policy`, loader |
| CO-14 | ADR-8 §4 | | `policy` |
| CO-15 | ADR-9 §10.3 | ADR-3 §5 (exempt from protection and height); ADR-2 §5 (place) | `command`, `pile`, `actor` |
| CO-16 | ADR-5 §4 (client commands are the client's own); ADR-8 §6 (no server message writes a client file) | | `network`, `appearance` (client) |
| CO-17 | ADR-6 §7 | ADR-9 §4.4 (who runs the hand-out) | `command`, `setaside` |
| CO-18 | ADR-9 §10.4 | | `command`, `saving`, `policy`, `platform` |

### §14 Presentation and extension

| Id | Decided in | Relies on | Carried out by |
| --- | --- | --- | --- |
| AP-1 | ADR-7 §4.5, §4.6 | | `appearance`, shim `itemrender` |
| AP-2 | ADR-7 §4.5 (the profile used) | ADR-8 §6 (reading the override files) | `appearance` |
| AP-3 | ADR-7 §4.5 (the profile used) | ADR-8 §6 (reading the override files) | `appearance` |
| AP-4 | ADR-7 §4.5 | | `appearance`, shim `capture` |
| AP-4a | ADR-7 §4.6 | | `appearance`, shim `itemrender` |
| AP-4b | ADR-7 §4.7 | | `appearance`, shims `itemrender`, `capture`, `drawoutput` |
| AP-4c | ADR-7 §4.6 | | `appearance` |
| AP-5 | ADR-7 §4.5 (the profile used) | ADR-8 §6 (reading the override files) | `appearance` |
| AP-6 | ADR-2 §5 (a change carries its sounds); ADR-4 §8 (order) | ADR-9 §8 (the ten sounds) | `pile`, `gesture`, loader (registration) |
| AP-7 | ADR-7 §4.6, §5 | | `appearance`, loader (sprite image) |
| AP-8 | ADR-2 §5 (admission in the type definition); ADR-1 §8 (resources) | ADR-9 §8 (the tag's key in `StackType`) | `stacktype`, core and shim resources |

### §15 Networking

| Id | Decided in | Relies on | Carried out by |
| --- | --- | --- | --- |
| NW-1 | ADR-5 §7 | | `network`, loader |
| NW-2 | ADR-5 §4 (what crosses) | ADR-4 §6, §8 (`ClickState`) | `gesture`, `network` |

### Appendix A. Platform-forced differences

| Id | Entry | Decided in | Relies on | Carried out by |
| --- | --- | --- | --- | --- |
| A-1 | native item storage | ADR-2 §6; ADR-1 §6 (NeoForge storage shim) | | loader, loader shims |
| A-2 | conventional tags in `somestacks:bars` | ADR-1 §8 (resources follow the shim rule) | | core and shim resources |
| A-3 | pack format numbers, tag folder names | ADR-1 §8 | | per-loader template, shim resources |
| A-4 | item data identity | ADR-1 §6 (shim `itemdata`) | | shim `itemdata` |
| A-5 | loader mechanisms for PR-1 | ADR-3 §6 to §10 | | loader, loader shims |
| A-6 | half-transparent `2d` pictures | ADR-7 §4.6 | | shims `itemrender`, `drawoutput` |

### Counts

146 ids: 140 PRD ids and the six Appendix A entries. Every id has one deciding ADR section (QA-1).

## 8. AR-18 contract

Every vanilla mechanic the survey shows asking a block about its state or shape (PF-62 to PF-76, with PF-51 to PF-61 for effects), with the answer ADR-9 §11 decides, the same on every loader and version. A writer may change an answer only by an amendment (ADR-9 §16).

- **The overrides that make the answers.** Known now: `canBeReplaced(state, fluid)` (row 13; a public override, PF-272); `isPathfindable` (row 15; shim `pathfinding`); `getShape` and `getCollisionShape` (rows 1 to 5; no interaction shape is given, row 3; `dynamicShape` on Singles and Bar, row 6); the render shape (row 31); `getLightBlock`, `propagatesSkylightDown` and `getShadeBrightness` (rows 8 to 10, constants; shim `blocklight`); `updateShape` (row 27; shim `blockupdate`); the comparator calls (row 18; shim `blockcomparator`); `rotate` and `mirror` (row 33). The one loader-specific override is Forge's render box on the block entity (row 31, `public AABB getRenderBoundingBox()`, PF-287; ADR-9 §11.1, §11.4). Writers complete this list under GV-3's tier (b), recorded in §10.
- **A slot's shape is its slot space,** worked out from the occupied slots and kept on each block entity until its contents or block state change (ADR-9 §11.4).
- **Neighbours are told when the occupied slots change** (rows 16, 17), by the publish step's step 9 (ADR-2 §7).
- **On 26.3,** the block tag of §2.5 gives Storage rows 11 and 23 as on earlier versions.
- **Other mods' fluid tools** on Forge, and on NeoForge before 26.1.2, can still destroy Singles and Bar stacks (PF-280). This is a stated exception to QA-5 (GV-4).

| # | Mechanic (PF) | Type | Answer | PRD |
| --- | --- | --- | --- | --- |
| 1 | Collision: walking, standing (PF-65) | Storage | full cube | SB-5 |
| | | Singles, Bar | the union of the occupied slots' spaces | SB-5 |
| | | empty permanent Bar block | none | BR-7 |
| 2 | Outline and aiming (PF-66) | Storage | full cube | |
| | | Singles, Bar | the occupied slots' spaces | SB-6 |
| | | empty permanent Bar block | full cube | BR-7 |
| 3 | Face reported for a click (interaction shape, PF-66) | Singles, Bar | the face of the slot space hit, which ADR-4 §8 reads; vanilla items used on a stack see the same face | |
| 4 | Third-person camera (visual shape, PF-66) | Storage | full cube | |
| | | Singles, Bar | none: the camera passes through | |
| 5 | Line of sight, explosion exposure (PF-66) | all | follows row 1 | |
| 6 | Cached answers (PF-62, PF-64) | Storage | cached as a full cube; `isSolid` | |
| | | Singles, Bar | `dynamicShape`; not `isSolid` | |
| 7 | Light given off (PF-67) | all | the `light` property from contents | SB-3 |
| 8 | Light and skylight passing (PF-67, PF-274) | all | passes both, always | |
| 9 | Shading of neighbours' corners (PF-274) | all | none (1.0), always | |
| 10 | Hiding neighbours' faces (PF-67) | all | hides nothing (`noOcclusion`) | |
| 11 | Suffocation and view blocking (PF-68, PF-273) | Storage | yes, on every version (26.3: the tag file of §2.5) | |
| | | Singles, Bar | never | SB-5 |
| 12 | Flowing water and lava (PF-69) | all | waterloggable; lava neither enters nor destroys | SB-2 |
| 13 | Pouring a bucket or dispensing into the block's space (PF-70, PF-272, PF-280) | all | water waterlogs it; lava is refused: a player's bucket keeps its lava, and a dispenser throws the full bucket out | SB-2 |
| 14 | Fire (PF-69) | all | not flammable | SB-4 |
| 15 | Pathfinding (PF-71, PF-278, PF-279) | Storage | not passable | |
| | | Singles, Bar | never passable, empty or not; judged as vanilla judges slabs and stairs: mobs path onto the top of its collision shape (PF-278) | SB-5 |
| 16 | Blocks placed on or against it (PF-72) | Storage | every face holds torches, ladders, levers; banners, signs, cakes, paintings and frames attach | |
| | | Singles, Bar | a face holds what needs it where the occupied slots cover it, and a torch on the side of a stack falls off when the items that hold it are taken (ADR-9 §11.4); banners, signs, cakes, paintings and frames never attach | |
| 17 | Redstone (PF-73) | all | gives no power | |
| | | Storage | conducts | |
| | | Singles, Bar | conducts while the occupied slots fill the cube; redstone beside it notices when that changes (ADR-9 §11.4) | |
| 18 | Comparators (PF-73) | all | the whole pile's reading | CM-1 to CM-3 |
| 19 | Pistons (PF-58, PF-74) | all | the piston stops (`BLOCK`; 26.3 `IMMOVEABLE`) | SB-4 |
| 20 | Explosions (PF-57, PF-75) | all | resistance 6.0; the block goes, its contents drop as a chest's; bars above topple | SB-4, SB-11 |
| 21 | Breaking by hand (PF-52, PF-62) | all | hardness 0.5; no preferred tool; contents drop; no block item; no loot table | SB-1, SB-4 |
| 22 | Mobs that take or destroy blocks (PF-60) | all | endermen can't take them; a wither or dragon removing one drops its contents | SB-4 |
| 23 | Height maps: where rain and snow stop (PF-76, PF-273) | Storage | counts, on every version (26.3: the tag file of §2.5) | |
| | | Singles, Bar | never | |
| 24 | Mobs spawning on top (PF-76) | all | where the top face is fully covered and the block's light is below 14 | |
| 25 | Mobs spawning inside (PF-76) | Singles, Bar | allowed in a block whose shape is not a full cube and holds no water | |
| 26 | Replaced by a placement (PF-37) | all | never: not replaceable | |
| 27 | Survival and shape updates (PF-63) | all | always survives | SB-11 |
| 28 | Random ticks, ticking block entity (PF-62) | all | none (AR-14) | |
| 29 | Map colour (PF-62) | Storage, Bar / Singles | metal / wood | |
| 30 | Sound type for breaking and stepping (PF-274) | all | stone (not set) | |
| 31 | Chunk meshing and the renderer's box (PF-102 to PF-105) | all | nothing in chunk meshes; drawn by the block-entity renderer (ADR-7); render box the unit cube | |
| 32 | Pick block (middle click) | all | nothing is picked: no block item | |
| 33 | Mirroring by a structure (PF-267) | all | `facing` turned, as vanilla does for directional blocks; slots and item turns follow | SB-7 |

## 9. Per-version call lists (RV-4, AR-1, AR-3)

The calls that write stack state or publish derived state, by version and loader, as far as the survey covers them. Review searches for each name in the code and checks that only the places named here call it for a stack (AR-3's check; ADR-2 §12, ADR-3 §13). "Same" means the same call text in every release version (PF-118 table, where it lists the member). Version names in a cell mean "from that version on".

### 9.1 World edits and publication (vanilla)

| Call | For | Allowed callers | PF | Differences by version and loader |
| --- | --- | --- | --- | --- |
| `Level.setBlock(BlockPos, BlockState, int)` | place, take back, remove, turn a block, set `light` | publish step (ADR-2 §7); ADR-3 §8's routine in `pile` (named exception, ADR-3 §11); `pile`'s rotate operation, for a gesture's turn directly after its commit (ADR-2 §5); `pile`'s place operation for a gallery, with the sandstone block below (ADR-2 §5, ADR-3 §8, ADR-9 §10.3) | PF-22, PF-23, PF-24, PF-25, PF-147, PF-118 | Declared on `LevelWriter` in 26.3, same call text. Callbacks: `onRemove` then `onPlace` to 1.21.4; `preRemoveSideEffects`, `affectNeighborsAfterRemoval`, `onPlace` from 1.21.8. Flag 128 from 1.21.4; 256, 512, 816 from 1.21.8; `UPDATE_NONE` is 4, then 260 from 1.21.8. Forge and NeoForge: snapshot capture changes it (PF-25). |
| `Level.removeBlock(BlockPos, boolean)` | housekeeping removal | publish step step 6 | PF-51, PF-118 | same |
| `Level.sendBlockUpdated(BlockPos, BlockState, BlockState, int)` | send a changed look | publish step step 9 | PF-22, PF-28, PF-29, PF-118 | same; 26.3 also sends blocks under a player standing on air (PF-28) |
| `Level.updateNeighborsAt(BlockPos, Block)` | tell neighbours after a placement with flags 2 + 16, and when a block's occupied slots change | publish step steps 5 and 9 (step 9: ADR-9 §11.4); ADR-3 §8 step 6; `pile`'s place operation for a gallery (ADR-3 §8) | PF-148 | Declared on `Level` to 1.21.4, `LevelAccessor` from 1.21.8, same call text. A form with `Orientation` from 1.21.4. Forge and NeoForge post `NeighborNotifyEvent`; cancelling it stops the updates on Forge 1.21.1 and later; Forge 1.21.4 and later post it twice. |
| `BlockState.updateNeighbourShapes`, `updateIndirectNeighbourShapes` | the same | the same | PF-148 | same |
| `canBeReplaced(BlockState, Fluid)`, `isPathfindable`, `rotate`, `mirror` | the block's answers of §8 (rows 13, 15, 33) | overridden once each, in `StackBlock` (`isPathfindable` through shim `pathfinding`) | PF-70, PF-71, PF-267, PF-272, PF-277 | `isPathfindable` loses its level and position at 1.21.1; the others are public overrides in every version |
| `Level.updateNeighbourForOutputSignal(BlockPos, Block)` | comparators | publish step step 10 | PF-21, PF-148, PF-118 | Reach: vanilla and Fabric the four horizontal neighbours; Forge and NeoForge all six (`onNeighborChange`). Vanilla 1.21.4 passes no source position. NeoForge 1.21.8 skips comparators directly above and below. |
| `BlockEntity.setChanged()` | not called for stacks (ADR-2 §7); listed so that the search finds it | none | PF-20 | same |
| `Level.blockEntityChanged(BlockPos)` | mark the chunk for saving at a commit; not publishing | `pile`: the commit (ADR-2 §5), the publish step for ADR-6 §5 step 3, and steps 1 and 4 of the set-aside write (ADR-9 §4.4) | PF-131, PF-118 | same; from 1.21.4 the chunk also goes on the early-save list |
| `LevelAccessor.gameEvent(…, BlockPos, GameEvent.Context)` with `BLOCK_PLACE`, `BLOCK_DESTROY`, `BLOCK_CHANGE` | vibrations (PR-5) | publish step step 10; ADR-4 §8 step 3 | PF-36, PF-51, PF-120 table | takes a `GameEvent` in 1.20.1, a `Holder<GameEvent>` from 1.21.1; a content change with no state change sends `BLOCK_CHANGE`, housekeeping removal `BLOCK_DESTROY`, since `removeBlock` sends none (PF-266) |
| `Containers.dropItemStack(Level, double, double, double, ItemStack)`; `Level.addFreshEntity` | drops | removal callback (ADR-2 §8); publish step step 7; `pile`, toppled bars directly after a gesture's commit (ADR-2 §5) | PF-132, PF-118 | same; on Forge and NeoForge `EntityJoinLevelEvent` can cancel, and the items are then lost |
| `Level.playSound(…, BlockPos, SoundEvent, SoundSource, float, float)` | sounds | the operations' changes (ADR-2 §5); ADR-4 §8 step 3 | PF-36, PF-120 table | first parameter `Player` to 1.21.4, `Entity` from 1.21.8 |
| `CriteriaTriggers.PLACED_BLOCK`, `ItemUsedOnLocationTrigger.trigger`; the `ITEM_USED` statistic | placement triggers and statistics (DP-2) | ADR-4 §8 steps 2 and 4 | PF-35, PF-36, PF-119 table | `CriteriaTriggers` moves to `advancements.triggers` in 26.2 (shim `trigger`); the statistic is `player.awardStat(Stats.ITEM_USED.get(item))` (PF-270) |

Light is not a separate call: the `light` property is set with `setBlock`, and `setBlock` queues a light check when emission differs (PF-23, PF-24, PF-67). The light engine reads the state on a background worker (PF-109).

### 9.2 Callbacks through which the game changes a stack

Each calls an operation and nothing else (AR-1), except the load methods, which are AR-4's load boundary.

| Callback | Operation (ADR) | PF | Differences |
| --- | --- | --- | --- |
| `onRemove` | remove (ADR-2 §8; shim `blockremoval`) | PF-23, PF-121 | 1.20.1 to 1.21.4 only |
| `BlockEntity.preRemoveSideEffects`, `BlockBehaviour.affectNeighborsAfterRemoval` | remove (the same) | PF-24 | from 1.21.8; skipped with flag 256; from 1.21.11 skipped when the new state keeps the block entity |
| `playerWillDestroy` | none for contents; part of the shim (ADR-1 §6) | PF-51, PF-121 | returns the state from 1.21.1 |
| explosion: `wasExploded`; `onExplosionHit` from 1.21.1; Forge and NeoForge `onBlockExploded` | not overridden; the block's removal reaches remove through the removal callback | PF-57 | as named |
| `Clearable.clearContent()` | clear (ADR-2 §8) | PF-32, PF-34 | called by commands (`tryClear`) to 1.21.4; by no vanilla command from 1.21.8 |
| `BlockEntity.setBlockState` | lists the position after a property change (ADR-2 §8) | PF-128 | same |
| `setLevel`, `clearRemoved`, `setRemoved` | entering and leaving a level (ADR-2 §4) | PF-128, PF-130 | same signatures |
| Forge and NeoForge `onLoad`, `onChunkUnloaded`; Fabric `BLOCK_ENTITY_LOAD`, `BLOCK_ENTITY_UNLOAD` | not used by ADR-2 §4; listed because they run there | PF-129 | timing differs by loader (PF-129) |
| load: `load(CompoundTag)`; `loadAdditional(CompoundTag, HolderLookup.Provider)`; `loadAdditional(ValueInput)` | the load boundary (ADR-6 §5; shim `blockentitydata`) | PF-26, PF-27, PF-222, PF-223 | 1.20.1; 1.21.1 to 1.21.4; 1.21.8 |
| save: `saveAdditional` in the same three forms | writes, changes nothing (ADR-6 §4) | PF-26, PF-221 | as load |
| `getUpdateTag()`; `getUpdateTag(HolderLookup.Provider)`; `getUpdatePacket()` with `ClientboundBlockEntityDataPacket.create` | the look (ADR-5 §5) | PF-26, PF-28 | registries parameter from 1.21.1 |
| client: `load`, `loadWithComponents`; Forge and NeoForge `onDataPacket`, `handleUpdateTag` | reading the look (ADR-5 §5) | PF-30 | empty data skipped to 1.21.4 |
| `updateShape` | none; keeps the state (row 22 of §8) | PF-63, PF-121 | shim `blockupdate`: 1.20.1, 1.21.4 |

### 9.3 Loader item storage (automation)

| Loader and versions | Interface and calls | Where a change commits | PF |
| --- | --- | --- | --- |
| Forge, all; NeoForge 1.21.1 to 1.21.8 | `IItemHandler.insertItem(slot, stack, simulate)`, `extractItem(slot, amount, simulate)` | at the end of each call (ADR-2 §6) | PF-10, PF-11, PF-12, PF-14, PF-17, PF-18 |
| NeoForge 1.21.11 to 26.3 | `ResourceHandler<ItemResource>`, a `SnapshotJournal` | `onRootCommit` | PF-6, PF-7, PF-8, PF-9; whether a transaction is open or closing: `Transaction.getLifecycle()` (`NONE`, `OPEN`, `CLOSING`, `ROOT_CLOSING`), the same in every version from 1.21.11 (PF-268, PF-288) |
| Fabric, all | `Storage<ItemVariant>`, `SnapshotParticipant.updateSnapshots`; no world edit while `Transaction.isOpen()` | `onFinalCommit` | PF-1 to PF-5, PF-16 |
| all | "is an item transaction open or closing on this thread" (AR-3) is a `Platform` member: Fabric `Transaction.isOpen()`; NeoForge from 1.21.11 `Transaction.getLifecycle()` not `NONE`; Forge, and NeoForge to 1.21.8, have no transactions and answer no | | PF-16, PF-268, PF-288 |
| all | registering the storage for the block entity: NeoForge `RegisterCapabilitiesEvent`, Fabric `ItemStorage.SIDED`, Forge the loader subclass `ForgeStackBlockEntity` answering `getCapability` (ADR-9 §8) | | PF-269, PF-275 |
| all | cached lookups: NeoForge and Fabric drop them in `setRemoved` and `clearRemoved`; on Forge, `ForgeStackBlockEntity` invalidates its `LazyOptional` in `invalidateCaps`, makes a new one on revive, and answers nothing while removed (ADR-9 §8) | | PF-129, PF-140, PF-141, PF-142, PF-269, PF-275 |

### 9.4 Loader events the mod posts

| Event | Loader and versions | Call | ADR | PF |
| --- | --- | --- | --- | --- |
| place | Forge, all | `ForgeEventFactory.onBlockPlace(Entity, BlockSnapshot, Direction)` | ADR-3 §8 step 3 | PF-42, PF-156 |
| place | NeoForge, all | `EventHooks.onBlockPlace(Entity, BlockSnapshot, Direction)` | ADR-3 §8 step 3 | PF-42, PF-156 |
| break | Forge, all | `BlockEvent.BreakEvent`, made by the mod, not through `ForgeHooks.onBlockBreakEvent` | ADR-3 §9 | PF-157 |
| break | NeoForge | `BlockEvent.BreakEvent` to 26.1.1, `BreakBlockEvent` from 26.1.2 | ADR-3 §9 | PF-54, PF-157 |
| after a break | Fabric, all | `PlayerBlockBreakEvents.AFTER` | ADR-3 §9 | PF-51 |
| click on a neighbour's stack (DP-13) | Forge, NeoForge | `PlayerInteractEvent.RightClickBlock` | ADR-3 §6 | PF-44, PF-159 |
| click on a neighbour's stack (DP-13) | Fabric | `UseBlockCallback.EVENT.invoker().interact(...)` | ADR-3 §6 | PF-45, PF-159 |

### 9.5 When the publish step runs

| Moment | Loader | Hook | PF |
| --- | --- | --- | --- |
| end of each level's tick | Fabric | `ServerTickEvents.END_WORLD_TICK` | PF-133 |
| end of each level's tick | Forge, NeoForge | Forge `TickEvent.LevelTickEvent` (phase `END`, then `.Post`, its own bus from 1.21.8); NeoForge `LevelTickEvent.Post` | PF-133, PF-265 |
| server stopping | Fabric | `SERVER_STOPPING` | PF-137 |
| server stopping | Forge, NeoForge | `ServerStoppingEvent` | PF-137 |
| before and after a gesture | all | from the click listener (ADR-4 §8), and for extract from the block's own use (ADR-4 §5, §8), between ticks | PF-134 |

## 10. Register of tier-(b) entries

The kinds of entry writers may add under tier (b) (GV-5), each recorded here in the same change as the code. Anything outside these kinds needs an amendment. The entries list also records files and overrides an accepted ADR decided, so writers find them in one place.

| Kind | Mechanism | ADR |
| --- | --- | --- |
| a new variant of an existing shim, citing the survey entry | shim variant rule | ADR-1 §11 |
| a member added to a shim, in every variant at once | shim | ADR-1 §11 |
| moving a Minecraft name from the core into an existing shim | shim | ADR-1 §11 |
| a `version/` directory for a release the owner decided to support | per-version build | ADR-1 §11 |
| a value the publish step works out from contents and sends (steps 8 to 10) | publish step | ADR-2 §11 |
| a new caller of an existing operation | operations | ADR-2 §11 |
| a reason for refusal | operation result | ADR-2 §11, ADR-4 §11 |
| a sound, statistic or trigger an operation produces | operations | ADR-2 §11 |
| another claim mod: one class per loader and one line in the list; the owner is told | `ClaimMod` in loader shims | ADR-3 §10 |
| a new caller of `Gesture` | gesture | ADR-4 §11 |
| a correction to a loader's click hook that leaves every click's outcome unchanged | loader click hooks | ADR-4 §11 |
| a new message to the client carrying a value the server already holds (raises the protocol version) | `Network` | ADR-5 §11 |
| a new value in the look that something on the screen needs (raises the protocol version) | `Look` | ADR-5 §11 |
| a new key in the saved form, if a block without it loads as before; form number raised | `SavedStack` | ADR-6 §11 |
| a different value for the frame's rebuild share, after measuring | rebuild queue | ADR-7 §7 |
| a new setting the PRD adds, with default, limit and explanation in the default text | `Policy`, `PolicyFiles` | ADR-8 §9 |
| a new player's file under `config/somestacks/`, written with `SafeFile` | `SafeFile` | ADR-8 §9 |
| an override of a vanilla query on AR-18's list | AR-18 contract (§8) | principles GV-3 |
| a loader shim for a loader name or signature a survey entry shows changing, or a new variant of a listed one | loader-shim table (§2.5) | ADR-1 §6, §11 |
| a key in a `Scope` for state of a kind an accepted ADR already gives a scope, recorded in §6 | `Scope` | ADR-9 §16 |
| a subcommand under `/ss` that the PRD adds, with its `Help` entry and gate | `command`, `ClientCommand` | ADR-9 §16 |
| a block tag in a version's resources that keeps an answer of §8 the same on that version | resources | ADR-9 §16 |
| a value type in a governing class's methods, listed in §2's package table | the governing class | ADR-9 §16 |

Entries:

- `config/somestacks/stack_mode.json`, a player's file written with `SafeFile`: read once at client start by `ClientClick`, written when the selected mode changes (decided by ADR-9 §12, not a writer's entry).

## 11. Open points

Two platform questions wait for the Librarian, each asked before the work that depends on it: the payload handler signatures of each version, before a `network` loader-shim variant is written (ADR-1 §6); and which level object mob pathfinding passes to the stack block (ADR-9 §11.4 gives the right answer either way).

## Appendix. History

- Accepted 2026-12-18 (draft 4). Draft 1 (2026-12-17) recorded ADR-1 to ADR-8 and listed what they left open (twelve structural gaps and thirteen thread and bookkeeping points); ADR-9 decided them, and draft 2 applied it. Draft 3 applied `architecture-review-round-1.md`; the structure decisions it needed were accepted on 2026-12-18 and placed in ADR-1 §6 and §8, ADR-2 §4, ADR-5 §8 and ADR-9 §11.4. Draft 4 applied `architecture-review-round-2.md` and dropped §7's "Basis" column; that review's §5 question 1 is the second open point of §11.
- Reviews: `architecture-review-round-1.md`, `architecture-review-round-2.md`.
- The Librarian's questions L1 to L9 were answered by PF-262 to PF-270; the answers are in §9.
- §8 is limited to the decided answers; the comparison with 0.8.x, row by row, is ADR-9 §11.1's 0.8.x column.
- 2026-12-18: made ahistorical: status, "as amended" notes, owner-decision citations, the rename note for `StandInPlayer`, §4.5, §9.6 and the account of closed points removed; §8's "Today" and "Changes?" columns removed and rows with one answer for every type merged.
- 2026-12-18: §2.5 names the loader entry classes and places them in the loader tree roots (DS-8; owner).
