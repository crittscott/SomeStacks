<!-- FIXED HEADER: not content. Do not edit, trim, or count toward the size limit. -->
> **Orientation snapshot, not a specification.** Describes the code as it currently is; the code wins on any disagreement. See CLAUDE.md § Orientation files.
<!-- END FIXED HEADER -->

# Some Stacks — code orientation

## Project shape

Java 21; Minecraft 1.21.1 on Fabric, Forge 52, and NeoForge 21.1; package `com.github.crittscott.somestacks`, id `somestacks`.

`common` folds into each loader JAR. Entry points are `SomeStacks<Loader>`; other loader classes `<Loader><Job>`. `PlatformServices.Backend` supplies paths, versions, networking and edit authority; loaders own gesture/automation adapters. `CommonRegistry` supplies identifiers/lookups.

Three blocks; no block items, menus, or recipes. `ShapedStackBlock`: Singles/Bar use content-shaped targeting/outlines/collision, full-block interaction, and empty visual shapes.

| Block | Block entity | Local storage |
| --- | --- | --- |
| `storage_stack_block` | `stack_be` | 27 item stacks |
| `singles_stack_block` | `singles_stack_be` | 64 single items in a 4 x 4 x 4 grid |
| `bar_stack_block` | `bar_stack_be` | 64 single items in eight alternating layers |

## Code map

| Area | Responsibility |
| --- | --- |
| `StackBlock`, `ShapedStackBlock`, `block/*StackBlock` | State, use, shapes, removal, comparators, publication |
| `StackBlockEntity`, `block/*StackBE` | Inventory, NBT, sync, lighting, batching, shapes, runs |
| `StackRun`, `StoragePile`, `SinglesColumn`, `BarColumn` | Runs, slots, growth, cleanup |
| `StackItemStorage`, `SlotAccess` | Mutable local storage and read-only slot view |
| `CubeGrid`, `util/*CubeIdx`, `ViewRay` | Grid coordinates, ray selection, geometry, support and seams |
| `ServerConfig`, `TomlPolicyFile`, `ServerConfigMigration`, loader config adapters | Policy, its `Setting` table, persistence, JSON migration |
| `WorldEdits`, `EditAuthority`, `FtbChunksProtection` | World edits, actor authority, neighbor protection; the one FTB Chunks claim query (Fabric and NeoForge authorities) |
| `StackInteractions`, `ServerGestureState`, `StackGesture` | Block-use interpretation, gesture intent and state |
| `renderconfig/*` | Render override types, validation, and codecs |
| `client/*` | Rendering, profiles, measurement, textures, gestures, commands |
| `SomeStacksServer`, `SsCommand`, `RenderGalleryGenerator` | Lifecycle, policy publication and logging, administration, galleries |

## Loader integration

| Concern | Forge | NeoForge | Fabric |
| --- | --- | --- | --- |
| Metadata, entry | `META-INF/mods.toml`, `SomeStacksForge` | `META-INF/neoforge.mods.toml`, `SomeStacksNeoForge` | `fabric.mod.json`, mixin config, `SomeStacksFabric`, client `FabricClientSetup` |
| Networking | versioned `SimpleChannel` | versioned payload registrar | payload registry, configuration-phase `ProtocolPkt` marker |
| Gestures | interaction/input events | interaction/input events | callbacks plus air-click mixin |
| Automation | whole-run `IItemHandler` on its block entities | whole-run `IItemHandler` | Transfer API `Storage<ItemVariant>` |
| Edit protection | vanilla, place/break events | vanilla, place/break events, FTB Chunks (placement) | vanilla, Common Protection API (placement, neighbor use, removal), FTB Chunks (placement, neighbor use), break callbacks |

`*ClientSetup`: renderers, key, reload listeners; `*ClientEvents`: gestures, client commands, join/leave/stop to `SomeStacksClient`; `*ClientNetworking`: gesture sender; Forge/Fabric policy receive and Fabric handshake (NeoForge: `NeoForgeNetworking`).

## Runtime and movement model

Block entities own local slots; server-only `StackRun` owns resolution, slots, headroom, publication and comparators. Concrete runs own movement. Members share one per-tick resolved run until structural edits.

`StackBlock` owns lifecycle and comparator plumbing with Storage settlement hooks. Block entities do not tick. Mutations batch client, light, comparator, and Storage settlement work. Run signals come from per-slot fill fractions cached on mutation/load. `StackBlock.onRemove` drops contents and cascades while attached, then repairs surviving runs.

Movement models:

- `StoragePile` is a flat inventory from the base up. Settlement groups exact identities, sorts groups by item id, damage, and lazily memoized component text, restores legal stack sizes, writes only changed slots, packs down, and removes unneeded top blocks unless permanent or protected.
- `SinglesColumn` is positional; its walk draws a visual column down across rotation-aware seams, carrying item rotation, removing emptied blocks, keeping gaps, never collapsing above a broken block.
- `BarColumn` is positional, overlap-supported, and owns the cascade: player extraction and block removal drop unsupported bars up the column; automation extraction moves the topmost bar into the hole instead.

Persistence uses block-entity NBT with a `HolderLookup.Provider` and registry-aware `ItemStack.CODEC`. Encode failure aborts serialization with slot and location context. All types save `DataVersion` and `Items`; Storage adds `Permanent`, and Singles adds `CubeRotations`. Storage and Singles layout rotation is the outer block's `horizontal_facing`; Singles item rotation remains block-entity data. Update tags carry `DataVersion`, client-form `Items` (no set-aside data, container contents, or book pages), and Singles `CubeRotations`.

`StackDataMigration` upgrades saved items through DataFixerUpper; unversioned component items use 1.21.1 (3955), legacy byte-`Count` items use 1.20.1 (3465), and legacy `Rotation` becomes block state. Unreadable and slotless entries persist in `SetAside` and retry each load. Over-cap Storage entries split into free slots, then `SetAside`. Migration mixins run `ServerConfigMigration` before loaders read config: world JSON policy becomes TOML (original kept as `.migrated`), and custom `compatibility.ingots` entries are logged. Client updates need current format, unique slots, valid rotations, no server-only fields; rejection changes nothing and warns once per connection. A Fabric client mixin on `loadWithComponents` and Forge/NeoForge subclass overrides validate before loading; the load reuses the decoded inventory. Block migration waits for chunk attachment in `SomeStacksServer`'s queue, then marks dirty. Permanence belongs to the base.

## Admission, automation, and edits

Galleries skip `disable_mods` and `disable_items`; internal settlement, gravity, and backfill skip admission rules.

Loader-native views adapt `StackRun` and span the run plus one headroom block while growth is allowed. Storage holds min(64, item limit); Singles/Bar hold one. Forge/NeoForge wrap common `RunItemHandlerBase` in native `ForgeRunItemHandler`/`NeoForgeRunItemHandler`; Fabric keeps one transaction adapter per `FabricStackBlockEntities` block entity. Fabric run views share the bottom block's ledger, judge support against staged contents via `acceptsAt`, and commit removals, then additions in ascending slot order. A staged Singles/Bar extraction blocks insertion and needs no other pending change. `StackRun` refuses reentrant automation edits and keeps one automation growth answer per top position (Storage: also clearance), holding a refusal for the tick.

`WorldEdits.mayPlace` is the one placement and growth gate (build height, replaceability, the actor's `mayUseItemAt`, border, spawn, loader authority); `placeChecked` adds obstruction. Automated edits use the `[SomeStacks]` identity. Player-caused cleanup retains the player; automated or mixed Storage settlement uses automation. Forge caches a packet-dropping `SyntheticPlayer` per dimension (cleared on stop); Fabric and NeoForge use their fake player. Forge/NeoForge fire native place events against snapshots and restore denied state. `WorldEdits` completes placement (`setPlacedBy`, `BLOCK_PLACE`). Outer edits emit `BLOCK_PLACE`/`BLOCK_DESTROY`; player content and rotation edits emit `BLOCK_CHANGE` while the stack survives.

## Player interaction and networking

`StackGesture` classifies main-hand intent for both sides: permanence, block rotation, item rotation, deposit/placement, then extraction; the server picks cells and destinations. Loader hooks call `ClientGestures.airClick`/`blockClick`. Forge/NeoForge take block clicks at `LOWEST` with canceled ones; Fabric syncs early. Claims (cancel, Fabric `SUCCESS`) keep use packets. A payload sends mode (stable id) and modifier when changed, and a held-item air cycle also carries a one-shot claim that Forge/NeoForge server `RightClickItem` listeners consume to cancel the item use; published policy moves a disabled mode on.

The only play-phase server-to-client payload is one bounded `ConfigSyncPkt` snapshot (protocol 7; 256 unique namespaces of up to 256 characters per list), sent only when the normalized snapshot changes. `ClientServerSettings` publishes it immutably. `/ss item` and `/ss write` act locally.

`StackBlock.useItemOn`/`useWithoutItem` take unsneaking clicks (Forge/NeoForge deny item use); hooks send sneaking gestures (torch rotation, empty-hand permanence) and neighbors to `handleUnroutedClick`; on Forge/NeoForge a claimed gesture click another listener denied is consumed without acting. `StackInteractions` validates hand, spectator, item, support, enablement, height, obstruction, authority, and build permission for rotation/permanence. Placement resolves replaceable targets through `BlockPlaceContext`; placement plus first deposit is atomic and fires `PLACED_BLOCK`. Unhandled uses pass; plain extraction stays consumed. A top-face deposit a stack refuses goes into a Singles/Bar Stack above it before placement is tried. Rotation reads are pure; block rotation uses vanilla `StackBlock.rotate`; facing is inherited before Storage placement. Cells are selected server-side along a ray through the vanilla hit.

Neighbor deposits consult Forge/NeoForge right-click events or Fabric's Common Protection API, guarded against recursion. Fabric forwards unclaimed client `ss` command forms.

## Configuration and presentation

`ServerConfig` publishes immutable policy. Forge/NeoForge use native SERVER configs; TOML overrides live in `<world>/serverconfig/`; specs and `TomlPolicyFile` (Fabric) build from `ServerConfig.Setting`. `/ss deny`/`gen` save through the backend; an unsaved edit (`ServerConfig.ListEdit`) warns in log and command. `/ss reload` and native config events (via `SomeStacksServer.onConfigFileChanged`) share one refresh resyncing only changed client settings and, on gallery access changes, command trees; an unreadable file keeps current policy (defaults at start). `SsCommand.selectNamespaces` serves galleries and `/ss write`.

`GridStackBER` renders Storage/Singles through `CubeGrid` and `CubeRenderHelper`; Bar uses resource-defined cuboids and tints, and its contents drop as item entities regardless of block drops and scatter like a chest's. Profile precedence is user, resource pack, then measurement. `ItemCapture` records baked quads, tints, and optional bounds. Each distinct stack prepares its model or 2-D plates once (bounded LRU, cleared on reload), freezing time-dependent models; a throwing 2-D capture draws `stack_cube_error` until reload. Bar caches cuboids, UVs, and tints on the entity until a content update or reload. `/ss write changed` keeps malformed entries and refuses an unreadable file. `measured_cache.json` uses format 3 and is keyed by resource packs and owning-mod versions. 2-D selection uses the thinnest/longest axis ratio.

## GameTests

`somestacks_gametest` is excluded from `build`. Shared checks in `common/src/gametest` apply policy in memory, click through vanilla block use, and reach automation through `GameTestScaffold.Automation`. `GameTestCatalog` lists each shared test once; each loader's `SomeStacksGameTests` generates them with its `*GameTestSupport.HOOKS`. Other tests are loader `@GameTest`s; `UseFirstGameTests` is Forge/NeoForge only. `/ssclienttest` (aim at a stack; release Shift/V) also checks profile layers and commands, Bar presentation caching, and native client update ingress.

Fabric GameTests install a Common Protection API provider and reject gameplay callbacks during destination queries.

